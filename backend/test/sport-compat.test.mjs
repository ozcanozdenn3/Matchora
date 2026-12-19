import test from 'node:test';
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import sharp from 'sharp';
import { PGlite } from '@electric-sql/pglite';
import { PostgresStore } from '../src/store.mjs';
import { Auth } from '../src/auth.mjs';
import { MatchoraService } from '../src/service.mjs';
import { configFromEnv } from '../src/config.mjs';
import { createApi, createFetchHandler } from '../src/server.mjs';
import { LEGACY_SPORTS, NEW_SPORTS } from '../src/sports.mjs';
import { legacyCatalog, legacyCatalogView } from '../src/sport-compat.mjs';
import { fixture, PAID_FEES } from './helpers.mjs';

const NEW_CLIENT = { 'X-Matchora-Catalog': '2' };
const legacyCodes = new Set(LEGACY_SPORTS);
const plain = value => JSON.parse(JSON.stringify(value));
const deepFreeze = value => { if (value && typeof value === 'object') { Object.values(value).forEach(deepFreeze); Object.freeze(value); } return value; };

/** Fails when a branch code unknown to the released apps is left anywhere in an answer. */
function assertLegacyOnly(value, label) {
  const body = JSON.stringify(value);
  for (const code of NEW_SPORTS) assert.equal(body.includes(`"${code}"`), false, `${label}: ${code} reached an old app`);
  (function walk(node, path) {
    if (Array.isArray(node)) return node.forEach((item, index) => walk(item, `${path}[${index}]`));
    if (!node || typeof node !== 'object') return;
    for (const [key, item] of Object.entries(node)) {
      if (key === 'sport' && item !== '') assert.ok(legacyCodes.has(item), `${label}: ${path}.sport = ${item}`);
      if (key === 'sports') assert.ok(item.every(code => legacyCodes.has(code)) && new Set(item).size === item.length, `${label}: ${path}.sports = ${item}`);
      walk(item, `${path}.${key}`);
    }
  })(value, '$');
}

async function listen(t, f) {
  const server = createApi(f.service, f.auth);
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  t.after(async () => { server.realtime.close(); server.closeAllConnections(); await new Promise(resolve => server.close(resolve)); });
  const base = `http://127.0.0.1:${server.address().port}`;
  const auth = name => ({ Authorization: `Bearer ${f.sessions[name].accessToken}` });
  const get = async (path, headers = {}) => { const response = await fetch(base + path, { headers }); assert.equal(response.status, 200, path); return response.json(); };
  const post = async (path, body, headers = {}) => {
    const response = await fetch(base + path, { method: 'POST', headers: { 'Content-Type': 'application/json', 'Idempotency-Key': randomUUID(), ...headers }, body: JSON.stringify(body) });
    return { status: response.status, body: await response.json() };
  };
  return { server, base, auth, get, post };
}

const skill = sport => ({ sport, level: 'INTERMEDIATE', position: '' });
async function saveSkills(f, actor, name, sports, extra = {}) {
  const version = (await f.service.bootstrap(actor)).profile.version;
  return f.cmd(actor, 'profile.save', { ...f.passport(name), skills: sports.map(skill), expectedVersion: version, ...extra });
}

/** Records a 1.6 app would create: every record type holds branch codes the released apps do not know. */
async function seedNewCatalog(f) {
  await f.grant(f.host, 5000);
  await saveSkills(f, f.host, 'Ev sahibi', ['FOOTBALL', 'OIL_WRESTLING', 'ESPORTS_DOTA2']);
  const ids = {};
  ids.event = (await f.cmd(f.host, 'event.create', f.event({ mode: 'SOCIAL', sport: 'OIL_WRESTLING', title: 'Kırkpınar hazırlık' }))).result.id;
  ids.game = (await f.cmd(f.host, 'event.create', { ...f.event({ mode: 'SOCIAL', sport: 'ESPORTS_DOTA2', title: 'Akşam lobisi' }), gamePlatform: 'PC', gameServer: 'TR' })).result.id;
  ids.legacy = (await f.cmd(f.host, 'event.create', f.event({ title: 'Halı saha' }))).result.id;
  ids.custom = (await f.cmd(f.host, 'event.create', { ...f.event({ mode: 'SOCIAL', sport: 'CUSTOM', title: 'Kılıç kalkan gösterisi' }), customSportName: 'Kılıç Kalkan' })).result.id;
  ids.team = (await f.cmd(f.host, 'team.create', { name: 'Minder Takımı', sport: 'BRAZILIAN_JIU_JITSU', area: 'Kadıköy' })).result.id;
  ids.tournament = (await f.cmd(f.host, 'tournament.create', { name: 'Sentetik Kupa', sport: 'ESPORTS_DOTA2', capacity: 4, dates: '12–14 Aralık', gamePlatform: 'PC' })).result.id;
  ids.community = (await f.cmd(f.host, 'community.create', { name: 'Patika Topluluğu', area: 'Kadıköy', city: 'İstanbul', sport: 'TRAIL_RUNNING', sports: ['TRAIL_RUNNING', 'FOOTBALL', 'MOUNTAIN_BIKING'] })).result.id;
  ids.venue = (await f.cmd(f.admin, 'venue.create', { name: 'Sentetik Spor Salonu', city: 'İstanbul', area: 'Kadıköy', sports: ['FOOTBALL', 'OIL_WRESTLING', 'CURLING'], courts: 2 })).result.id;
  ids.application = (await f.cmd(f.guest, 'venue.application.create', { name: 'Sentetik Kort', city: 'İstanbul', area: 'Kadıköy', address: 'Örnek Sokak No: 1, Kadıköy', sports: ['PADEL', 'BEACH_TENNIS'], courts: 1 })).result.id;
  const upload = await f.service.upload(f.host, await sharp({ create: { width: 8, height: 8, channels: 3, background: 'red' } }).jpeg().toBuffer(), 'image/jpeg');
  ids.memory = (await f.cmd(f.host, 'memory.create', { caption: 'Uçuş günü', sport: 'PARAGLIDING', area: 'Kadıköy', city: 'İstanbul', uploadId: upload.id })).result.id;
  return ids;
}

