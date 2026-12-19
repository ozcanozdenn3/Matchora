import test from 'node:test';
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { SPORTS, LEGACY_SPORTS, NEW_SPORTS, SPORT_CATALOG, sportLabel, isGameSport, isNewSport } from '../src/sports.mjs';
import { fixture } from './helpers.mjs';

// The codes every released app (iOS 1.1–1.5, Android 1.2) was built with, in their wire order.
const RELEASED = ['FOOTBALL', 'TENNIS', 'PADEL', 'BASKETBALL', 'VOLLEYBALL', 'RUNNING', 'SWIMMING', 'TABLE_TENNIS', 'BADMINTON', 'FITNESS',
  'PILATES_YOGA', 'CYCLING', 'HANDBALL', 'FUTSAL', 'RUGBY', 'AMERICAN_FOOTBALL', 'BASEBALL', 'SOFTBALL', 'CRICKET', 'HOCKEY', 'ICE_HOCKEY',
  'WATER_POLO', 'BEACH_VOLLEYBALL', 'SQUASH', 'PICKLEBALL', 'BOXING', 'KICKBOXING', 'WRESTLING', 'JUDO', 'KARATE', 'TAEKWONDO', 'FENCING',
  'ATHLETICS', 'GYMNASTICS', 'WEIGHTLIFTING', 'CROSSFIT', 'DANCE', 'HIKING', 'CLIMBING', 'ORIENTEERING', 'TRIATHLON', 'ROWING', 'CANOEING',
  'SAILING', 'SURFING', 'DIVING', 'SKIING', 'SNOWBOARDING', 'ICE_SKATING', 'SKATEBOARDING', 'ROLLER_SKATING', 'GOLF', 'ARCHERY', 'EQUESTRIAN',
  'BOWLING', 'BILLIARDS', 'DARTS', 'ESPORTS_FC', 'ESPORTS_VALORANT', 'ESPORTS_LOL', 'ESPORTS_CS2', 'CHESS', 'CUSTOM'];

test('the catalog holds 186 codes and the 63 released ones keep their wire order', () => {
  assert.equal(RELEASED.length, 63);
  assert.deepEqual(LEGACY_SPORTS, RELEASED);
  assert.deepEqual(SPORTS.slice(0, 63), RELEASED);
  assert.equal(SPORTS.length, 186);
  assert.equal(new Set(SPORTS).size, 186);
  assert.equal(NEW_SPORTS.length, 123);
  assert.deepEqual(SPORTS.slice(63), NEW_SPORTS);
  assert.ok(SPORTS.every(code => /^[A-Z][A-Z0-9_]*$/.test(code)));
  assert.ok(NEW_SPORTS.every(code => isNewSport(code) && !RELEASED.includes(code)));
  assert.ok(RELEASED.every(code => !isNewSport(code)));
});

