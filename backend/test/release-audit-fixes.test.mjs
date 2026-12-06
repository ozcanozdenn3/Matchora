import test from 'node:test';
import assert from 'node:assert/strict';
import { fixture } from './helpers.mjs';
import { runJobs } from '../src/jobs.mjs';
import { notify } from '../src/model.mjs';
import { configFromEnv } from '../src/config.mjs';

const fails = code => error => error.code === code;

test('admins cannot suspend another admin or revive a deleted account, and suspension removes push devices', async t => {
  const f = await fixture(t);
  const second = await f.user('second-admin');
  await f.store.run("UPDATE users SET role='admin' WHERE id=?", [second.id]);
  await assert.rejects(f.cmd(f.admin, 'admin.user.status', { userId: second.id, status: 'suspended', reason: 'Yönetici askıya alınamamalı' }), fails('FORBIDDEN'));
  await f.cmd(f.guest, 'device.register', { platform: 'android', token: 'guest-device-token-000001' });
  await f.cmd(f.admin, 'admin.user.status', { userId: f.guest.id, status: 'suspended', reason: 'Topluluk kuralları ihlali' });
  assert.equal((await f.store.get('SELECT COUNT(*) AS n FROM push_devices WHERE user_id=?', [f.guest.id])).n, 0);
  await f.cmd(f.admin, 'admin.user.status', { userId: f.guest.id, status: 'active', reason: 'İnceleme tamamlandı, açıldı' });
  await f.store.run("UPDATE users SET status='deleted' WHERE id=?", [f.other.id]);
  await assert.rejects(f.cmd(f.admin, 'admin.user.status', { userId: f.other.id, status: 'active', reason: 'Silinmiş hesap geri açılamamalı' }), fails('INVALID_STATE'));
  assert.equal((await f.store.get('SELECT status FROM users WHERE id=?', [f.other.id])).status, 'deleted');
});

test('failed pushes can be dismissed one by one or all at once, and only by an admin', async t => {
  const f = await fixture(t);
  for (const reason of ['Hakaret', 'Sahte profil', 'Taciz']) await f.cmd(f.guest, 'report.create', { targetType: 'user', targetId: f.host.id, reason, details: '' });
  const rows = await f.store.all('SELECT id FROM outbox LIMIT 3');
  assert.ok(rows.length >= 2);
  await f.store.run("UPDATE outbox SET status='failed'");
  await assert.rejects(f.cmd(f.host, 'admin.outbox.discard_all', {}), fails('FORBIDDEN'));
  await f.cmd(f.admin, 'admin.outbox.discard', { outboxId: rows[0].id });
  assert.equal((await f.store.get('SELECT status FROM outbox WHERE id=?', [rows[0].id])).status, 'skipped');
  await assert.rejects(f.cmd(f.admin, 'admin.outbox.discard', { outboxId: rows[0].id }), fails('INVALID_STATE'));
  const result = (await f.cmd(f.admin, 'admin.outbox.discard_all', {})).result;
  assert.ok(result.discarded >= 1);
  assert.equal((await f.service.adminInbox(f.admin, {})).outboxFailures.length, 0);
});

test('the photo verification queue only accepts requests that name the sender\'s own upload', async t => {
  const f = await fixture(t);
  await assert.rejects(f.cmd(f.guest, 'support.create', { subject: 'Sahte talep', message: 'Kuyruğu dolduran serbest metin', category: 'Fotoğraf doğrulaması' }), fails('INVALID_INPUT'));
  await f.cmd(f.guest, 'support.create', { subject: 'Giriş sorunu', message: 'Uygulamaya giriş yapamıyorum.', category: 'Teknik sorun' });
  const inbox = await f.service.adminInbox(f.admin, {});
  assert.equal(inbox.photos.length, 0);
  assert.equal(inbox.support.length, 1);
});