test('only a catalog header of 2 or more leaves legacy mode', () => {
  for (const headers of [undefined, {}, { 'x-matchora-catalog': '' }, { 'x-matchora-catalog': '0' }, { 'x-matchora-catalog': '1' }, { 'x-matchora-catalog': 'abc' }, { 'x-matchora-catalog': '-2' }])
    assert.equal(legacyCatalog(headers), true, JSON.stringify(headers));
  for (const value of ['2', ' 2 ', '3', '2, 2', '10']) assert.equal(legacyCatalog({ 'x-matchora-catalog': value }), false, value);
});

test('the legacy view rewrites new codes and never touches its source', () => {
  const player = { id: 'p1', skills: [{ sport: 'FOOTBALL', rating: 1000 }, { sport: 'OIL_WRESTLING', rating: 1200 }] };
  const source = deepFreeze({
    events: [{ id: 'e1', sport: 'OIL_WRESTLING', customSportName: null, title: 'MMA gecesi' }, { id: 'e2', sport: 'FOOTBALL', customSportName: null },
      { id: 'e3', sport: 'ESPORTS_DOTA2', customSportName: '  ', gamePlatform: 'PC' }, { id: 'e4', sport: 'CUSTOM', customSportName: 'Kılıç Kalkan' },
      { id: 'e5', sport: 'BMX', customSportName: 'Mahalle BMX' }, { id: 'e6', sport: 'SPINNING' }],
    venues: [{ id: 'v1', sports: ['FOOTBALL', 'MMA', 'KENDO', 'CUSTOM'] }, { id: 'v2', sports: ['TENNIS'] }, { id: 'v3', sports: ['BACKGAMMON', 'FOOTBALL', 'OKEY'] }],
    players: [player, player],
    profile: { skills: player.skills, skillArchive: { FOOTBALL: { sport: 'FOOTBALL', rating: 900 }, MMA: { sport: 'MMA', rating: 1100 } } },
    name: 'BMX', tags: ['MMA'], note: null, count: 3
  });
  const before = plain(source), view = legacyCatalogView(source);
  assert.deepEqual(source, before);
  assert.deepEqual(view.events[0], { id: 'e1', sport: 'CUSTOM', customSportName: 'Yağlı Güreş', title: 'MMA gecesi' });
  assert.equal(view.events[1], source.events[1]);
  assert.deepEqual(view.events[2], { id: 'e3', sport: 'CUSTOM', customSportName: 'Dota 2', gamePlatform: 'PC' });
  assert.equal(view.events[3], source.events[3]);
  assert.deepEqual(view.events[4], { id: 'e5', sport: 'CUSTOM', customSportName: 'Mahalle BMX' });
  assert.deepEqual(view.events[5], { id: 'e6', sport: 'CUSTOM', customSportName: 'Spinning' });
  assert.deepEqual(view.venues[0].sports, ['FOOTBALL', 'CUSTOM']);
  assert.equal(view.venues[1], source.venues[1]);
  assert.deepEqual(view.venues[2].sports, ['CUSTOM', 'FOOTBALL']);
  assert.deepEqual(view.players[0].skills, [{ sport: 'FOOTBALL', rating: 1000 }, { sport: 'CUSTOM', customSportName: 'Yağlı Güreş', rating: 1200 }]);
  assert.deepEqual(view.profile.skillArchive, { FOOTBALL: { sport: 'FOOTBALL', rating: 900 } });
  assert.equal(view.name, 'BMX');
  assert.equal(view.tags, source.tags);
  assertLegacyOnly({ ...view, name: '', tags: [] }, 'view');
  const english = legacyCatalogView(source, 'en');
  assert.equal(english.events[0].customSportName, 'Oil Wrestling');
  assert.equal(english.events[5].customSportName, 'Indoor Cycling');
  assert.equal(english.events[4].customSportName, 'Mahalle BMX');
  assert.deepEqual(source, before);
});