test('every code carries its tab, family and labels', () => {
  assert.deepEqual(SPORT_CATALOG.map(item => item.code).sort(), [...SPORTS].sort());
  const count = filter => SPORT_CATALOG.filter(filter).length;
  assert.equal(count(item => item.tab === 'SPORT'), 131);
  assert.equal(count(item => item.tab === 'GAME'), 54);
  assert.deepEqual(SPORT_CATALOG.filter(item => item.tab === 'CUSTOM').map(item => item.code), ['CUSTOM']);
  const families = {};
  for (const item of SPORT_CATALOG) families[item.family] = (families[item.family] ?? 0) + 1;
  assert.deepEqual(families, { 'Takım': 22, 'Raket': 7, 'Dövüş': 17, 'Su': 17, 'Kış': 8, 'Açık hava & macera': 22, 'Antrenman': 19,
    'Hedef & beceri': 14, 'Engelli sporları': 5, 'Mobil': 12, 'PC & Konsol': 27, 'Zeka & masa': 15, 'Özel / Diğer': 1 });
  for (const item of SPORT_CATALOG) {
    assert.ok(item.label.trim().length >= 2 && item.label === item.label.trim(), `${item.code}: Turkish label`);
    assert.equal(sportLabel(item.code), item.label);
    if (isNewSport(item.code)) assert.ok(item.labelEn?.trim().length >= 2, `${item.code}: English label`);
    assert.equal(sportLabel(item.code, 'en'), item.labelEn ?? item.label);
    assert.equal(isGameSport(item.code), item.tab === 'GAME');
  }
  // Display order inside a family follows the approved list.
  assert.deepEqual(SPORT_CATALOG.filter(item => item.family === 'Raket').map(item => item.code),
    ['TENNIS', 'PADEL', 'TABLE_TENNIS', 'BADMINTON', 'SQUASH', 'PICKLEBALL', 'BEACH_TENNIS']);
  assert.deepEqual(SPORT_CATALOG.filter(item => item.family === 'Zeka & masa').map(item => item.code).slice(0, 4), ['CHESS', 'BACKGAMMON', 'OKEY', 'BATAK']);
  assert.equal(sportLabel('ESPORTS_FC'), 'EA SPORTS FC');
  assert.equal(sportLabel('PILATES_YOGA'), 'Pilates & Yoga');
  assert.equal(sportLabel('OIL_WRESTLING'), 'Yağlı Güreş');
  assert.equal(sportLabel('OIL_WRESTLING', 'en'), 'Oil Wrestling');
  assert.equal(sportLabel('SPINNING', 'en'), 'Indoor Cycling');
  assert.equal(sportLabel('MANGALA', 'en'), 'Mancala');
  assert.equal(sportLabel('CUSTOM'), 'Özel / Diğer');
  assert.equal(sportLabel('NOT_A_SPORT'), 'NOT_A_SPORT');
  assert.equal(SPORT_CATALOG.some(item => /poker/i.test(item.code + item.label)), false);
  // Every e-sport and mind game is a game; nothing else is.
  assert.ok(SPORTS.filter(code => code.startsWith('ESPORTS_')).every(isGameSport));
  for (const code of ['CHESS', 'BACKGAMMON', 'OKEY', 'TRIVIA', 'SPEEDCUBING']) assert.equal(isGameSport(code), true, code);
  for (const code of ['FOOTBALL', 'DARTS', 'BILLIARDS', 'DRONE_RACING', 'TABLE_FOOTBALL', 'CUSTOM']) assert.equal(isGameSport(code), false, code);
});

test('all 186 codes are accepted as a listing branch', async t => {
  const f = await fixture(t);
  await f.grant(f.host, 5000);
  for (const sport of SPORTS) {
    const payload = { ...f.event({ mode: 'SOCIAL', sport }), ...(sport === 'CUSTOM' ? { customSportName: 'Kılıç Kalkan' } : {}) };
    const response = await f.service.command(f.host, 'event.create', payload, randomUUID(), { compact: true });
    assert.equal(response.changes.event.sport, sport);
  }
  const stored = await f.store.all('SELECT DISTINCT sport FROM events');
  assert.equal(stored.length, 186);
});