test('score disputes appear only in the results queue and the user directory carries full rows', async t => {
  const f = await fixture(t);
  await f.cmd(f.guest, 'report.create', { targetType: 'user', targetId: f.host.id, reason: 'Hakaret', details: 'Sohbette hakaret etti' });
  const eventId = (await f.cmd(f.host, 'event.create', f.event())).result.id;
  await f.store.run("INSERT INTO reports(id,user_id,target_type,target_id,reason,details,status,created_at) VALUES('dispute-report',?,'event',?,'Skor itirazı','Skor yanlış girildi','open',?)", [f.guest.id, eventId, f.clock()]);
  const inbox = await f.service.adminInbox(f.admin, {});
  assert.deepEqual(inbox.reports.map(r => r.reason), ['Hakaret']);
  assert.equal(inbox.reports[0].targetOwnerStatus, 'active');
  assert.equal(inbox.reports[0].targetOwnerRole, 'user');
  const directoryRow = inbox.userDirectory.find(u => u.id === f.guest.id);
  assert.equal(typeof directoryRow.tokenBalance, 'number');
  assert.ok(directoryRow.createdAt > 0);
  // A query typed with a capital I still finds names stored with a dotless or dotted i.
  assert.ok((await f.service.adminInbox(f.admin, { q: 'DIĞER' })).userDirectory.some(u => u.id === f.other.id));
});

test('reading a chat clears its bell notifications, and a blocked member can still report the chat', async t => {
  const f = await fixture(t);
  await f.cmd(f.guest, 'preferences.save', { privacy: { dmPolicy: 'Herkes' } });
  const threadId = (await f.cmd(f.host, 'chat.direct', { userId: f.guest.id })).result.id;
  await f.cmd(f.host, 'chat.send', { threadId, text: 'Merhaba, maça geliyor musun?' });
  await f.cmd(f.host, 'chat.send', { threadId, text: 'Saat 20:00 uygun mu?' });
  const unread = () => f.store.get("SELECT COUNT(*) AS n FROM notifications WHERE user_id=? AND read_at IS NULL AND dedupe LIKE 'message:%'", [f.guest.id]);
  assert.equal((await unread()).n, 2);
  await f.cmd(f.guest, 'chat.read', { threadId });
  assert.equal((await unread()).n, 0);
  await f.cmd(f.guest, 'user.block', { userId: f.host.id, blocked: true });
  const reportId = (await f.cmd(f.guest, 'report.create', { targetType: 'thread', targetId: threadId, reason: 'Taciz', details: '' })).result.id;
  assert.ok(reportId);
  await assert.rejects(f.cmd(f.other, 'report.create', { targetType: 'thread', targetId: threadId, reason: 'Taciz', details: '' }), fails('FORBIDDEN'));
});

test('a push device is removed when the sign-in it was registered with is revoked or signed out', async t => {
  const f = await fixture(t);
  await f.cmd(f.guest, 'device.register', { platform: 'ios', token: 'a'.repeat(64) });
  const device = await f.store.get('SELECT session_family FROM push_devices WHERE user_id=?', [f.guest.id]);
  assert.ok(device.session_family);
  await f.cmd(f.guest, 'account.session.revoke', { sessionId: f.guest.sessionId });
  assert.equal((await f.store.get('SELECT COUNT(*) AS n FROM push_devices WHERE user_id=?', [f.guest.id])).n, 0);
  await f.cmd(f.host, 'device.register', { platform: 'ios', token: 'b'.repeat(64) });
  await f.auth.logout(f.host);
  assert.equal((await f.store.get('SELECT COUNT(*) AS n FROM push_devices WHERE user_id=?', [f.host.id])).n, 0);
});

test('an athlete can message the organizer of an open listing before joining, unless the organizer closed messages', async t => {
  const f = await fixture(t);
  await assert.rejects(f.cmd(f.guest, 'chat.direct', { userId: f.host.id }), fails('SHARED_ACTIVITY_REQUIRED'));
  await f.cmd(f.host, 'event.create', f.event());
  assert.ok((await f.cmd(f.guest, 'chat.direct', { userId: f.host.id })).result.id);
  await f.cmd(f.host, 'preferences.save', { privacy: { dmPolicy: 'Kapalı' } });
  await assert.rejects(f.cmd(f.other, 'chat.direct', { userId: f.host.id }), fails('DM_DISABLED'));
});