test('the legacy view hands back the same object when nothing needs rewriting', () => {
  const rows = Array.from({ length: 5000 }, (_, index) => ({ id: `e${index}`, sport: LEGACY_SPORTS[index % 63], customSportName: null,
    participantIds: ['a', 'b'], sports: ['FOOTBALL', 'CUSTOM'], nested: { skills: [{ sport: 'TENNIS' }] } }));
  const value = { events: rows, serverTime: 1 };
  assert.equal(legacyCatalogView(value), value);
  for (const primitive of [null, undefined, 5, 'OIL_WRESTLING', true]) assert.equal(legacyCatalogView(primitive), primitive);
  const stamp = new Date(0), list = ['OIL_WRESTLING'];
  assert.equal(legacyCatalogView(stamp), stamp);
  assert.equal(legacyCatalogView(list), list);
  // A sports list that is not a list of codes is left alone.
  const odd = { sports: 'OIL_WRESTLING', sport: 7 };
  assert.equal(legacyCatalogView(odd), odd);
});

test('an old app gets CUSTOM and the branch name everywhere; a 1.6 app gets the real codes', async t => {
  const f = await fixture(t), ids = await seedNewCatalog(f), { auth, get } = await listen(t, f);
  const direct = plain(await f.service.bootstrap(f.host));

  const modern = await get('/v1/bootstrap', { ...auth('host'), ...NEW_CLIENT });
  assert.deepEqual(modern, direct);
  assert.equal(modern.events.find(e => e.id === ids.event).sport, 'OIL_WRESTLING');
  assert.equal(modern.events.find(e => e.id === ids.event).customSportName, null);
  assert.equal(modern.teams.find(x => x.id === ids.team).sport, 'BRAZILIAN_JIU_JITSU');
  assert.equal(modern.tournaments.find(x => x.id === ids.tournament).sport, 'ESPORTS_DOTA2');
  assert.deepEqual(modern.venues.find(x => x.id === ids.venue).sports, ['FOOTBALL', 'OIL_WRESTLING', 'CURLING']);
  assert.deepEqual(modern.communities.find(x => x.id === ids.community).sports, ['TRAIL_RUNNING', 'FOOTBALL', 'MOUNTAIN_BIKING']);
  assert.equal(modern.memories.find(x => x.id === ids.memory).sport, 'PARAGLIDING');
  assert.deepEqual(modern.profile.skills.map(s => s.sport), ['FOOTBALL', 'OIL_WRESTLING', 'ESPORTS_DOTA2']);

  const legacy = await get('/v1/bootstrap', auth('host'));
  assertLegacyOnly(legacy, 'bootstrap');
  assert.deepEqual(legacy, plain(legacyCatalogView(direct)));
  const byId = (list, id) => list.find(item => item.id === id);
  assert.deepEqual([byId(legacy.events, ids.event).sport, byId(legacy.events, ids.event).customSportName], ['CUSTOM', 'Yağlı Güreş']);
  const game = byId(legacy.events, ids.game);
  assert.deepEqual([game.sport, game.customSportName, game.gamePlatform, game.gameServer], ['CUSTOM', 'Dota 2', 'PC', 'TR']);
  assert.deepEqual([byId(legacy.events, ids.legacy).sport, byId(legacy.events, ids.legacy).customSportName], ['FOOTBALL', null]);
  assert.deepEqual([byId(legacy.events, ids.custom).sport, byId(legacy.events, ids.custom).customSportName], ['CUSTOM', 'Kılıç Kalkan']);
  assert.deepEqual([byId(legacy.teams, ids.team).sport, byId(legacy.teams, ids.team).customSportName], ['CUSTOM', 'Brezilya Jiu-Jitsu']);
  assert.deepEqual([byId(legacy.tournaments, ids.tournament).sport, byId(legacy.tournaments, ids.tournament).customSportName], ['CUSTOM', 'Dota 2']);
  assert.deepEqual(byId(legacy.venues, ids.venue).sports, ['FOOTBALL', 'CUSTOM']);
  const community = byId(legacy.communities, ids.community);
  assert.deepEqual([community.sport, community.customSportName, community.sports], ['CUSTOM', 'Patika Koşusu', ['CUSTOM', 'FOOTBALL']]);
  assert.deepEqual([byId(legacy.memories, ids.memory).sport, byId(legacy.memories, ids.memory).customSportName], ['CUSTOM', 'Yamaç Paraşütü']);
  assert.deepEqual(legacy.profile.skills.map(s => [s.sport, s.customSportName ?? null]), [['FOOTBALL', null], ['CUSTOM', 'Yağlı Güreş'], ['CUSTOM', 'Dota 2']]);
  assert.ok(legacy.players.find(p => p.id === f.host.id).skills.some(s => s.sport === 'CUSTOM' && s.customSportName === 'Dota 2'));
  assert.ok(legacy.rankings.some(r => r.userId === f.host.id && r.sport === 'CUSTOM' && r.customSportName === 'Yağlı Güreş'));
  // Everything but the branch fields is identical for both kinds of client.
  assert.equal(legacy.events.length, modern.events.length);
  assert.deepEqual({ ...byId(legacy.events, ids.event), sport: 'OIL_WRESTLING', customSportName: null }, byId(modern.events, ids.event));

  // Feeds, catalog pages, details and lookups.
  const pages = ['/v1/events', '/v1/events?sport=OIL_WRESTLING', `/v1/events/${ids.event}`, `/v1/events/${ids.game}`, '/v1/catalog/teams', `/v1/catalog/teams/${ids.team}`,
    '/v1/catalog/tournaments', `/v1/catalog/tournaments/${ids.tournament}`, '/v1/catalog/communities', `/v1/catalog/communities/${ids.community}`, '/v1/catalog/venues',
    `/v1/catalog/venues/${ids.venue}`, '/v1/catalog/venues?sport=CURLING', '/v1/memories?mode=newest&seed=sabit', '/v1/rankings?sport=OIL_WRESTLING&scope=national',
    `/v1/players/${f.host.id}?sport=OIL_WRESTLING`, '/v1/players/search?sport=ESPORTS_DOTA2', '/v1/history/matches', '/v1/notifications', '/v1/account/export'];
  for (const path of pages) {
    const reader = path.startsWith('/v1/players/search') ? 'guest' : 'host';
    const old = await get(path, auth(reader)), current = await get(path, { ...auth(reader), ...NEW_CLIENT });
    assertLegacyOnly(old, path);
    assert.deepEqual(old, plain(legacyCatalogView(current)), path);
  }
  const feed = await get('/v1/events?sport=OIL_WRESTLING', auth('guest'));
  assert.deepEqual(feed.items.map(e => [e.id, e.sport, e.customSportName]), [[ids.event, 'CUSTOM', 'Yağlı Güreş']]);
  assert.equal((await get('/v1/events?sport=OIL_WRESTLING', { ...auth('guest'), ...NEW_CLIENT })).items[0].sport, 'OIL_WRESTLING');
  assert.deepEqual((await get('/v1/catalog/venues?sport=CURLING', {})).items.map(v => v.sports), [['FOOTBALL', 'CUSTOM']]);
  assert.equal((await get(`/v1/catalog/teams/${ids.team}`, NEW_CLIENT)).item.sport, 'BRAZILIAN_JIU_JITSU');
  assert.ok((await get('/v1/players/search?sport=ESPORTS_DOTA2', { ...auth('guest'), ...NEW_CLIENT })).items.some(p => p.id === f.host.id));

  // The applicant and the moderation inbox.
  const applicant = await get('/v1/bootstrap', auth('guest'));
  assertLegacyOnly(applicant, 'applicant bootstrap');
  assert.deepEqual(applicant.venueApplications.find(a => a.id === ids.application).sports, ['PADEL', 'CUSTOM']);
  const inbox = await get('/v1/admin/inbox', auth('admin'));
  assert.deepEqual(inbox.venueApplications.find(a => a.id === ids.application).sports, ['PADEL', 'CUSTOM']);
  assert.deepEqual((await get('/v1/admin/inbox', { ...auth('admin'), ...NEW_CLIENT })).venueApplications.find(a => a.id === ids.application).sports, ['PADEL', 'BEACH_TENNIS']);
});

