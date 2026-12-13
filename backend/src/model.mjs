import { id, sign } from './auth.mjs';
import { ensure, fail, json, text, integer, choice, keys } from './errors.mjs';
import { SPORTS } from './sports.mjs';
import { eventNetworkMembership } from './event-network.mjs';
import { feesOf, EMERGENCY_LABEL } from './fees.mjs';
export const encode = JSON.stringify;
/** Secret the organizer shares to let invited athletes skip approval. Null when the server has no signing secret. */
export const eventInviteCode = (ctx, eventId) => ctx.config?.secret ? sign(ctx.config.secret, `event-invite:${eventId}`).slice(0, 8).toUpperCase() : null;
export const eventInviteMatches = (ctx, eventId, candidate) => { const code = eventInviteCode(ctx, eventId); return !!code && typeof candidate === 'string' && candidate.trim().toUpperCase() === code; };
export const ACTIVE_EVENTS = ['PUBLISHED', 'FILLING', 'FULL'];
export const actorRequired = ctx => ensure(ctx.actor?.id, 401, 'UNAUTHENTICATED', 'Giriş yapmalısın.');
export const adminRequired = ctx => ensure(ctx.actor?.role === 'admin', 403, 'FORBIDDEN', 'Bu işlem yetki gerektirir.');
export async function row(ctx, table, key, value) {
  const result = await ctx.db.get(`SELECT * FROM ${table} WHERE ${key}=?`, [value]);
  ensure(result, 404, 'NOT_FOUND', 'Kayıt bulunamadı.'); return result;
}
export async function profile(ctx, userId = ctx.actor.id) { const result = await row(ctx, 'profiles', 'user_id', userId); return json(result.payload); }
export async function ownedEvent(ctx, eventId) { const e = await row(ctx, 'events', 'id', eventId); ensure(e.host_id === ctx.actor.id || ctx.actor.role === 'admin', 403, 'FORBIDDEN', 'Yalnızca organizatör işlem yapabilir.'); return e; }
export async function member(ctx, eventId, userId = ctx.actor.id) { const m = await ctx.db.get("SELECT * FROM event_members WHERE event_id=? AND user_id=? AND status='joined'", [eventId, userId]); ensure(m, 403, 'PARTICIPANT_REQUIRED', 'Bu işlem katılımcılara açık.'); return m; }
export async function captain(ctx, teamId) { const team = await row(ctx, 'teams', 'id', teamId); ensure(team.captain_id === ctx.actor.id || ctx.actor.role === 'admin', 403, 'CAPTAIN_REQUIRED', 'Takım kaptanı işlem yapabilir.'); return team; }
export async function audit(ctx, action, target, metadata = {}) { await ctx.db.run('INSERT INTO audit_log(id,actor_id,action,target_id,metadata,created_at) VALUES(?,?,?,?,?,?)', [id(), ctx.actor?.id ?? null, action, target, encode(metadata), ctx.now]); }
export async function wallet(ctx, userId = ctx.actor.id) {
  const r = await ctx.db.get('SELECT COALESCE(SUM(amount),0) AS balance,COALESCE(SUM(locked_delta),0) AS locked FROM wallet_entries WHERE user_id=?', [userId]);
  return { balance: Number(r.balance), locked: Number(r.locked) };
}
export async function ledger(ctx, userId, kind, amount, lockedDelta, ref, dedupe, description) {
  integer(amount, 'Token', -1000000, 1000000); integer(lockedDelta, 'Kilit', -1000000, 1000000);
  const exists = await ctx.db.get('SELECT id FROM wallet_entries WHERE dedupe=?', [dedupe]); if (exists) return;
  const current = await wallet(ctx, userId);
  ensure(current.balance + amount >= 0 && current.locked + lockedDelta >= 0, 409, 'INSUFFICIENT_TOKENS', 'Yeterli token bakiyesi yok.');
  await ctx.db.run('INSERT INTO wallet_entries(id,user_id,kind,amount,locked_delta,ref,dedupe,description,created_at) VALUES(?,?,?,?,?,?,?,?,?)', [id(), userId, kind, amount, lockedDelta, ref, dedupe, description, ctx.now]);
}
/**
 * Token spends are final, with one exception: the fee of an application that ends before it is accepted.
 * A fee is taken the moment the action is made. One scope is paid for once: leaving and coming back does not charge again.
 * `pending` marks the fee of an application that still waits for an answer (`applied`). It goes back to the applicant when
 * the application is declined, withdrawn or closed unanswered (see `release`); once the applicant is admitted it stays spent.
 * (The `holds` table keeps its name; a row records a payment. `held` rows predate this rule.)
 */
