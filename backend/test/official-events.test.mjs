import test from 'node:test';
import assert from 'node:assert/strict';
import { fixture } from './helpers.mjs';
import { syncOfficialEvents, OFFICIAL_HOST_SUBJECT } from '../src/official-events.mjs';
import { OFFICIAL_EVENTS } from '../src/official-events-data.mjs';
import { SPORTS } from '../src/sports.mjs';
import { canonicalTurkishCity } from '../src/turkish-locale.mjs';
import { scheduleEngagement } from '../src/engagement.mjs';

// The fixture clock starts on 3 November 2026, 09:00 UTC.
const listing = (extra = {}) => ({
  key: 'synthetic-city-run', title: 'Örnek Şehir Koşusu', sport: 'RUNNING', city: 'adana', area: 'Seyhan',
  venue: 'Merkez Park', date: '2026-11-20', time: '09:30', durationMin: 120, pricePerPersonTry: 650,
  organiser: 'Örnek Belediyesi', details: '10K ve 5K parkurlar.', registrationUrl: 'https://example.invalid/kayit',
  sourceUrl: 'https://example.invalid/etkinlik', checkedOn: '2026-11-01', location: { latitude: 36.9971, longitude: 35.3329 }, ...extra,
});
const sync = (f, listings) => f.store.transaction(db => syncOfficialEvents({ db, now: f.clock(), config: f.config }, listings));
const official = f => f.store.all("SELECT e.* FROM events e JOIN users u ON u.id=e.host_id WHERE u.subject=? ORDER BY e.starts_at", [OFFICIAL_HOST_SUBJECT]);

test('an official listing is published free of charge, under its own account, at its local start time and in its province', async t => {
  const f = await fixture(t);
  await sync(f, [listing()]);
  const [event] = await official(f);
  assert.equal(event.city, 'Adana'); assert.equal(event.district, 'Seyhan'); assert.equal(event.commitment, 0);
  assert.equal(Number(event.starts_at), Date.UTC(2026, 10, 20, 6, 30)); assert.equal(Number(event.ends_at), Date.UTC(2026, 10, 20, 8, 30));
  const guestView = (await f.service.bootstrap(null, { city: 'Adana' })).events.find(e => e.id === event.id);
  assert.ok(guestView, 'a guest browsing Adana sees the listing');
  assert.equal(guestView.official, true); assert.equal(guestView.commitmentTokens, 0); assert.equal(guestView.pricePerPersonTry, 650);
  assert.equal(guestView.networkScope, 'CITY'); assert.equal(guestView.listingType, 'OPEN_MATCH'); assert.equal(guestView.approvalRequired, false);
  assert.match(guestView.description, /Örnek Belediyesi/); assert.match(guestView.description, /example\.invalid\/kayit/); assert.match(guestView.description, /example\.invalid\/etkinlik/);
  assert.match(guestView.description, /Matchora bu etkinliğin düzenleyicisi değil/);
  const host = (await f.service.bootstrap(null, { city: 'Adana' })).players.find(p => p.id === event.host_id);
  assert.match(host.name, /Matchora/);
  assert.equal((await f.service.bootstrap(null, { city: 'İzmir' })).events.some(e => e.id === event.id), false);
});

test('nobody can join, apply to or queue for an official listing, and nothing is charged', async t => {
  const f = await fixture(t);
  await sync(f, [listing()]);
  const [event] = await official(f);
  await f.grant(f.guest, 100);
  const balance = async () => (await f.store.get('SELECT COALESCE(SUM(amount),0) AS n FROM wallet_entries WHERE user_id=?', [f.guest.id])).n;
  const before = await balance();
  for (const [operation, payload] of [['event.join', { eventId: event.id }], ['event.request', { eventId: event.id, position: 'Koşucu', note: '' }], ['event.waitlist', { eventId: event.id, action: 'join' }]])
    await assert.rejects(f.cmd(f.guest, operation, payload), e => e.code === 'OFFICIAL_LISTING' && /resmi/i.test(e.message), operation);
  assert.equal(await balance(), before);
  assert.equal((await f.store.get("SELECT COUNT(*) AS n FROM event_members WHERE event_id=? AND user_id=?", [event.id, f.guest.id])).n, 0);
});

test('the official account cannot be messaged and stays out of player search and rankings', async t => {
  const f = await fixture(t);
  await sync(f, [listing()]);
  const [event] = await official(f);
  await assert.rejects(f.cmd(f.guest, 'chat.direct', { userId: event.host_id }), e => e.status === 403);
  const found = await f.service.searchPlayers(f.guest, {});
  assert.equal(found.items.some(p => p.id === event.host_id), false);
  const boot = await f.service.bootstrap(f.guest, { city: 'Adana' });
  assert.equal(boot.rankings.some(r => r.userId === event.host_id), false);
});

test('syncing again changes nothing, a corrected listing is updated, a withdrawn one is cancelled and a past one is never created', async t => {
  const f = await fixture(t);
  await sync(f, [listing(), listing({ key: 'synthetic-past', date: '2026-11-01' })]);
  let rows = await official(f);
  assert.equal(rows.length, 1, 'the past listing is skipped');
  const [first] = rows;
  await sync(f, [listing()]);
  rows = await official(f);
  assert.equal(rows.length, 1); assert.equal(rows[0].id, first.id); assert.equal(rows[0].version, first.version);
  await sync(f, [listing({ time: '10:00', venue: 'Atatürk Parkı', pricePerPersonTry: 700 })]);
  rows = await official(f);
  assert.equal(rows[0].id, first.id); assert.equal(Number(rows[0].starts_at), Date.UTC(2026, 10, 20, 7, 0));
  assert.equal(JSON.parse(rows[0].payload).venue, 'Atatürk Parkı'); assert.equal(JSON.parse(rows[0].payload).pricePerPersonTry, 700);
  assert.ok(rows[0].version > first.version);
  await sync(f, []);
  rows = await official(f);
  assert.equal(rows[0].status, 'CANCELLED');
  assert.equal((await f.store.get("SELECT COUNT(*) AS n FROM users WHERE subject=?", [OFFICIAL_HOST_SUBJECT])).n, 1);
});