test('answers to old apps are unchanged while no new code is stored', async t => {
  const f = await fixture(t), { auth, get } = await listen(t, f);
  await f.grant(f.host, 500);
  await f.cmd(f.host, 'event.create', f.event());
  await f.cmd(f.host, 'event.create', { ...f.event({ mode: 'SOCIAL', sport: 'CUSTOM' }), customSportName: 'Kılıç Kalkan' });
  await f.cmd(f.host, 'team.create', { name: 'Eski Takım', sport: 'CUSTOM', area: 'Kadıköy' });
  const direct = plain(await f.service.bootstrap(f.host));
  assert.deepEqual(await get('/v1/bootstrap', auth('host')), direct);
  assert.deepEqual(await get('/v1/bootstrap', { ...auth('host'), ...NEW_CLIENT }), direct);
  assert.equal(direct.teams[0].sport, 'CUSTOM');
  assert.equal('customSportName' in direct.teams[0], false);
});

test('command answers follow the caller: full snapshot, compact changes and replays', async t => {
  const f = await fixture(t), { auth, post } = await listen(t, f);
  await f.grant(f.guest, 500);
  // An old app may still send a new code (for example from a deep link); it is accepted and answered in its own terms.
  const payload = f.event({ mode: 'SOCIAL', sport: 'KITESURFING', title: 'Rüzgar günü' }), key = randomUUID();
  const created = await post('/v1/commands/event.create', payload, { ...auth('guest'), 'Idempotency-Key': key });
  assert.equal(created.status, 200);
  assertLegacyOnly(created.body, 'command snapshot');
  const mine = created.body.snapshot.events.find(e => e.id === created.body.result.id);
  assert.deepEqual([mine.sport, mine.customSportName], ['CUSTOM', 'Uçurtma Sörfü']);
  assert.equal((await f.store.get('SELECT sport FROM events WHERE id=?', [mine.id])).sport, 'KITESURFING');

  const replay = await post('/v1/commands/event.create', payload, { ...auth('guest'), ...NEW_CLIENT, 'Idempotency-Key': key });
  assert.equal(replay.body.replayed, true);
  assert.equal(replay.body.snapshot.events.find(e => e.id === mine.id).sport, 'KITESURFING');

  const compact = await post('/v1/commands/event.create', f.event({ mode: 'SOCIAL', sport: 'ESPORTS_BRAWL_STARS', title: 'Hızlı maç' }), { ...auth('guest'), Prefer: 'return=changes' });
  assert.deepEqual([compact.body.changes.event.sport, compact.body.changes.event.customSportName], ['CUSTOM', 'Brawl Stars']);
  assertLegacyOnly(compact.body, 'compact changes');
  const modern = await post('/v1/commands/event.create', f.event({ mode: 'SOCIAL', sport: 'ESPORTS_BRAWL_STARS', title: 'Hızlı maç 2' }), { ...auth('guest'), ...NEW_CLIENT, Prefer: 'return=changes' });
  assert.deepEqual([modern.body.changes.event.sport, modern.body.changes.event.customSportName], ['ESPORTS_BRAWL_STARS', null]);

  const bad = await post('/v1/commands/event.create', f.event({ sport: 'NOT_A_SPORT' }), auth('guest'));
  assert.deepEqual([bad.status, bad.body.error.code], [400, 'INVALID_INPUT']);
});

