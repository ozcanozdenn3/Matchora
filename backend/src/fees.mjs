// Token fees (TKN). Single source of truth for the backend and the public /v1/config response.
// Schedule: tokens are spent to join a match, a club or a community, to publish a listing or a tournament, to open a
// second club or community, and for the emergency player call. A spend is final; the one exception is the fee of an
// application that ends before it is accepted, which goes back to the applicant (see `hold` and `release` in model.mjs).
// `join` is club admission, `eventJoin` and `communityJoin` cover matches and communities, `tournamentEntry` is a team's
// tournament registration. Booking a venue slot (`booking`) is free; a booking's price itself is never taken in tokens:
// it is paid at the venue.
import { randomUUID } from 'node:crypto';
export const FEES = Object.freeze({ team: 50, community: 50, firstTeam: 0, firstCommunity: 0, venueApplication: 0, tournament: 20, listing: 10, emergency: 20, join: 5, eventJoin: 5, communityJoin: 5, tournamentEntry: 5, booking: 0 });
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
  const opened = owned ?? await ctx.db.get('SELECT id FROM holds WHERE user_id=? AND scope=?', [userId, `first:${kind}`]);
  return opened ? fees[kind] : fees[kind === 'team' ? 'firstTeam' : 'firstCommunity'];
}
/** Remembers that the athlete has opened a club or a community, so handing it over does not make the next one free again. */
export async function markCreated(ctx, kind, userId = ctx.actor.id) {
  await ctx.db.run("INSERT INTO holds(id,user_id,scope,amount,status) VALUES(?,?,?,0,'consumed') ON CONFLICT(user_id,scope) DO NOTHING", [randomUUID(), userId, `first:${kind}`]);
}