test('all 186 codes are accepted in passports, venues, filters and lookups', async t => {
  const f = await fixture(t);
  for (let i = 0; i < SPORTS.length; i += 10) {
    const skills = SPORTS.slice(i, i + 10).map(sport => ({ sport, level: 'INTERMEDIATE', position: '' }));
    const version = (await f.service.bootstrap(f.other)).profile.version;
    const saved = await f.cmd(f.other, 'profile.save', { ...f.passport('Diğer sporcu'), skills, expectedVersion: version });
    assert.deepEqual(saved.result.profile.skills.map(skill => skill.sport), skills.map(skill => skill.sport));
  }
  for (let i = 0; i < SPORTS.length; i += 20) {
    const sports = SPORTS.slice(i, i + 20);
    const venueId = (await f.cmd(f.admin, 'venue.create', { name: `Sentetik Tesis ${i}`, city: 'İstanbul', area: 'Kadıköy', sports, courts: 1 })).result.id;
    assert.deepEqual(JSON.parse((await f.store.get('SELECT payload FROM venues WHERE id=?', [venueId])).payload).sports, sports);
    const communityId = (await f.cmd(f.host, 'community.create', { name: `Sentetik Topluluk ${i}`, area: 'Kadıköy', city: 'İstanbul', sports })).result.id;
    assert.deepEqual(JSON.parse((await f.store.get('SELECT payload FROM communities WHERE id=?', [communityId])).payload).sports, sports);
  }
  for (const sport of SPORTS) {
    for (const kind of ['teams', 'tournaments', 'communities', 'venues']) await f.service.catalog(f.host, kind, { sport, limit: 1 });
    await f.service.rankings(f.host, { sport, scope: 'national' });
    await f.service.player(f.host, f.guest.id, sport);
    await f.service.searchPlayers(f.host, { sport, limit: 1 });
    await f.service.personalHistory(f.host, 'matches', { sport });
  }
  await assert.rejects(f.service.catalog(f.host, 'teams', { sport: 'NOT_A_SPORT' }), { code: 'INVALID_INPUT' });
});

test('new sport and game codes work like their released siblings', async t => {
  const f = await fixture(t);
  await f.grant(f.host, 2000);
  for (const sport of ['MMA', 'ESPORTS_DOTA2', 'BACKGAMMON']) {
    const game = isGameSport(sport);
    const teamId = (await f.cmd(f.host, 'team.create', { name: `Takım ${sport}`, sport, area: 'Kadıköy' })).result.id;
    const tournamentId = (await f.cmd(f.host, 'tournament.create', { name: `Kupa ${sport}`, sport, capacity: 4, dates: '12–14 Aralık',
      ...(game ? { gamePlatform: 'PC', serverRegion: 'TR' } : {}) })).result.id;
    const eventId = (await f.cmd(f.host, 'event.create', { ...f.event({ mode: 'SOCIAL', sport }),
      ...(game ? { gamePlatform: 'PC', gameServer: 'TR', voiceChannel: 'Discord', hostGameTag: 'oyuncu#1' } : {}) })).result.id;
    const snapshot = await f.service.bootstrap(f.host);
    assert.equal(snapshot.teams.find(team => team.id === teamId).sport, sport);
    const tournament = snapshot.tournaments.find(item => item.id === tournamentId);
    assert.equal(tournament.sport, sport);
    const event = snapshot.events.find(item => item.id === eventId);
    assert.equal(event.sport, sport);
    if (game) { assert.equal(event.gamePlatform, 'PC'); assert.equal(event.gameServer, 'TR'); assert.equal(tournament.gamePlatform, 'PC'); }
    assert.deepEqual((await f.service.events(f.host, { sport })).items.map(item => item.id), [eventId]);
    assert.deepEqual((await f.service.catalog(f.host, 'teams', { sport })).items.map(item => item.id), [teamId]);
  }
  // A competitive listing still needs the branch in the passport, whatever the code.
  await assert.rejects(f.cmd(f.host, 'event.create', f.event({ sport: 'MMA' })), { code: 'PROFILE_SPORT_REQUIRED' });
  const version = (await f.service.bootstrap(f.host)).profile.version;
  await f.cmd(f.host, 'profile.save', { ...f.passport('Ev sahibi'), expectedVersion: version,
    skills: [{ sport: 'FOOTBALL', level: 'INTERMEDIATE', position: '' }, { sport: 'MMA', level: 'ADVANCED', position: '' }] });
  await f.cmd(f.host, 'event.create', f.event({ sport: 'MMA' }));
  assert.ok((await f.service.rankings(f.host, { sport: 'MMA', scope: 'national' })).items.some(row => row.userId === f.host.id));
});