test('the branch name follows the language of a non-Turkish device and stays Turkish otherwise', async t => {
  const f = await fixture(t), { auth, get } = await listen(t, f);
  await f.grant(f.host, 500);
  const eventId = (await f.cmd(f.host, 'event.create', f.event({ mode: 'SOCIAL', sport: 'OIL_WRESTLING' }))).result.id;
  await f.cmd(f.guest, 'device.register', { platform: 'ios', token: 'synthetic-device-token-0001', languageTag: 'de-DE' });
  await f.cmd(f.other, 'device.register', { platform: 'android', token: 'synthetic-device-token-0002', languageTag: 'tr-TR' });
  const name = async headers => (await get(`/v1/events/${eventId}`, headers)).customSportName;
  assert.equal(await name(auth('guest')), 'Oil Wrestling');
  assert.equal(await name(auth('other')), 'Yağlı Güreş');
  assert.equal(await name(auth('host')), 'Yağlı Güreş');
  assert.equal(await name({}), 'Yağlı Güreş');
  assert.equal(await name({ ...auth('guest'), ...NEW_CLIENT }), null);
});

test('the Supabase Edge Function entry applies the same rule', async t => {
  const f = await fixture(t), ids = await seedNewCatalog(f), handler = createFetchHandler(f.service, f.auth);
  const call = async (path, headers = {}) => {
    const response = await handler(new Request(`https://edge.example/functions/v1/matchora-api${path}`, { headers }));
    assert.equal(response.status, 200, path);
    return response.json();
  };
  const token = { Authorization: `Bearer ${f.sessions.host.accessToken}` };
  const legacy = await call('/v1/bootstrap', token), modern = await call('/v1/bootstrap', { ...token, 'x-matchora-catalog': '2' });
  assertLegacyOnly(legacy, 'edge bootstrap');
  assert.deepEqual(legacy, plain(legacyCatalogView(modern)));
  assert.equal(modern.events.find(e => e.id === ids.event).sport, 'OIL_WRESTLING');
  assert.deepEqual((await call(`/v1/catalog/venues/${ids.venue}`)).item.sports, ['FOOTBALL', 'CUSTOM']);
  assert.deepEqual((await call(`/v1/catalog/venues/${ids.venue}`, NEW_CLIENT)).item.sports, ['FOOTBALL', 'OIL_WRESTLING', 'CURLING']);
  const command = await handler(new Request('https://edge.example/functions/v1/matchora-api/v1/commands/event.create', { method: 'POST',
    headers: { ...token, 'Content-Type': 'application/json', 'Idempotency-Key': randomUUID(), Prefer: 'return=changes' },
    body: JSON.stringify(f.event({ mode: 'SOCIAL', sport: 'CURLING', title: 'Buz pisti' })) }));
  assert.deepEqual((await command.json()).changes.event.customSportName, 'Curling');
});

