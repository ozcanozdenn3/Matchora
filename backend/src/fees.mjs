// Token fees (TKN). Single source of truth for the backend and the public /v1/config response.
// Launch schedule: the core loop is free. Tokens are taken as refundable deposits against abandoned listings and
// tournaments, for a second club or community, and for the emergency player call.
// `join` covers tournament registration, club admission and venue booking; `eventJoin` and `communityJoin` cover matches
// and communities. A booking's price itself is never taken in tokens: it is paid at the venue.
export const FEES = Object.freeze({ team: 50, community: 50, firstTeam: 0, firstCommunity: 0, venueApplication: 0, tournament: 20, listing: 10, emergency: 20, join: 0, eventJoin: 0, communityJoin: 0 });
export const ENTRY_LABELS = Object.freeze({ tournament: 'Turnuva katılım ücreti', community: 'Topluluk katılım ücreti', team: 'Kulüp katılım ücreti', booking: 'Rezervasyon ücreti' });
export const EMERGENCY_LABEL = 'Acil oyuncu çağrısı ücreti';

/** The schedule in force: the defaults with the operator's overrides (TOKEN_FEES, a JSON object of known keys). Unknown keys and invalid amounts are ignored. */
export function feeSchedule(raw) {
  let overrides = null;
  try { overrides = raw ? JSON.parse(raw) : null; } catch { overrides = null; }
  const schedule = { ...FEES };
  if (overrides && typeof overrides === 'object' && !Array.isArray(overrides)) {
    for (const key of Object.keys(FEES)) if (Number.isInteger(overrides[key]) && overrides[key] >= 0 && overrides[key] <= 1000) schedule[key] = overrides[key];
  }
  return Object.freeze(schedule);
}
/** The schedule a request runs under. */
export const feesOf = ctx => ctx?.config?.fees ?? FEES;
/** What opening a club or a community costs this athlete: the first one they ever ran is `firstTeam`/`firstCommunity`, any further one `team`/`community`. */
export async function creationFee(ctx, kind, userId = ctx.actor.id) {
  const fees = feesOf(ctx), owned = kind === 'team'
    ? await ctx.db.get('SELECT id FROM teams WHERE captain_id=? LIMIT 1', [userId])
    : await ctx.db.get('SELECT id FROM communities WHERE owner_id=? LIMIT 1', [userId]);
  return owned ? fees[kind] : fees[kind === 'team' ? 'firstTeam' : 'firstCommunity'];
}
