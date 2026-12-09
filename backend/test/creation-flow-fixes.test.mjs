import test from 'node:test';
import assert from 'node:assert/strict';
import { fixture } from './helpers.mjs';
import { wallet } from '../src/model.mjs';
import { feeSchedule } from '../src/fees.mjs';
import { runJobs } from '../src/jobs.mjs';

const fails = code => error => error.code === code;
const balance = async (f, actor) => (await f.store.read(db => wallet({ db }, actor.id))).balance;
const application = (extra = {}) => ({ name: 'Örnek Arena', city: 'İstanbul', area: 'Kadıköy', address: 'Örnek Mahallesi Deneme Sokak No 1', sports: ['FOOTBALL'], amenities: [], courts: 2, cancellationHours: 24, hourlyPriceTry: 1200, approximateLocation: { latitude: 40.98765, longitude: 29.03456 }, ...extra });
async function openVenue(f, owner, extra = {}) {
  const created = await f.cmd(owner, 'venue.application.create', application(extra));
  return (await f.cmd(f.admin, 'admin.venue.application.review', { applicationId: created.result.id, expectedVersion: 1, approve: true, response: 'Onaylandı' })).result.venueId;
}
const slot = async (f, owner, venueId, inMs, court = 'Saha 1') => (await f.cmd(owner, 'venue.slot.create', { venueId, court, startsAtEpochMillis: f.clock() + inMs, durationMin: 60, priceMinor: 120000 })).result.id;

test('a venue keeps its exact map pin, and two bookings may carry the same payment reference', async t => {
  const f = await fixture(t); await f.grant(f.guest);
  const first = await openVenue(f, f.host), second = await openVenue(f, f.other, { name: 'İkinci Arena' });
  assert.deepEqual(JSON.parse((await f.store.get('SELECT payload FROM venues WHERE id=?', [first])).payload).approximateLocation, { latitude: 40.98765, longitude: 29.03456 });
  await assert.rejects(f.cmd(f.host, 'venue.application.create', application({ name: 'Bozuk Pin', approximateLocation: { latitude: 140, longitude: 29 } })), fails('INVALID_LOCATION'));
  const bookings = [];
  for (const [owner, venueId, inMs] of [[f.host, first, 50 * 3600000], [f.host, first, 60 * 3600000], [f.other, second, 50 * 3600000]]) {
    const bookingId = (await f.cmd(f.guest, 'booking.create', { slotId: await slot(f, owner, venueId, inMs), splitCount: 1 })).result.id;
    await f.cmd(owner, 'booking.confirm', { bookingId });
    await f.cmd(owner, 'booking.payment.record', { bookingId, reference: 'Nakit' });
    bookings.push(bookingId);
  }
  assert.equal((await f.store.get("SELECT COUNT(*) AS n FROM venue_payments WHERE status='paid' AND provider_ref='Nakit'")).n, 3);
  const mine = (await f.service.bootstrap(f.guest)).venuePayments.find(p => p.id === bookings[0]);
  assert.equal(mine.venueId, first); assert.equal(mine.startsAtEpochMillis, f.clock() + 50 * 3600000); assert.equal(mine.bookingStatus, 'confirmed');
});

test('an unanswered booking can be withdrawn inside the cancellation window; a confirmed one cannot', async t => {
  const f = await fixture(t); await f.grant(f.guest);
  const venueId = await openVenue(f, f.host);
  const waiting = (await f.cmd(f.guest, 'booking.create', { slotId: await slot(f, f.host, venueId, 3 * 3600000), splitCount: 1 })).result.id;
  await f.cmd(f.guest, 'booking.cancel', { bookingId: waiting });
  assert.equal((await f.store.get('SELECT status FROM bookings WHERE id=?', [waiting])).status, 'cancelled');
  const confirmed = (await f.cmd(f.guest, 'booking.create', { slotId: await slot(f, f.host, venueId, 5 * 3600000), splitCount: 1 })).result.id;
  await f.cmd(f.host, 'booking.confirm', { bookingId: confirmed });
  await assert.rejects(f.cmd(f.guest, 'booking.cancel', { bookingId: confirmed }), fails('CANCELLATION_CLOSED'));
});