test('browsers may send the catalog header', async t => {
  const f = await fixture(t), { base } = await listen(t, f), origin = 'https://app.example';
  f.config.corsOrigins.add(origin);
  const response = await fetch(`${base}/v1/bootstrap`, { method: 'OPTIONS', headers: { Origin: origin, 'Access-Control-Request-Headers': 'x-matchora-catalog' } });
  assert.equal(response.status, 204);
  assert.ok(response.headers.get('access-control-allow-headers').toLowerCase().split(',').includes('x-matchora-catalog'));
  assert.equal((await fetch(`${base}/v1/bootstrap`, { headers: { Origin: 'https://other.example', ...NEW_CLIENT } })).status, 403);
});

/** Reads server-sent events one by one from an open stream. */
function eventReader(response) {
  const reader = response.body.getReader(), decoder = new TextDecoder();
  let buffer = '';
  return async () => {
    for (;;) {
      const end = buffer.indexOf('\n\n');
      if (end >= 0) {
        const frame = buffer.slice(0, end); buffer = buffer.slice(end + 2);
        const data = frame.split('\n').find(line => line.startsWith('data: '));
        if (data) return JSON.parse(data.slice(6));
        continue;
      }
      const { done, value } = await reader.read();
      assert.equal(done, false, 'live connection ended before an event arrived');
      buffer += decoder.decode(value, { stream: true });
    }
  };
}

test('realtime messages are rewritten per connection', async t => {
  const f = await fixture(t), { server, base, auth } = await listen(t, f), abort = new AbortController();
  t.after(() => abort.abort());
  const open = async headers => eventReader(await fetch(`${base}/v1/realtime`, { headers, signal: AbortSignal.any([abort.signal, AbortSignal.timeout(8000)]) }));
  const legacy = await open(auth('host'));
  assert.deepEqual(await legacy(), { type: 'invalidate' });
  const modern = await open({ ...auth('host'), ...NEW_CLIENT });
  assert.deepEqual(await modern(), { type: 'invalidate' });
  const clients = [...server.realtime.connections.get(f.host.id)];
  assert.deepEqual(clients.map(client => client.legacyCatalog), [true, false]);
  const message = deepFreeze({ type: 'listing', event: { id: 'e1', sport: 'ESPORTS_DOTA2', customSportName: null }, venue: { sports: ['CURLING', 'FOOTBALL'] } });
  for (const client of clients) server.realtime.send(client, message);
  assert.deepEqual(await legacy(), { type: 'listing', event: { id: 'e1', sport: 'CUSTOM', customSportName: 'Dota 2' }, venue: { sports: ['CUSTOM', 'FOOTBALL'] } });
  assert.deepEqual(await modern(), message);
  // Today's hints carry no branch and reach both kinds of client untouched.
  server.realtime.invalidate([f.host.id], null, 'thread-1');
  assert.deepEqual(await legacy(), { type: 'invalidate', threadId: 'thread-1' });
  assert.deepEqual(await modern(), { type: 'invalidate', threadId: 'thread-1' });
});

