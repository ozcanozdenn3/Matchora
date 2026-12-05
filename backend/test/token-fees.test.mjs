import test from 'node:test';
import assert from 'node:assert/strict';
import { fixture } from './helpers.mjs';
import { wallet } from '../src/model.mjs';
import { FEES } from '../src/fees.mjs';

const balance = (f, actor) => f.store.read(db => wallet({ db }, actor.id));
const venue = { name: 'Ücret test tesisi', city: 'İstanbul', area: 'Kadıköy', address: 'Moda Caddesi 20 Kadıköy', sports: ['TENNIS'], courts: 2 };

test('public configuration publishes the token fee schedule', async t => {
  const f = await fixture(t);
  assert.deepEqual((await f.service.configuration()).fees, FEES);
  assert.equal(FEES.team, 50); assert.equal(FEES.venueApplication, 50); assert.equal(FEES.join, 10); assert.equal(FEES.listing, 10);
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

test('listing and joining an event keep their 10 TKN commitment', async t => {
  const f = await fixture(t);
  const before = await balance(f, f.host);
  const id = (await f.cmd(f.host, 'event.create', f.event())).result.id;
  const w = await balance(f, f.host);
  assert.equal(w.locked, before.locked + FEES.listing);
  const g0 = await balance(f, f.guest);
  await f.cmd(f.guest, 'event.join', { eventId: id });
  assert.equal((await balance(f, f.guest)).locked, g0.locked + FEES.join);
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