test('athletes see every open hour of a long plan and no closed one', async t => {
  const f = await fixture(t);
  const venueId = await openVenue(f, f.host);
  const plan = await f.cmd(f.host, 'venue.slot.bulk.create', { venueId, court: 'Saha 1', startsAtEpochMillis: f.clock() + 3600000, days: 28, weekdays: [1, 2, 3, 4, 5, 6, 7], slotsPerDay: 4, durationMin: 60, priceMinor: 120000 });
  assert.ok(plan.result.created > 100);
  const closed = (await f.store.get('SELECT id FROM venue_slots WHERE venue_id=? ORDER BY starts_at LIMIT 1', [venueId])).id;
  await f.cmd(f.host, 'venue.slot.cancel', { slotId: closed, expectedVersion: 1 });
  const seen = (await f.service.bootstrap(f.guest)).venues.find(v => v.id === venueId).slots;
  assert.equal(seen.length, plan.result.created - 1);
  assert.ok(!seen.some(s => s.id === closed));
});

const club = async (f, owner, name) => (await f.cmd(owner, 'team.create', { name, sport: 'FOOTBALL', city: 'İstanbul', area: 'Kadıköy' })).result.id;
async function cup(f, extra = {}) {
  await f.grant(f.host);
  return (await f.cmd(f.host, 'tournament.create', { name: 'Deneme kupası', sport: 'FOOTBALL', capacity: 4, formatCode: 'KNOCKOUT', dates: 'Kasım', rosterSize: 1, ...extra })).result.id;
}
async function twoTeamCup(f, extra = {}) {
  await f.grant(f.guest);
  const home = await club(f, f.host, 'Ev takımı'), away = await club(f, f.guest, 'Konuk takımı'), id = await cup(f, extra);
  await f.cmd(f.host, 'tournament.register', { tournamentId: id, teamId: home, roster: [f.host.id] });
  await f.cmd(f.guest, 'tournament.register', { tournamentId: id, teamId: away, roster: [f.guest.id] });
  return { id, home, away };
}
const fixtureEvent = async (f, id) => f.store.get('SELECT e.* FROM tournament_fixtures x JOIN events e ON e.id=x.event_id WHERE x.tournament_id=?', [id]);

test('a cup that did not fill starts once the organiser lowers the team count', async t => {
  const f = await fixture(t), { id } = await twoTeamCup(f);
  const start = f.clock() + 3 * 3600000;
  await assert.rejects(f.cmd(f.host, 'tournament.schedule', { tournamentId: id, startsAtEpochMillis: start, venue: 'Merkez saha' }), fails('ROSTER_INCOMPLETE'));
  await assert.rejects(f.cmd(f.guest, 'tournament.update', { tournamentId: id, capacity: 2 }), fails('FORBIDDEN'));
  await assert.rejects(f.cmd(f.host, 'tournament.update', { tournamentId: id, capacity: 3 }), fails('INVALID_CAPACITY'));
  await f.cmd(f.host, 'tournament.update', { tournamentId: id, capacity: 2 });
  const view = (await f.service.bootstrap(f.host)).tournaments.find(x => x.id === id);
  assert.equal(view.capacity, 2);
  await f.cmd(f.host, 'tournament.schedule', { tournamentId: id, startsAtEpochMillis: start, venue: 'Merkez saha' });
  await assert.rejects(f.cmd(f.host, 'tournament.update', { tournamentId: id, capacity: 4 }), fails('INVALID_STATE'));
  const league = await cup(f, { formatCode: 'ROUND_ROBIN', capacity: 6, name: 'Deneme ligi' });
  const third = await club(f, f.other, 'Üçüncü takım'); await f.grant(f.other);
  await f.cmd(f.other, 'tournament.register', { tournamentId: league, teamId: third, roster: [f.other.id] });
  await assert.rejects(f.cmd(f.host, 'tournament.update', { tournamentId: league, capacity: 0 }), error => error.status === 400);
  await f.cmd(f.host, 'tournament.update', { tournamentId: league, capacity: 2 });
  assert.equal((await f.store.get('SELECT capacity FROM tournaments WHERE id=?', [league])).capacity, 2);
});