test('quiet hours follow the time zone the device reported; an unknown zone falls back to the server default', async t => {
  const f = await fixture(t);
  f.config.pushUrl = 'https://push.invalid/send';
  await f.cmd(f.host, 'device.register', { platform: 'ios', token: 'new-york-device-token-0001', timeZone: 'America/New_York' });
  await f.cmd(f.guest, 'device.register', { platform: 'ios', token: 'istanbul-device-token-0001', timeZone: 'Not/AZone' });
  assert.equal((await f.store.get('SELECT time_zone FROM push_devices WHERE user_id=?', [f.host.id])).time_zone, 'America/New_York');
  assert.equal((await f.store.get('SELECT time_zone FROM push_devices WHERE user_id=?', [f.guest.id])).time_zone, null);
  let sent = 0;
  t.mock.method(globalThis, 'fetch', async () => { sent += 1; return { ok: true }; });
  for (const user of [f.host, f.guest]) await notify({ db: f.store, now: f.clock() }, user.id, 'social', 'Anına yeni yorum geldi', 'Harika maçtı', 'MEMORIES', 'memory-1', `zone-test:${user.id}`);
  // The fixture clock is 09:00 UTC: noon in Istanbul (delivered), 04:00 in New York (inside the default quiet hours).
  await runJobs(f.service);
  assert.equal(sent, 1);
  f.advance(5 * 3600000); await runJobs(f.service);
  assert.equal(sent, 2);
});

test('muting match reminders hides a new-listing suggestion but never a cancellation', async t => {
  const f = await fixture(t);
  f.config.pushUrl = 'https://push.invalid/send';
  await f.cmd(f.host, 'preferences.save', { notifications: { upcomingMatch: false, quietHours: false } });
  await f.cmd(f.host, 'device.register', { platform: 'ios', token: 'muted-device-token-000001' });
  let sent = 0;
  t.mock.method(globalThis, 'fetch', async () => { sent += 1; return { ok: true }; });
  await notify({ db: f.store, now: f.clock() }, f.host.id, 'matches', 'Yakınında yeni maç ilanı', 'Akşam maçı', 'EVENT', 'event-1', 'new-match:event-1');
  f.advance(1000);
  await notify({ db: f.store, now: f.clock() }, f.host.id, 'matches', 'Maç iptal edildi', 'Akşam maçı', 'EVENT', 'event-1', 'cancel:event-1');
  await runJobs(f.service);
  assert.equal(sent, 1);
  assert.deepEqual((await f.store.all('SELECT status FROM outbox WHERE user_id=? ORDER BY status', [f.host.id])).map(r => r.status), ['delivered', 'skipped']);
});

test('a seat held for a waitlist offer is not free for anyone else, who can queue behind it', async t => {
  const f = await fixture(t);
  const eventId = (await f.cmd(f.host, 'event.create', f.event({ capacity: 2 }))).result.id;
  await f.store.run('INSERT INTO waitlist(event_id,user_id,status,offered_until,created_at) VALUES(?,?,?,?,?)', [eventId, f.guest.id, 'offered', f.clock() + 600000, f.clock()]);
  assert.equal((await f.service.event(f.other, eventId)).reservedSeats, 1);
  assert.equal((await f.service.event(f.guest, eventId)).reservedSeats, 0);
  await assert.rejects(f.cmd(f.other, 'event.join', { eventId }), fails('EVENT_FULL'));
  await f.cmd(f.other, 'event.waitlist', { eventId, action: 'join' });
  assert.equal((await f.store.get('SELECT status FROM waitlist WHERE event_id=? AND user_id=?', [eventId, f.other.id])).status, 'waiting');
});

test('the reporter sees the moderator\'s answer in their report history', async t => {
  const f = await fixture(t);
  const reportId = (await f.cmd(f.guest, 'report.create', { targetType: 'user', targetId: f.host.id, reason: 'Hakaret', details: '' })).result.id;
  assert.equal((await f.service.personalHistory(f.guest, 'reports', {})).items[0].response, null);
  await f.cmd(f.admin, 'admin.report.resolve', { reportId, status: 'dismissed', reason: 'İnceleme sonucunda ihlal bulunamadı.' });
  const item = (await f.service.personalHistory(f.guest, 'reports', {})).items[0];
  assert.equal(item.response, 'İnceleme sonucunda ihlal bulunamadı.');
  assert.equal(item.reply_payload, undefined);
});

test('roster roles go only to current members, one role each, and end with the membership', async t => {
  const f = await fixture(t);
  const teamId = (await f.cmd(f.host, 'team.create', { name: 'Rol Testi FK', sport: 'FOOTBALL', area: 'Kadıköy' })).result.id;
  const payload = async () => JSON.parse((await f.store.get('SELECT payload FROM teams WHERE id=?', [teamId])).payload);
  await assert.rejects(f.cmd(f.host, 'team.update', { teamId, coCaptainId: f.guest.id }), fails('MEMBERSHIP_REQUIRED'));
  await assert.rejects(f.cmd(f.host, 'team.update', { teamId, substituteIds: [f.host.id] }), fails('MEMBERSHIP_REQUIRED'));
  await f.cmd(f.host, 'team.invite', { teamId, userId: f.guest.id });
  await f.cmd(f.guest, 'team.invite.respond', { teamId, accept: true });
  await f.cmd(f.host, 'team.update', { teamId, substituteIds: [f.guest.id] });
  await f.cmd(f.host, 'team.update', { teamId, coCaptainId: f.guest.id });
  assert.equal((await payload()).coCaptainId, f.guest.id);
  assert.deepEqual((await payload()).substituteIds, []);
  await f.cmd(f.host, 'team.member.remove', { teamId, userId: f.guest.id });
  assert.equal((await payload()).coCaptainId, null);
});

