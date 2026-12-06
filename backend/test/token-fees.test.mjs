import test from 'node:test';
import assert from 'node:assert/strict';
import { fixture, PAID_FEES } from './helpers.mjs';
import { wallet, settleHolds } from '../src/model.mjs';
import { FEES as DEFAULT_FEES, feeSchedule } from '../src/fees.mjs';
import { configFromEnv } from '../src/config.mjs';

// Most tests below run under the paid schedule the fixture pins.
const FEES = feeSchedule(PAID_FEES);
const balance = (f, actor) => f.store.read(db => wallet({ db }, actor.id));
const venue = { name: 'Ücret test tesisi', city: 'İstanbul', area: 'Kadıköy', address: 'Moda Caddesi 20 Kadıköy', sports: ['TENNIS'], courts: 2 };

test('public configuration publishes the schedule in force', async t => {
  const f = await fixture(t);
  assert.deepEqual((await f.service.configuration()).fees, FEES);
  assert.deepEqual({ ...DEFAULT_FEES }, { team: 50, community: 50, firstTeam: 0, firstCommunity: 0, venueApplication: 0, tournament: 20, listing: 10, emergency: 20, join: 0, eventJoin: 0, communityJoin: 0 });
  assert.deepEqual(configFromEnv({}).fees, DEFAULT_FEES);
  assert.deepEqual(feeSchedule('{"join":7,"emergency":-1,"unknown":3,"team":"x"}'), { ...DEFAULT_FEES, join: 7 });
  assert.deepEqual(feeSchedule('not json'), DEFAULT_FEES);
});

test('launch schedule: entries are free, a first club and community are free, an emergency call costs 20 TKN once', async t => {
  const f = await fixture(t); f.autoFees.enabled = false;
  for (const user of [f.host, f.guest, f.other]) await f.grant(user, 300);
  // Applications made while entries were still paid.
  const gated = (await f.cmd(f.host, 'community.create', { name: 'Eski başvurulu topluluk', area: 'Kadıköy', access: 'APPROVAL' })).result.id;
  const teamId = (await f.cmd(f.host, 'team.create', { name: 'Eski Kulüp', sport: 'FOOTBALL', area: 'Kadıköy', recruitingOpen: true })).result.id;
  await f.cmd(f.other, 'community.join', { communityId: gated });
  const requestId = (await f.cmd(f.other, 'team.request', { teamId })).result.id;
  const held = await balance(f, f.other);
  f.config.fees = feeSchedule();
  assert.deepEqual((await f.service.configuration()).fees, DEFAULT_FEES);

  const start = await balance(f, f.guest);
  const eventId = (await f.cmd(f.host, 'event.create', f.event())).result.id;
  const open = (await f.cmd(f.host, 'community.create', { name: 'Ücretsiz topluluk', area: 'Kadıköy' })).result.id;
  await f.cmd(f.guest, 'event.join', { eventId });
  await f.cmd(f.guest, 'community.join', { communityId: open });
  const freeRequest = (await f.cmd(f.guest, 'team.request', { teamId })).result.id;
  assert.deepEqual(await balance(f, f.guest), start);
  assert.equal((await f.store.get('SELECT COUNT(*) AS n FROM wallet_entries WHERE user_id=? AND ref IN (?,?,?)', [f.guest.id, `event:${eventId}`, `community-join:${open}`, `team-join:${teamId}`])).n, 0);
  await f.cmd(f.guest, 'team.request.cancel', { requestId: freeRequest });

  // What was held under the paid schedule is returned on admission instead of being charged.
  await f.cmd(f.host, 'community.review', { communityId: gated, userId: f.other.id, approve: true });
  await f.cmd(f.host, 'team.request.review', { requestId, approve: true });
  assert.deepEqual(await balance(f, f.other), { balance: held.balance + 10, locked: held.locked - 10 });

  assert.deepEqual((await f.service.bootstrap(f.guest)).myFees, { team: 0, community: 0 });
  await f.cmd(f.guest, 'team.create', { name: 'İlk Kulüp', sport: 'FOOTBALL', area: 'Kadıköy' });
  await f.cmd(f.guest, 'community.create', { name: 'İlk topluluk', area: 'Kadıköy' });
  assert.deepEqual(await balance(f, f.guest), start);
  assert.deepEqual((await f.service.bootstrap(f.guest)).myFees, { team: 50, community: 50 });
  await f.cmd(f.guest, 'team.create', { name: 'İkinci Kulüp', sport: 'BASKETBALL', area: 'Kadıköy' });
  await f.cmd(f.guest, 'community.create', { name: 'İkinci topluluk', area: 'Kadıköy' });
  assert.deepEqual(await balance(f, f.guest), { balance: start.balance - 100, locked: start.locked });

  // The call is charged on top of the refundable listing deposit, once per listing however often it is switched.
  const host = await balance(f, f.host);
  await f.cmd(f.host, 'event.create', f.event({ emergency: true, startsAtEpochMillis: f.clock() + 30 * 3600000 }));
  assert.deepEqual(await balance(f, f.host), { balance: host.balance - 30, locked: host.locked + 10 });
  const version = async () => (await f.store.get('SELECT version FROM events WHERE id=?', [eventId])).version;
  for (const emergency of [true, false, true]) await f.cmd(f.host, 'event.update', { eventId, expectedVersion: await version(), emergency });
  assert.equal((await f.store.get('SELECT COUNT(*) AS n FROM wallet_entries WHERE user_id=? AND ref=?', [f.host.id, `emergency:${eventId}`])).n, 1);
  assert.deepEqual(await balance(f, f.host), { balance: host.balance - 50, locked: host.locked + 10 });
  f.config.fees = feeSchedule('{"emergency":900}');
  await assert.rejects(() => f.cmd(f.host, 'event.create', f.event({ emergency: true, startsAtEpochMillis: f.clock() + 50 * 3600000 })), e => e.code === 'INSUFFICIENT_TOKENS');
  assert.deepEqual(await balance(f, f.host), { balance: host.balance - 50, locked: host.locked + 10 });
});