test('an old app that echoes CUSTOM back cannot erase the branches it could not show', async t => {
  const f = await fixture(t), ids = await seedNewCatalog(f), { auth, post } = await listen(t, f);
  const old = (actor, operation, payload) => f.service.command(actor, operation, payload, randomUUID(), { legacyCatalog: true });
  const stored = async (table, id) => JSON.parse((await f.store.get(`SELECT payload FROM ${table} WHERE ${table === 'profiles' ? 'user_id' : 'id'}=?`, [id])).payload);

  // Passport: the two hidden skills come back as CUSTOM twice; saving the bio must keep them and their ratings.
  const version = async () => (await f.service.bootstrap(f.other)).profile.version;
  await saveSkills(f, f.other, 'Diğer sporcu', ['FOOTBALL', 'OIL_WRESTLING', 'ESPORTS_DOTA2']);
  const profile = await stored('profiles', f.other.id);
  profile.skills.find(s => s.sport === 'OIL_WRESTLING').rating = 1234;
  await f.store.run('UPDATE profiles SET payload=? WHERE user_id=?', [JSON.stringify(profile), f.other.id]);
  const echoed = await post('/v1/commands/profile.save', { ...f.passport('Diğer sporcu'), bio: 'Yeni biyografi', expectedVersion: await version(),
    skills: [skill('FOOTBALL'), { ...skill('CUSTOM'), level: 'PRO' }, skill('CUSTOM')] }, auth('other'));
  assert.equal(echoed.status, 200);
  let saved = await stored('profiles', f.other.id);
  assert.equal(saved.bio, 'Yeni biyografi');
  assert.deepEqual(saved.skills.map(s => [s.sport, s.level, s.rating]), [['FOOTBALL', 'INTERMEDIATE', 1000], ['OIL_WRESTLING', 'INTERMEDIATE', 1234], ['ESPORTS_DOTA2', 'INTERMEDIATE', 1000]]);
  assert.deepEqual(echoed.body.snapshot.profile.skills.map(s => s.sport), ['FOOTBALL', 'CUSTOM', 'CUSTOM']);
  // The same echo from a 1.6 app would be two CUSTOM skills, which a passport cannot hold.
  await assert.rejects(f.cmd(f.other, 'profile.save', { ...f.passport('Diğer sporcu'), expectedVersion: await version(), skills: [skill('FOOTBALL'), skill('CUSTOM'), skill('CUSTOM')] }), { code: 'INVALID_INPUT' });
  // Removing the custom entries in the old app removes what they stood for.
  await old(f.other, 'profile.save', { ...f.passport('Diğer sporcu'), expectedVersion: await version(), skills: [skill('FOOTBALL'), skill('TENNIS')] });
  assert.deepEqual((await stored('profiles', f.other.id)).skills.map(s => s.sport), ['FOOTBALL', 'TENNIS']);
  // A 1.6 app is taken at its word.
  await saveSkills(f, f.other, 'Diğer sporcu', ['OIL_WRESTLING', 'FOOTBALL']);
  await f.cmd(f.other, 'profile.save', { ...f.passport('Diğer sporcu'), expectedVersion: await version(), skills: [skill('CUSTOM'), skill('FOOTBALL')] });
  assert.deepEqual((await stored('profiles', f.other.id)).skills.map(s => s.sport), ['CUSTOM', 'FOOTBALL']);
  // A real CUSTOM skill next to a hidden one: both survive an old app's save.
  await saveSkills(f, f.other, 'Diğer sporcu', ['CUSTOM', 'FOOTBALL', 'CURLING']);
  await old(f.other, 'profile.save', { ...f.passport('Diğer sporcu'), expectedVersion: await version(), skills: [skill('CUSTOM'), skill('FOOTBALL'), skill('CUSTOM')] });
  assert.deepEqual((await stored('profiles', f.other.id)).skills.map(s => s.sport), ['CUSTOM', 'CURLING', 'FOOTBALL']);
  // An old app with nothing hidden behaves exactly as before.
  await saveSkills(f, f.other, 'Diğer sporcu', ['FOOTBALL']);
  await old(f.other, 'profile.save', { ...f.passport('Diğer sporcu'), expectedVersion: await version(), skills: [skill('TENNIS'), skill('CUSTOM')] });
  assert.deepEqual((await stored('profiles', f.other.id)).skills.map(s => s.sport), ['TENNIS', 'CUSTOM']);

  // Community: primary branch and list.
  let community = await stored('communities', ids.community);
  await old(f.host, 'community.update', { communityId: ids.community, expectedVersion: community.version, name: 'Patika Dostları', description: '', access: 'OPEN', sport: 'CUSTOM', sports: ['CUSTOM', 'FOOTBALL'] });
  community = await stored('communities', ids.community);
  assert.deepEqual([community.name, community.sport, [...community.sports].sort()], ['Patika Dostları', 'TRAIL_RUNNING', ['FOOTBALL', 'MOUNTAIN_BIKING', 'TRAIL_RUNNING']]);
  await old(f.host, 'community.update', { communityId: ids.community, expectedVersion: community.version, name: 'Patika Dostları', description: '', access: 'OPEN', sport: 'FOOTBALL', sports: ['FOOTBALL'] });
  community = await stored('communities', ids.community);
  assert.deepEqual([community.sport, community.sports], ['FOOTBALL', ['FOOTBALL']]);

  // Venue: the old app's list holds CUSTOM once for both hidden branches.
  let venue = await stored('venues', ids.venue);
  await old(f.admin, 'venue.update', { venueId: ids.venue, expectedVersion: venue.version, name: 'Sentetik Spor Merkezi', city: 'İstanbul', area: 'Kadıköy', sports: ['FOOTBALL', 'CUSTOM'], courts: 2, cancellationHours: 24 });
  venue = await stored('venues', ids.venue);
  assert.deepEqual([venue.name, [...venue.sports].sort()], ['Sentetik Spor Merkezi', ['CURLING', 'FOOTBALL', 'OIL_WRESTLING']]);
  await f.cmd(f.admin, 'venue.update', { venueId: ids.venue, expectedVersion: venue.version, name: 'Sentetik Spor Merkezi', city: 'İstanbul', area: 'Kadıköy', sports: ['FOOTBALL', 'CUSTOM'], courts: 2, cancellationHours: 24 });
  assert.deepEqual((await stored('venues', ids.venue)).sports, ['FOOTBALL', 'CUSTOM']);

  // Shared memory.
  let memory = await stored('memories', ids.memory);
  await old(f.host, 'memory.update', { memoryId: ids.memory, expectedVersion: memory.version, caption: 'Uçuş günü, düzeltildi', sport: 'CUSTOM' });
  memory = await stored('memories', ids.memory);
  assert.deepEqual([memory.caption, memory.sport], ['Uçuş günü, düzeltildi', 'PARAGLIDING']);
  await old(f.host, 'memory.update', { memoryId: ids.memory, expectedVersion: memory.version, sport: 'RUNNING' });
  assert.equal((await stored('memories', ids.memory)).sport, 'RUNNING');
});