test('a team count below the registered teams is refused', async t => {
  const f = await fixture(t), league = await cup(f, { formatCode: 'ROUND_ROBIN', capacity: 6 });
  await f.grant(f.guest); await f.grant(f.other);
  for (const [actor, name] of [[f.host, 'Bir'], [f.guest, 'İki'], [f.other, 'Üçüncü']]) {
    const teamId = await club(f, actor, `${name} takım`);
    await f.cmd(actor, 'tournament.register', { tournamentId: league, teamId, roster: [actor.id] });
  }
  await assert.rejects(f.cmd(f.host, 'tournament.update', { tournamentId: league, capacity: 2 }), fails('CAPACITY_BELOW_ROSTER'));
  await f.cmd(f.host, 'tournament.update', { tournamentId: league, capacity: 3 });
});

test('a fixture cannot be cancelled alone; its organiser can move it, also after it was missed, and can then close the cup', async t => {
  const f = await fixture(t), { id } = await twoTeamCup(f, { capacity: 2 });
  const venueId = await openVenue(f, f.other, { name: 'Kupa Arena' });
  const start = f.clock() + 3 * 3600000;
  await f.cmd(f.host, 'tournament.schedule', { tournamentId: id, startsAtEpochMillis: start, venue: 'Kupa Arena, Örnek Mahallesi Deneme Sokak No 1 · Kadıköy' });
  let event = await fixtureEvent(f, id);
  assert.equal(JSON.parse(event.payload).venueId, venueId, 'a venue picked from the list is linked to the fixture');
  assert.equal(event.latitude, 40.99);
  assert.ok((await f.service.bootstrap(f.guest)).notifications.some(n => n.destination === 'EVENT' && n.targetId === event.id), 'the roster is told about its fixture');
  await assert.rejects(f.cmd(f.host, 'event.transition', { eventId: event.id, status: 'CANCELLED', expectedVersion: event.version }), fails('OFFICIAL_EVENT'));

  const moved = start + 24 * 3600000;
  await f.cmd(f.host, 'event.update', { eventId: event.id, expectedVersion: event.version, startsAtEpochMillis: moved, venue: 'Mahalle sahası', title: 'Başka başlık', capacity: 40 });
  event = await fixtureEvent(f, id);
  const data = JSON.parse(event.payload);
  assert.equal(Number(event.starts_at), moved); assert.equal(data.venue, 'Mahalle sahası'); assert.equal(data.venueId, null); assert.equal(event.latitude, null);
  assert.notEqual(data.title, 'Başka başlık'); assert.equal(event.capacity, 2);
  await assert.rejects(f.cmd(f.guest, 'event.update', { eventId: event.id, expectedVersion: event.version, startsAtEpochMillis: moved + 3600000 }), error => error.status === 403);

  f.advance(27 * 3600000 + 2 * 3600000); await runJobs(f.service);
  event = await fixtureEvent(f, id);
  assert.equal(event.status, 'COMPLETED');
  await assert.rejects(f.cmd(f.host, 'event.update', { eventId: event.id, expectedVersion: event.version, venue: 'Mahalle sahası' }), error => error.status === 400, 'a missed fixture needs a new time');
  const again = f.clock() + 5 * 3600000;
  await f.cmd(f.host, 'event.update', { eventId: event.id, expectedVersion: event.version, startsAtEpochMillis: again });
  event = await fixtureEvent(f, id);
  assert.equal(Number(event.starts_at), again); assert.equal(event.status, 'FULL');

  f.advance(8 * 3600000); await runJobs(f.service);
  await f.cmd(f.host, 'tournament.cancel', { tournamentId: id });
  assert.equal((await f.store.get('SELECT status FROM tournaments WHERE id=?', [id])).status, 'cancelled');
});

test('coming back to a community or a club is not charged again', async t => {
  const f = await fixture(t); f.autoFees.enabled = false;
  for (const user of [f.host, f.guest]) await f.grant(user, 300);
  const communityId = (await f.cmd(f.host, 'community.create', { name: 'Açık topluluk', area: 'Kadıköy' })).result.id;
  const teamId = await club(f, f.host, 'Davetli kulüp');
  const start = await balance(f, f.guest);
  await f.cmd(f.guest, 'community.join', { communityId });
  await f.cmd(f.guest, 'community.leave', { communityId });
  await f.cmd(f.guest, 'community.join', { communityId });
  assert.equal(await balance(f, f.guest), start - 5);
  for (let round = 0; round < 2; round++) {
    await f.cmd(f.host, 'team.invite', { teamId, userId: f.guest.id });
    await f.cmd(f.guest, 'team.invite.respond', { teamId, accept: true });
    if (!round) await f.cmd(f.guest, 'team.leave', { teamId });
  }
  assert.equal(await balance(f, f.guest), start - 10);
});