test('creating a club spends 50 TKN and is rejected without enough balance', async t => {
  const f = await fixture(t); f.autoFees.enabled = false;
  const before = await balance(f, f.host);
  await assert.rejects(() => f.cmd(f.host, 'team.create', { name: 'Parasız kulüp', sport: 'FOOTBALL', area: 'Kadıköy' }), e => e.code === 'INSUFFICIENT_TOKENS');
  await f.grant(f.host, 100);
  await f.cmd(f.host, 'team.create', { name: 'Ücretli kulüp', sport: 'FOOTBALL', area: 'Kadıköy' });
  const after = await balance(f, f.host);
  assert.equal(after.balance, before.balance + 100 - FEES.team);
  assert.equal(after.locked, before.locked);
});

test('venue application holds 50 TKN, refunds on reject/withdraw and consumes on approval', async t => {
  const f = await fixture(t); f.autoFees.enabled = false;
  await assert.rejects(() => f.cmd(f.guest, 'venue.application.create', venue), e => e.code === 'INSUFFICIENT_TOKENS');
  await f.grant(f.guest, 200);
  const start = await balance(f, f.guest);

  const rejected = (await f.cmd(f.guest, 'venue.application.create', venue)).result.id;
  let w = await balance(f, f.guest);
  assert.equal(w.balance, start.balance - FEES.venueApplication); assert.equal(w.locked, start.locked + FEES.venueApplication);
  await f.cmd(f.admin, 'admin.venue.application.review', { applicationId: rejected, expectedVersion: 1, approve: false, response: 'Eksik bilgi var' });
  w = await balance(f, f.guest);
  assert.deepEqual(w, start);

  const withdrawn = (await f.cmd(f.guest, 'venue.application.create', { ...venue, name: 'Geri çekilen tesis' })).result.id;
  await f.cmd(f.guest, 'venue.application.withdraw', { applicationId: withdrawn, expectedVersion: 1 });
  assert.deepEqual(await balance(f, f.guest), start);

  const approved = (await f.cmd(f.guest, 'venue.application.create', { ...venue, name: 'Onaylanan tesis' })).result.id;
  await f.cmd(f.admin, 'admin.venue.application.review', { applicationId: approved, expectedVersion: 1, approve: true, response: 'Onaylandı' });
  w = await balance(f, f.guest);
  assert.equal(w.balance, start.balance - FEES.venueApplication); assert.equal(w.locked, start.locked);
});

test('a listing holds 10 TKN from its organizer and 5 TKN from each athlete who joins', async t => {
  const f = await fixture(t);
  const before = await balance(f, f.host);
  const id = (await f.cmd(f.host, 'event.create', f.event())).result.id;
  const w = await balance(f, f.host);
  assert.equal(w.locked, before.locked + FEES.listing);
  const g0 = await balance(f, f.guest);
  await f.cmd(f.guest, 'event.join', { eventId: id });
  assert.equal((await balance(f, f.guest)).locked, g0.locked + FEES.join);
});