test('the PostgreSQL engine stores new codes and manual names and answers old apps the same way', async t => {
  const pg = new PGlite(); t.after(() => pg.close());
  await pg.exec('CREATE ROLE anon; CREATE ROLE authenticated;');
  for (const name of ['001_core.sql', '003_integrations.sql', '005_product_workflows.sql', '006_push_delivery.sql', '007_social_completion.sql', '008_venue_applications.sql',
    '009_multi_court_slots.sql', '010_private_event_locations.sql', '011_indexes_and_sync.sql', '012_discovery_history.sql', '013_upload_receipts.sql',
    '014_identity_cleanup_history.sql', '015_admin_system.sql', '016_push_device_locale.sql', '017_push_device_session.sql', '002_postgres_security.sql', '018_venue_payment_reference.sql'])
    await pg.exec(await readFile(new URL(`../migrations/${name}`, import.meta.url), 'utf8'));
  const query = async (sql, params) => { const result = await pg.query(sql, params); return { rows: result.rows, rowCount: result.affectedRows }; };
  const store = new PostgresStore({ query, connect: async () => ({ query, release() {} }) });
  const config = configFromEnv({ DEV_AUTH_ENABLED: 'true', WELCOME_TOKENS: '20', TOKEN_FEES: PAID_FEES, CHECKIN_SECRET: 'x'.repeat(32) });
  const now = Date.UTC(2026, 10, 3, 9), clock = () => now;
  const auth = new Auth(store, config, clock), service = new MatchoraService(store, config, null, clock), handler = createFetchHandler(service, auth);
  const session = await auth.devLogin({ identity: 'postgres-catalog' }), actor = await auth.actor(session.accessToken);
  const passport = { name: 'Postgres Sporcu', city: 'İstanbul', area: 'Kadıköy', birthYear: 1995, skills: [skill('OIL_WRESTLING'), { ...skill('CUSTOM'), customSportName: 'Matrak' }] };
  await service.command(actor, 'profile.save', passport, 'postgres-catalog-profile');
  const eventId = (await service.command(actor, 'event.create', { title: 'Postgres lobisi', sport: 'ESPORTS_DOTA2', venue: 'Online lobi', city: 'İstanbul', area: 'Online',
    capacity: 5, startsAtEpochMillis: now + 3600000, durationMin: 60, mode: 'SOCIAL', gamePlatform: 'PC' }, 'postgres-catalog-event')).result.id;
  const call = async (path, headers = {}) => {
    const response = await handler(new Request(`https://edge.example/functions/v1/matchora-api${path}`, { headers: { Authorization: `Bearer ${session.accessToken}`, ...headers } }));
    assert.equal(response.status, 200, path);
    return response.json();
  };
  const modern = await call('/v1/bootstrap', NEW_CLIENT);
  assert.equal(modern.events.find(e => e.id === eventId).sport, 'ESPORTS_DOTA2');
  assert.deepEqual(modern.profile.skills.map(s => [s.sport, s.customSportName ?? null]), [['OIL_WRESTLING', null], ['CUSTOM', 'Matrak']]);
  assert.deepEqual(modern.profile.customSportNames, ['Matrak']);
  let legacy = await call('/v1/bootstrap');
  assertLegacyOnly(legacy, 'postgres bootstrap');
  assert.deepEqual(legacy, plain(legacyCatalogView(modern)));
  assert.deepEqual(legacy.profile.skills.map(s => [s.sport, s.customSportName]), [['CUSTOM', 'Yağlı Güreş'], ['CUSTOM', 'Matrak']]);
  assert.equal(legacy.events.find(e => e.id === eventId).customSportName, 'Dota 2');
  // The device language decides the label for this session only after it is registered; the lookup is cached per server instance.
  await service.command(actor, 'device.register', { platform: 'ios', token: 'synthetic-device-token-0003', languageTag: 'en-US' }, 'postgres-catalog-device');
  const english = createFetchHandler(service, auth);
  const answer = await (await english(new Request(`https://edge.example/v1/events/${eventId}`, { headers: { Authorization: `Bearer ${session.accessToken}` } }))).json();
  assert.equal(answer.customSportName, 'Dota 2');
  const profile = (await (await english(new Request('https://edge.example/v1/bootstrap', { headers: { Authorization: `Bearer ${session.accessToken}` } }))).json()).profile;
  assert.deepEqual(profile.skills.map(s => s.customSportName), ['Oil Wrestling', 'Matrak']);
  const peer = await auth.actor((await auth.devLogin({ identity: 'postgres-catalog-peer' })).accessToken);
  await service.command(peer, 'profile.save', { ...passport, name: 'Postgres Rakip', skills: [skill('TENNIS')] }, 'postgres-catalog-peer-profile');
  assert.deepEqual((await service.searchPlayers(peer, { sport: 'OIL_WRESTLING' })).items.map(p => p.id), [actor.id]);
});