test('a block keeps the two people out of each other\'s matches and group chat messages', async t => {
  const f = await fixture(t);
  for (const user of [f.host, f.guest, f.other]) await f.grant(user);
  const eventId = (await f.cmd(f.other, 'event.create', f.event({ capacity: 6 }))).result.id;
  await f.cmd(f.host, 'event.join', { eventId });
  await f.cmd(f.guest, 'event.join', { eventId });
  const threadId = (await f.store.get('SELECT id FROM threads WHERE event_id=?', [eventId])).id;
  await f.cmd(f.host, 'chat.send', { threadId, text: 'Ev sahibinden selam' });
  await f.cmd(f.other, 'chat.send', { threadId, text: 'Organizatörden duyuru' });
  const texts = async actor => (await f.service.messages(actor, threadId)).items.map(m => m.text);
  assert.deepEqual(await texts(f.guest), ['Ev sahibinden selam', 'Organizatörden duyuru']);
  const revision = async () => Number((await f.store.get('SELECT revision FROM thread_revisions WHERE thread_id=?', [threadId]))?.revision ?? 0);
  const before = await revision();
  await f.cmd(f.guest, 'user.block', { userId: f.host.id, blocked: true });
  assert.equal(await revision(), before + 1);
  assert.deepEqual(await texts(f.guest), ['Organizatörden duyuru']);
  await f.cmd(f.guest, 'chat.send', { threadId, text: 'Engelleyenden mesaj' });
  assert.deepEqual(await texts(f.host), ['Ev sahibinden selam', 'Organizatörden duyuru']);
  assert.deepEqual(await texts(f.other), ['Ev sahibinden selam', 'Organizatörden duyuru', 'Engelleyenden mesaj']);
  const notified = async user => !!await f.store.get("SELECT id FROM notifications WHERE user_id=? AND payload LIKE '%Engelleyenden mesaj%'", [user.id]);
  assert.equal(await notified(f.other), true);
  assert.equal(await notified(f.host), false);
  const hosted = (await f.cmd(f.host, 'event.create', f.event({ capacity: 6 }))).result.id;
  await assert.rejects(f.cmd(f.guest, 'event.join', { eventId: hosted }), fails('BLOCKED'));
  const guestHosted = (await f.cmd(f.guest, 'event.create', f.event({ capacity: 6 }))).result.id;
  await assert.rejects(f.cmd(f.host, 'event.join', { eventId: guestHosted }), fails('BLOCKED'));
  await f.cmd(f.guest, 'user.block', { userId: f.host.id, blocked: false });
  assert.deepEqual(await texts(f.guest), ['Ev sahibinden selam', 'Organizatörden duyuru', 'Engelleyenden mesaj']);
  await f.cmd(f.guest, 'event.join', { eventId: hosted });
});

test('a new athlete starts with 200 tokens, once, unless the operator configured another amount', async t => {
  const f = await fixture(t);
  assert.equal(configFromEnv({}).welcomeTokens, 200);
  assert.equal(configFromEnv({ WELCOME_TOKENS: '120' }).welcomeTokens, 120);
  assert.equal(configFromEnv({ WELCOME_TOKENS: '-5' }).welcomeTokens, 200);
  f.config.welcomeTokens = configFromEnv({}).welcomeTokens;
  const rookie = await f.user('rookie');
  const balance = async () => Number((await f.store.get('SELECT COALESCE(SUM(amount),0) AS n FROM wallet_entries WHERE user_id=?', [rookie.id])).n);
  const saved = await f.cmd(rookie, 'profile.save', f.passport('Yeni sporcu'));
  assert.equal(await balance(), 200);
  await f.cmd(rookie, 'profile.save', { ...f.passport('Yeni sporcu'), expectedVersion: saved.result.version });
  assert.equal(await balance(), 200);
});