test('publishing official listings sends no "new match nearby" notifications', async t => {
  const f = await fixture(t);
  const athlete = f.passport('Koşucu');
  await f.cmd(f.guest, 'profile.save', { ...athlete, city: 'Adana', area: 'Seyhan', skills: [{ sport: 'RUNNING', level: 'INTERMEDIATE', position: '' }], expectedVersion: 1 });
  await sync(f, [listing()]);
  await f.store.transaction(db => scheduleEngagement({ db, actor: null, now: f.clock(), config: f.config }));
  const [event] = await official(f);
  assert.equal((await f.store.get("SELECT COUNT(*) AS n FROM notifications WHERE dedupe LIKE ?", [`%${event.id}%`])).n, 0);
});

test('every real listing in the data file can be published as written', () => {
  const keys = new Set();
  for (const e of OFFICIAL_EVENTS) {
    assert.ok(!keys.has(e.key), `duplicate key ${e.key}`); keys.add(e.key);
    assert.ok(SPORTS.includes(e.sport), `${e.key}: sport`);
    assert.equal(canonicalTurkishCity(e.city), e.city, `${e.key}: city must be a canonical province name`);
    assert.ok(e.title.length >= 3 && e.title.length <= 60, `${e.key}: short title`);
    assert.ok(e.venue.length >= 2 && e.venue.length <= 160, `${e.key}: venue`);
    assert.ok(e.area.length >= 2 && e.area.length <= 60, `${e.key}: area`);
    assert.match(e.date, /^\d{4}-\d{2}-\d{2}$/); assert.match(e.time, /^\d{2}:\d{2}$/);
    assert.ok(Number.isInteger(e.durationMin) && e.durationMin >= 15 && e.durationMin <= 720, `${e.key}: duration`);
    assert.ok(Number.isInteger(e.pricePerPersonTry) && e.pricePerPersonTry >= 0, `${e.key}: price`);
    assert.match(e.sourceUrl, /^https?:\/\//); assert.match(e.registrationUrl, /^https?:\/\//);
    if (e.location) assert.ok(Math.abs(e.location.latitude - 39) < 4 && Math.abs(e.location.longitude - 35) < 10, `${e.key}: location in Turkey`);
  }
  assert.ok(OFFICIAL_EVENTS.length >= 20);
});

test('the published description of every real listing fits the 2000-character limit', async t => {
  const f = await fixture(t);
  f.advance(Date.UTC(2026, 11, 12, 9) - f.clock());
  await sync(f, OFFICIAL_EVENTS);
  const rows = await official(f);
  assert.ok(rows.length > 0);
  for (const row of rows) assert.ok(JSON.parse(row.payload).description.length <= 2000, JSON.parse(row.payload).title);
});

test('a listing put back after it was withdrawn, or moved to a later date after its original start, is published again', async t => {
  const f = await fixture(t);
  await sync(f, [listing()]);
  await sync(f, []);
  assert.equal((await official(f))[0].status, 'CANCELLED');
  await sync(f, [listing()]);
  assert.equal((await official(f))[0].status, 'PUBLISHED', 'restored after a withdrawal');
  // The original day passes, then the organiser postpones it by a week.
  f.advance(Date.UTC(2026, 10, 20, 9) - f.clock());
  await f.store.transaction(db => db.run("UPDATE events SET status='COMPLETED' WHERE status='PUBLISHED'"));
  await sync(f, [listing({ date: '2026-11-27' })]);
  const [row] = await official(f);
  assert.equal(row.status, 'PUBLISHED'); assert.equal(Number(row.starts_at), Date.UTC(2026, 10, 27, 6, 30));
});

test('a listing a moderator cancelled stays cancelled, and an official listing cannot be edited in the app', async t => {
  const f = await fixture(t);
  await sync(f, [listing()]);
  const [event] = await official(f);
  await assert.rejects(f.cmd(f.admin, 'event.update', { eventId: event.id, expectedVersion: event.version, title: 'Başka başlık' }), e => e.code === 'OFFICIAL_LISTING');
  await f.store.transaction(db => db.run("UPDATE events SET status='CANCELLED' WHERE id=?", [event.id]));
  await sync(f, [listing({ venue: 'Atatürk Parkı' })]);
  assert.equal((await official(f))[0].status, 'CANCELLED');
});

test('the official account is told apart from an athlete when someone tries to message it, and its profile follows the code', async t => {
  const f = await fixture(t);
  await sync(f, [listing()]);
  const [event] = await official(f);
  await assert.rejects(f.cmd(f.guest, 'chat.direct', { userId: event.host_id }), e => e.code === 'DM_DISABLED' && /resmi etkinlik/i.test(e.message));
  await f.store.transaction(db => db.run("UPDATE profiles SET payload=? WHERE user_id=?", [JSON.stringify({ name: 'Eski ad', skills: [] }), event.host_id]));
  await f.store.transaction(db => db.run("UPDATE users SET status='suspended' WHERE id=?", [event.host_id]));
  await sync(f, [listing()]);
  const host = (await f.service.bootstrap(null, { city: 'Adana' })).players.find(p => p.id === event.host_id);
  assert.match(host.name, /Matchora/);
});