test('a tournament entry holds 5 TKN from the captain: refunded on withdrawal or cancellation, spent on completion', async t => {
  const f = await fixture(t);
  for (const user of [f.host, f.guest, f.other]) await f.grant(user, 200);
  const teamId = (await f.cmd(f.guest, 'team.create', { name: 'Giriş Ücreti FK', sport: 'FOOTBALL', area: 'Kadıköy' })).result.id;
  const create = () => f.cmd(f.host, 'tournament.create', { name: 'Kadıköy Kupası', sport: 'FOOTBALL', format: 'Eleme', capacity: 4, dates: 'Aralık' }).then(r => r.result.id);
  const start = await balance(f, f.guest);
  const first = await create();
  await f.cmd(f.guest, 'tournament.register', { tournamentId: first, teamId });
  assert.deepEqual(await balance(f, f.guest), { balance: start.balance - FEES.join, locked: start.locked + FEES.join });
  await f.cmd(f.guest, 'tournament.register', { tournamentId: first, teamId });
  assert.equal((await balance(f, f.guest)).locked, start.locked + FEES.join);
  await f.cmd(f.guest, 'tournament.withdraw', { tournamentId: first, teamId });
  assert.deepEqual(await balance(f, f.guest), start);
  await f.cmd(f.guest, 'tournament.register', { tournamentId: first, teamId });
  await f.cmd(f.host, 'tournament.registration.remove', { tournamentId: first, teamId, reason: 'Kadro şartı karşılanmadı.' });
  assert.deepEqual(await balance(f, f.guest), start);
  const second = await create();
  await f.cmd(f.guest, 'tournament.register', { tournamentId: second, teamId });
  await f.cmd(f.host, 'tournament.cancel', { tournamentId: second });
  assert.deepEqual(await balance(f, f.guest), start);
  const third = await create();
  await f.cmd(f.guest, 'tournament.register', { tournamentId: third, teamId });
  await f.store.run("UPDATE tournaments SET status='running' WHERE id=?", [third]);
  await f.store.transaction(db => settleHolds({ db, now: f.clock() }, `tournament-entry:${third}:`, { prefix: true, consume: true }));
  assert.deepEqual(await balance(f, f.guest), { balance: start.balance - FEES.join, locked: start.locked });
  const fourth = await create(), left = (await balance(f, f.guest)).balance;
  await f.cmd(f.admin, 'admin.wallet.adjust', { userId: f.guest.id, amount: -(left - FEES.join + 1), reason: 'Test için bakiye düşürüldü' });
  await assert.rejects(() => f.cmd(f.guest, 'tournament.register', { tournamentId: fourth, teamId }), e => e.code === 'INSUFFICIENT_TOKENS');
  assert.equal(await f.store.get('SELECT team_id FROM tournament_members WHERE tournament_id=? AND team_id=?', [fourth, teamId]), undefined);
});

test('joining a community costs 5 TKN: spent when membership starts, returned when an application is declined or withdrawn', async t => {
  const f = await fixture(t);
  for (const user of [f.host, f.guest, f.other]) await f.grant(user, 200);
  const open = (await f.cmd(f.host, 'community.create', { name: 'Açık topluluk', area: 'Kadıköy' })).result.id;
  const gated = (await f.cmd(f.host, 'community.create', { name: 'Onaylı topluluk', area: 'Kadıköy', access: 'APPROVAL' })).result.id;
  const start = await balance(f, f.guest);
  await f.cmd(f.guest, 'community.join', { communityId: open });
  assert.deepEqual(await balance(f, f.guest), { balance: start.balance - FEES.join, locked: start.locked });
  await f.cmd(f.guest, 'community.join', { communityId: open });
  assert.equal((await balance(f, f.guest)).balance, start.balance - FEES.join);
  const joined = await balance(f, f.guest);
  await f.cmd(f.guest, 'community.join', { communityId: gated });
  assert.deepEqual(await balance(f, f.guest), { balance: joined.balance - FEES.join, locked: joined.locked + FEES.join });
  await f.cmd(f.host, 'community.review', { communityId: gated, userId: f.guest.id, approve: false });
  assert.deepEqual(await balance(f, f.guest), joined);
  const other = await balance(f, f.other);
  await f.cmd(f.other, 'community.join', { communityId: gated });
  await f.cmd(f.other, 'community.leave', { communityId: gated });
  assert.deepEqual(await balance(f, f.other), other);
  await f.cmd(f.other, 'community.join', { communityId: gated });
  await f.cmd(f.host, 'community.review', { communityId: gated, userId: f.other.id, approve: true });
  assert.deepEqual(await balance(f, f.other), { balance: other.balance - FEES.join, locked: other.locked });
  await f.cmd(f.other, 'community.leave', { communityId: gated });
  assert.deepEqual(await balance(f, f.other), { balance: other.balance - FEES.join, locked: other.locked });
});