test('handing a club or a community over does not make the next one free again', async t => {
  const f = await fixture(t); f.autoFees.enabled = false; f.config.fees = feeSchedule();
  for (const user of [f.host, f.guest]) await f.grant(user, 300);
  const start = await balance(f, f.host);
  const teamId = await club(f, f.host, 'İlk kulüp');
  const communityId = (await f.cmd(f.host, 'community.create', { name: 'İlk topluluk', area: 'Kadıköy' })).result.id;
  assert.equal(await balance(f, f.host), start, 'the first ones are free');
  await f.cmd(f.host, 'team.invite', { teamId, userId: f.guest.id }); await f.cmd(f.guest, 'team.invite.respond', { teamId, accept: true });
  await f.cmd(f.guest, 'community.join', { communityId });
  await f.cmd(f.host, 'team.transfer', { teamId, userId: f.guest.id });
  await f.cmd(f.host, 'community.transfer', { communityId, userId: f.guest.id });
  assert.deepEqual((await f.service.bootstrap(f.host)).myFees, { team: 50, community: 50 });
  await club(f, f.host, 'İkinci kulüp');
  await f.cmd(f.host, 'community.create', { name: 'İkinci topluluk', area: 'Kadıköy' });
  assert.equal(await balance(f, f.host), start - 100);
});

test('declining an invitation that replaced an application returns its fee, and only then', async t => {
  const f = await fixture(t); f.autoFees.enabled = false;
  for (const user of [f.host, f.guest, f.other]) await f.grant(user, 300);
  const communityId = (await f.cmd(f.host, 'community.create', { name: 'Onaylı topluluk', area: 'Kadıköy', access: 'APPROVAL' })).result.id;
  const start = await balance(f, f.guest);
  await f.cmd(f.guest, 'community.join', { communityId });
  await f.cmd(f.guest, 'community.invite.decline', { communityId });
  assert.equal(await balance(f, f.guest), start - 5, 'a waiting applicant cannot take the fee back by declining');
  assert.equal((await f.store.get('SELECT status FROM community_members WHERE community_id=? AND user_id=?', [communityId, f.guest.id])).status, 'pending');
  await f.cmd(f.host, 'community.invite', { communityId, userId: f.guest.id });
  await f.cmd(f.guest, 'community.invite.decline', { communityId });
  assert.equal(await balance(f, f.guest), start);
});

test('a club or community closed with its owner account returns the fee of waiting applicants', async t => {
  const f = await fixture(t); f.autoFees.enabled = false;
  for (const user of [f.host, f.guest]) await f.grant(user, 300);
  const teamId = await club(f, f.host, 'Kapanacak kulüp');
  const communityId = (await f.cmd(f.host, 'community.create', { name: 'Kapanacak topluluk', area: 'Kadıköy', access: 'APPROVAL' })).result.id;
  const start = await balance(f, f.guest);
  await f.cmd(f.guest, 'team.request', { teamId });
  await f.cmd(f.guest, 'community.join', { communityId });
  assert.equal(await balance(f, f.guest), start - 10);
  assert.ok((await f.service.bootstrap(f.guest)).teams.some(team => team.id === teamId), 'a club I applied to is in my data');
  await f.cmd(f.host, 'account.delete', {}); f.advance(2000); await runJobs(f.service);
  assert.equal(await balance(f, f.guest), start);
  assert.equal((await f.store.get("SELECT status FROM join_requests WHERE scope='team' AND scope_id=? AND user_id=?", [teamId, f.guest.id])).status, 'cancelled');
  assert.equal((await f.store.get('SELECT status FROM community_members WHERE community_id=? AND user_id=?', [communityId, f.guest.id])).status, 'left');
});

test('a listing with a 120 character title can still be edited', async t => {
  const f = await fixture(t); await f.grant(f.host);
  const title = 'M'.repeat(120);
  const eventId = (await f.cmd(f.host, 'event.create', f.event({ title }))).result.id;
  const version = (await f.store.get('SELECT version FROM events WHERE id=?', [eventId])).version;
  await f.cmd(f.host, 'event.update', { eventId, expectedVersion: version, title, durationMin: 90 });
  assert.equal(JSON.parse((await f.store.get('SELECT payload FROM events WHERE id=?', [eventId])).payload).durationMin, 90);
});