export async function hold(ctx, userId, scope, amount, label = 'Katılım ücreti', pending = false) {
  integer(amount, 'Ücret', 0, 1000);
  const old = await ctx.db.get('SELECT * FROM holds WHERE user_id=? AND scope=?', [userId, scope]);
  if (old && old.status !== 'released') {
    // Admission settles the fee the application paid.
    if (old.status === 'applied' && !pending) await ctx.db.run("UPDATE holds SET status='consumed' WHERE id=?", [old.id]);
    return;
  }
  if (!amount) return;
  const generation = id(), status = pending ? 'applied' : 'consumed';
  await ledger(ctx, userId, 'SPEND', -amount, 0, scope, `hold:${generation}`, label);
  await ctx.db.run('INSERT INTO holds(id,user_id,scope,amount,status) VALUES(?,?,?,?,?) ON CONFLICT(user_id,scope) DO UPDATE SET id=?,amount=?,status=?', [generation, userId, scope, amount, status, generation, amount, status]);
}
/**
 * Closes the payment of a scope. The fee of an application that was not accepted goes back to the applicant; every other
 * payment stays spent (a hold locked before spends were taken at once is turned into a spend). Returns what stays paid for
 * the scope (0 when nothing does), so a caller does not charge it twice.
 */
export async function release(ctx, userId, scope, accepted = false, label = 'Katılım ücreti') {
  const old = await ctx.db.get("SELECT * FROM holds WHERE user_id=? AND scope=? AND status IN ('held','applied','consumed')", [userId, scope]); if (!old) return 0;
  if (old.status === 'applied' && !accepted) {
    await ledger(ctx, userId, 'REFUND', Number(old.amount), 0, scope, `hold-refund:${old.id}`, `${label} iadesi`);
    await ctx.db.run("UPDATE holds SET status='released' WHERE id=?", [old.id]);
    return 0;
  }
  if (old.status === 'held') await ledger(ctx, userId, 'SPEND', 0, -old.amount, scope, `release:${old.id}`, `${label} kullanıldı`);
  if (old.status !== 'consumed') await ctx.db.run("UPDATE holds SET status='consumed' WHERE id=?", [old.id]);
  return Number(old.amount);
}
/** The one-off charge for an emergency player call, taken once per listing however often the flag is switched. */
export async function chargeEmergency(ctx, eventId, hostId) {
  const fee = feesOf(ctx).emergency;
  if (fee) await ledger(ctx, hostId, 'SPEND', -fee, 0, `emergency:${eventId}`, `fee:emergency:${eventId}`, EMERGENCY_LABEL);
}
export async function notify(ctx, userId, category, title, body, destination, targetId, dedupe, extra = {}) {
  const exists = await ctx.db.get('SELECT id FROM notifications WHERE dedupe=?', [dedupe]); if (exists) return;
  const payload = { title, body, destination, targetId, emoji: '🔔', priority: category === 'wallet' ? 'P0' : ['matches','emergencyFill'].includes(category)?'P1':['challenges','waitlist','teams'].includes(category)?'P2':category==='marketing'?'P4':'P3', ...extra }, notificationId = id();
  await ctx.db.run('INSERT INTO notifications(id,user_id,dedupe,category,payload,created_at) VALUES(?,?,?,?,?,?)', [notificationId, userId, dedupe, category, encode(payload), ctx.now]);
  await ctx.db.run('INSERT INTO outbox(id,user_id,kind,payload,status,next_at,created_at) VALUES(?,?,?,?,?,?,?)', [id(), userId, 'push', encode({ ...payload, notificationId }), 'pending', ctx.now, ctx.now]);
}
export async function notifyAdmins(ctx, category, title, body, targetId, dedupePrefix, excludeUserId = null) {
  for (const admin of await ctx.db.all("SELECT id FROM users WHERE role='admin' AND status='active'")) {
    if (excludeUserId && admin.id === excludeUserId) continue;
    await notify(ctx, admin.id, category, title, body, 'MODERATION', targetId, `${dedupePrefix}:${admin.id}`);
  }
}
/** Closes every open payment of one scope, or of every scope starting with it: unanswered applications get their fee back, holds locked before spends were taken at once become spends. */
export async function settleHolds(ctx, scope, { label, prefix = false } = {}) {
  const open = prefix ? await ctx.db.all("SELECT user_id,scope FROM holds WHERE scope LIKE ? AND status IN ('held','applied')", [`${scope}%`])
    : await ctx.db.all("SELECT user_id,scope FROM holds WHERE scope=? AND status IN ('held','applied')", [scope]);
  for (const entry of open) await release(ctx, entry.user_id, entry.scope, false, label);
}
export async function reward(ctx, userId, key, amount) {
  const old = await ctx.db.get('SELECT reward_key FROM rewards WHERE user_id=? AND reward_key=?', [userId, key]); if (old) return false;
  await ctx.db.run('INSERT INTO rewards(user_id,reward_key,created_at) VALUES(?,?,?)', [userId, key, ctx.now]);
  await ledger(ctx, userId, 'BONUS', amount, 0, key, `reward:${userId}:${key}`, key === 'welcome' ? 'Pasaport hoş geldin hediyesi' : key.startsWith('subscription:') ? 'Plus aylık token' : 'Sporcu görevi ödülü'); return true;
}
export function assertMutableEventRoster(event) {
  const settings = json(event.payload);
  ensure(!settings.official, 409, 'OFFICIAL_LISTING', 'Resmi etkinlik: kayıt düzenleyicinin sayfasından yapılır.');
  ensure(!settings.isTeamEvent && !settings.challengeId && !settings.tournamentId, 409, 'FIXED_ROSTER', 'Resmi maç kadrosu takım veya turnuva kaydından belirlenir.');
}
export async function eventEligibility(ctx, event) {
  assertMutableEventRoster(event);
  const previous = await ctx.db.get('SELECT status FROM event_members WHERE event_id=? AND user_id=?', [event.id,ctx.actor.id]);
  ensure(previous?.status !== 'removed', 409, 'EVENT_REMOVED', 'Organizatör katılımını sonlandırdı. Yeniden katılım için organizatörün izni gerekiyor.');
  ensure(event.host_id===ctx.actor.id||!await ctx.db.get('SELECT user_id FROM blocks WHERE (user_id=? AND target_id=?) OR (user_id=? AND target_id=?)',[ctx.actor.id,event.host_id,event.host_id,ctx.actor.id]),403,'BLOCKED','Bu maça katılamıyorsun.');
  const p = await profile(ctx), settings = json(event.payload);
  if(settings.mode==='COMPETITIVE')ensure(p.skills.some(s=>s.sport===event.sport),403,'PROFILE_SPORT_REQUIRED','Rekabetçi maç için önce bu branşı pasaportuna ekle.');
  ensure(ACTIVE_EVENTS.includes(event.status) && Number(event.starts_at) > ctx.now, 409, 'EVENT_CLOSED', 'Bu maç artık katılım almıyor.');
  ensure(!settings.verifiedOnly || p.verifications.includes('BASIC'), 403, 'VERIFICATION_REQUIRED', 'Bu maç iletişim doğrulaması istiyor.');
  ensure(p.reliability >= (settings.minReliability ?? 0), 403, 'RELIABILITY_REQUIRED', 'Bu maçın güvenilirlik koşulunu karşılamıyorsun.');
  if (settings.networkScope === 'CAMPUS' || settings.networkScope === 'COMPANY') {
    const membership = await eventNetworkMembership(ctx,settings);
    ensure(membership, 403, 'COMMUNITY_REQUIRED', 'Bu ağın onaylı üyeliği gerekiyor.');
  }
}
export async function joinEvent(ctx, event, userId = ctx.actor.id, { notifyJoined = true } = {}) {
  assertMutableEventRoster(event);
  const old = await ctx.db.get('SELECT * FROM event_members WHERE event_id=? AND user_id=?', [event.id, userId]);
  ensure(old?.status !== 'removed',409,'EVENT_REMOVED','Yeniden katılım için organizatörün izni gerekiyor.');
  if (old?.status === 'joined') return;
  const count = await ctx.db.get("SELECT COUNT(*) AS n FROM event_members WHERE event_id=? AND status='joined'", [event.id]);
  const offers = await ctx.db.get("SELECT COUNT(*) AS n FROM waitlist WHERE event_id=? AND status='offered' AND offered_until>? AND user_id<>?", [event.id, ctx.now, userId]);
  ensure(count.n + offers.n < event.capacity, 409, 'EVENT_FULL', 'Son kontenjan doldu.');
  await hold(ctx, userId, `event:${event.id}`, event.commitment);
  await ctx.db.run('INSERT INTO event_members(event_id,user_id,status,joined_at) VALUES(?,?,?,?) ON CONFLICT(event_id,user_id) DO UPDATE SET status=?,side=NULL,checked_in_at=NULL,joined_at=?', [event.id, userId, 'joined', ctx.now, 'joined', ctx.now]);
  await ctx.db.run('UPDATE events SET status=?,version=version+1 WHERE id=?', [count.n + 1 >= event.capacity ? 'FULL' : 'FILLING', event.id]);
  const thread = await ctx.db.get('SELECT id FROM threads WHERE event_id=?', [event.id]);
  if (thread) await ctx.db.run('INSERT INTO thread_members(thread_id,user_id) VALUES(?,?) ON CONFLICT(thread_id,user_id) DO NOTHING', [thread.id, userId]);
  if (thread) await ctx.db.run('UPDATE thread_member_state SET hidden=0 WHERE thread_id=? AND user_id=?', [thread.id, userId]);
  await ctx.db.run("UPDATE waitlist SET status='joined',offered_until=NULL WHERE event_id=? AND user_id=?", [event.id, userId]);
  await ctx.db.run("UPDATE join_requests SET status='approved' WHERE scope='event' AND scope_id=? AND user_id=? AND status='pending'", [event.id,userId]);
  if (notifyJoined) await notify(ctx, userId, 'matches', 'Maç kadrosundasın', json(event.payload).title, 'EVENT', event.id, `joined:${event.id}:${userId}:${ctx.requestKey}`);
}
export async function offerWaitlist(ctx, eventId) {
  const event = await row(ctx, 'events', 'id', eventId);
  if (!ACTIVE_EVENTS.includes(event.status) || Number(event.starts_at) <= ctx.now) return;
  const count = await ctx.db.get("SELECT COUNT(*) AS n FROM event_members WHERE event_id=? AND status='joined'", [eventId]);
  const offers = await ctx.db.get("SELECT COUNT(*) AS n FROM waitlist WHERE event_id=? AND status='offered' AND offered_until>?", [eventId, ctx.now]);
  let seats = event.capacity - count.n - offers.n;
  const entries = await ctx.db.all("SELECT * FROM waitlist WHERE event_id=? AND status='waiting' ORDER BY created_at,user_id", [eventId]);
  for (const entry of entries) { if (seats-- <= 0) break;
    await ctx.db.run("UPDATE waitlist SET status='offered',offered_until=? WHERE event_id=? AND user_id=?", [ctx.now + 10 * 60000, eventId, entry.user_id]);
    await notify(ctx, entry.user_id, 'waitlist', 'Sıran geldi', '10 dakika içinde yerini ayır.', 'EVENT', eventId, `offer:${eventId}:${entry.user_id}:${ctx.now}`);
  }
}
export async function cancelEvent(ctx, event) {
  await ctx.db.run("UPDATE events SET status='CANCELLED',version=version+1 WHERE id=?", [event.id]);
  // Applications still waiting for an answer get their fee back; what admitted athletes and the host paid stays spent.
  for (const request of await ctx.db.all("SELECT user_id FROM join_requests WHERE scope='event' AND scope_id=? AND status='pending'", [event.id])) await release(ctx, request.user_id, `event:${event.id}`);
  const held = await ctx.db.all("SELECT user_id FROM holds WHERE scope=? AND status='held'", [`event:${event.id}`]);
  for (const entry of held) await release(ctx, entry.user_id, `event:${event.id}`, true);
  await ctx.db.run("UPDATE join_requests SET status='rejected' WHERE scope='event' AND scope_id=? AND status='pending'", [event.id]);
  await ctx.db.run("UPDATE waitlist SET status='cancelled' WHERE event_id=?", [event.id]);
  const members = await ctx.db.all("SELECT user_id FROM event_members WHERE event_id=? AND status='joined'", [event.id]);
  for (const m of members) await notify(ctx, m.user_id, 'matches', 'Maç iptal edildi', json(event.payload).title, 'EVENT', event.id, `cancel:${event.id}:${m.user_id}`);
}
export async function assertThread(ctx, threadId, write = false) {
  const thread = await row(ctx, 'threads', 'id', threadId);
  const membership = await ctx.db.get('SELECT * FROM thread_members WHERE thread_id=? AND user_id=?', [threadId, ctx.actor.id]);
  ensure(membership, 403, 'FORBIDDEN', 'Bu sohbetin katılımcısı değilsin.');
  if (thread.event_id) await member(ctx, thread.event_id);
  if (thread.team_id) ensure(await ctx.db.get("SELECT user_id FROM team_members WHERE team_id=? AND user_id=? AND status='joined'", [thread.team_id, ctx.actor.id]), 403, 'FORBIDDEN', 'Takım üyeliğin sona ermiş.');
  if (thread.pair_key?.startsWith('community:')) {
    const communityId = thread.pair_key.slice('community:'.length);
    const community = await ctx.db.get('SELECT payload FROM communities WHERE id=?', [communityId]);
    ensure(community && !json(community.payload).archived, 403, 'FORBIDDEN', 'Bu topluluk kapatılmış.');
    ensure(await ctx.db.get("SELECT user_id FROM community_members WHERE community_id=? AND user_id=? AND status='joined'", [communityId, ctx.actor.id]), 403, 'FORBIDDEN', 'Topluluk üyeliğin sona ermiş.');
  }
  if (thread.kind === 'DIRECT') {
    const others = await ctx.db.all('SELECT user_id FROM thread_members WHERE thread_id=? AND user_id<>?', [threadId, ctx.actor.id]);
    for (const other of others) ensure(!await ctx.db.get('SELECT user_id FROM blocks WHERE (user_id=? AND target_id=?) OR (user_id=? AND target_id=?)', [ctx.actor.id, other.user_id, other.user_id, ctx.actor.id]), 403, 'BLOCKED', 'Bu sohbete erişilemiyor.');
  }
  return thread;
}