test('joining a club costs 5 TKN: held with the application, spent on admission, charged once when an invitation is accepted', async t => {
  const f = await fixture(t);
  for (const user of [f.host, f.guest, f.other]) await f.grant(user, 200);
  const teamId = (await f.cmd(f.host, 'team.create', { name: 'Giriş Kulübü', sport: 'FOOTBALL', area: 'Kadıköy', recruitingOpen: true })).result.id;
  const start = await balance(f, f.guest);
  let requestId = (await f.cmd(f.guest, 'team.request', { teamId })).result.id;
  assert.deepEqual(await balance(f, f.guest), { balance: start.balance - FEES.join, locked: start.locked + FEES.join });
  await f.cmd(f.guest, 'team.request.cancel', { requestId });
  assert.deepEqual(await balance(f, f.guest), start);
  requestId = (await f.cmd(f.guest, 'team.request', { teamId })).result.id;
  await f.cmd(f.host, 'team.request.review', { requestId, approve: false });
  assert.deepEqual(await balance(f, f.guest), start);
  requestId = (await f.cmd(f.guest, 'team.request', { teamId })).result.id;
  await f.cmd(f.host, 'team.request.review', { requestId, approve: true });
  assert.deepEqual(await balance(f, f.guest), { balance: start.balance - FEES.join, locked: start.locked });
  const other = await balance(f, f.other);
  await f.cmd(f.other, 'team.request', { teamId });
  await f.cmd(f.host, 'team.invite', { teamId, userId: f.other.id });
  await f.cmd(f.other, 'team.invite.respond', { teamId, accept: true });
  assert.deepEqual(await balance(f, f.other), { balance: other.balance - FEES.join, locked: other.locked });
});

test('opening a community spends 50 TKN', async t => {
  const f = await fixture(t); f.autoFees.enabled = false;
  await assert.rejects(() => f.cmd(f.other, 'community.create', { name: 'Parasız topluluk', area: 'Kadıköy' }), e => e.code === 'INSUFFICIENT_TOKENS');
  await f.grant(f.other, 80);
  const before = await balance(f, f.other);
  await f.cmd(f.other, 'community.create', { name: 'Ücretli topluluk', area: 'Kadıköy' });
  assert.equal((await balance(f, f.other)).balance, before.balance - FEES.community);
});

test('an operator can credit or debit a wallet with an audited reason; others cannot', async t => {
  const f = await fixture(t);
  const before = await balance(f, f.guest);
  await assert.rejects(() => f.cmd(f.host, 'admin.wallet.adjust', { userId: f.guest.id, amount: 40, reason: 'Yetkisiz deneme yapılıyor' }), e => e.status === 403);
  await f.cmd(f.admin, 'admin.wallet.adjust', { userId: f.guest.id, amount: 40, reason: 'Destek talebi telafisi' });
  assert.equal((await balance(f, f.guest)).balance, before.balance + 40);
  await f.cmd(f.admin, 'admin.wallet.adjust', { userId: f.guest.id, amount: -15, reason: 'Hatalı bonus geri alındı' });
  assert.equal((await balance(f, f.guest)).balance, before.balance + 25);
  await assert.rejects(() => f.cmd(f.admin, 'admin.wallet.adjust', { userId: f.guest.id, amount: 0, reason: 'Sıfır miktar geçersiz' }), e => e.status === 400);
  await assert.rejects(() => f.cmd(f.admin, 'admin.wallet.adjust', { userId: f.guest.id, amount: -100000, reason: 'Aşırı büyük miktar' }), e => e.status === 400);
  const inbox = await f.service.adminInbox(f.admin, {});
  assert.equal(inbox.userDirectory.find(u => u.id === f.guest.id).tokenBalance, before.balance + 25);
});
