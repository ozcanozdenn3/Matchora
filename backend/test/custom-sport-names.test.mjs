import test from 'node:test';
import assert from 'node:assert/strict';
import sharp from 'sharp';
import { fixture } from './helpers.mjs';

const stored = async (f, table, id) => JSON.parse((await f.store.get(`SELECT payload FROM ${table} WHERE ${table === 'profiles' ? 'user_id' : 'id'}=?`, [id])).payload);
const invalid = { code: 'INVALID_INPUT' };
// The last three look long enough to a plain length check but show nothing (zero-width and control characters).
const BAD_NAMES = ['a', 'x'.repeat(61), '   ', 5, ['Kılıç Kalkan'], {}, '\u200B\u200B\u2060', 'a\u200B', '\u0007\u0008'];
const skill = (sport, extra = {}) => ({ sport, level: 'INTERMEDIATE', position: '', ...extra });
const profileVersion = async (f, actor) => (await f.service.bootstrap(actor)).profile.version;
const jpeg = () => sharp({ create: { width: 8, height: 8, channels: 3, background: 'blue' } }).jpeg().toBuffer();

test('a team stores a manual branch name with CUSTOM and returns it wherever the team is returned', async t => {
  const f = await fixture(t);
  const teamId = (await f.cmd(f.host, 'team.create', { name: 'Kılıç Kalkan Ekibi', sport: 'CUSTOM', area: 'Kadıköy', customSportName: '  Kılıç Kalkan ' })).result.id;
  assert.equal((await stored(f, 'teams', teamId)).customSportName, 'Kılıç Kalkan');
  assert.equal((await f.service.bootstrap(f.guest)).teams.find(team => team.id === teamId).customSportName, 'Kılıç Kalkan');
  assert.equal((await f.service.bootstrap()).teams.find(team => team.id === teamId).customSportName, 'Kılıç Kalkan');
  assert.equal((await f.service.catalogItem(f.guest, 'teams', teamId)).item.customSportName, 'Kılıç Kalkan');
  assert.equal((await f.service.catalog(null, 'teams', { sport: 'CUSTOM' })).items.find(team => team.id === teamId).customSportName, 'Kılıç Kalkan');

  // What the released apps send: no field at all, and the record carries none.
  const plainId = (await f.cmd(f.guest, 'team.create', { name: 'Adsız Özel Takım', sport: 'CUSTOM', area: 'Kadıköy' })).result.id;
  assert.equal('customSportName' in await stored(f, 'teams', plainId), false);
  const nullId = (await f.cmd(f.other, 'team.create', { name: 'Boş Adlı Takım', sport: 'CUSTOM', area: 'Kadıköy', customSportName: null })).result.id;
  assert.equal('customSportName' in await stored(f, 'teams', nullId), false);
  // The name belongs to CUSTOM only.
  const footballId = (await f.cmd(f.admin, 'team.create', { name: 'Futbol Takımı', sport: 'FOOTBALL', area: 'Kadıköy', customSportName: 'Yok sayılır' })).result.id;
  assert.equal('customSportName' in await stored(f, 'teams', footballId), false);
  for (const customSportName of BAD_NAMES)
    await assert.rejects(f.cmd(f.host, 'team.create', { name: 'Geçersiz Takım', sport: 'CUSTOM', area: 'Kadıköy', customSportName }), invalid, JSON.stringify(customSportName));

  // The captain can name the branch later; edits that do not mention it keep it.
  await f.cmd(f.guest, 'team.update', { teamId: plainId, expectedVersion: 1, customSportName: 'Matrak' });
  assert.equal((await stored(f, 'teams', plainId)).customSportName, 'Matrak');
  await f.cmd(f.guest, 'team.update', { teamId: plainId, description: 'Yeni açıklama' });
  assert.deepEqual([(await stored(f, 'teams', plainId)).customSportName, (await stored(f, 'teams', plainId)).description], ['Matrak', 'Yeni açıklama']);
  await f.cmd(f.admin, 'team.update', { teamId: footballId, customSportName: 'Yok sayılır', description: 'Futbol' });
  assert.equal('customSportName' in await stored(f, 'teams', footballId), false);
  await assert.rejects(f.cmd(f.guest, 'team.update', { teamId: plainId, customSportName: 'a' }), invalid);
});

test('a team match and a tournament fixture carry the manual branch name of their team or tournament', async t => {
  const f = await fixture(t); await f.grant(f.host, 500);
  for (const [actor, name] of [[f.host, 'Ev sahibi'], [f.other, 'Diğer sporcu']])
    await f.cmd(actor, 'profile.save', { ...f.passport(name), expectedVersion: await profileVersion(f, actor), skills: [skill('FOOTBALL'), skill('CUSTOM')] });
  const home = (await f.cmd(f.host, 'team.create', { name: 'Matrak Ev', sport: 'CUSTOM', area: 'Kadıköy', customSportName: 'Matrak' })).result.id;
  const away = (await f.cmd(f.other, 'team.create', { name: 'Matrak Konuk', sport: 'CUSTOM', area: 'Kadıköy' })).result.id;
  const challenge = (await f.cmd(f.host, 'challenge.create', { fromTeamId: home, toTeamId: away, proposedTime: 'Bugün', venue: 'Final sahası', startsAtEpochMillis: f.clock() + 600000 })).result.id;
  const matchId = (await f.cmd(f.other, 'challenge.respond', { challengeId: challenge, accept: true })).result.eventId;
  const match = (await f.service.bootstrap(f.host)).events.find(event => event.id === matchId);
  assert.deepEqual([match.sport, match.customSportName], ['CUSTOM', 'Matrak']);

  const cup = (await f.cmd(f.host, 'tournament.create', { name: 'Matrak Kupası', sport: 'CUSTOM', customSportName: 'Matrak', capacity: 2, dates: 'Kasım' })).result.id;
  assert.equal((await f.service.bootstrap(f.host)).tournaments.find(item => item.id === cup).customSportName, 'Matrak');
  await f.cmd(f.host, 'tournament.register', { tournamentId: cup, teamId: home });
  await f.cmd(f.other, 'tournament.register', { tournamentId: cup, teamId: away });
  await f.cmd(f.host, 'tournament.schedule', { tournamentId: cup, startsAtEpochMillis: f.clock() + 1200000, venue: 'Kupa sahası' });
  const fixtures = await f.store.all('SELECT e.id FROM tournament_fixtures x JOIN events e ON e.id=x.event_id WHERE x.tournament_id=?', [cup]);
  assert.equal(fixtures.length, 1);
  const fixtureEvent = (await f.service.bootstrap(f.host)).events.find(event => event.id === fixtures[0].id);
  assert.deepEqual([fixtureEvent.sport, fixtureEvent.customSportName], ['CUSTOM', 'Matrak']);
});

test('listings and tournaments keep their existing manual name rules', async t => {
  const f = await fixture(t); await f.grant(f.host, 500);
  await assert.rejects(f.cmd(f.host, 'event.create', f.event({ mode: 'SOCIAL', sport: 'CUSTOM' })), invalid);
  const eventId = (await f.cmd(f.host, 'event.create', { ...f.event({ mode: 'SOCIAL', sport: 'CUSTOM' }), customSportName: 'Kılıç Kalkan' })).result.id;
  const footballId = (await f.cmd(f.host, 'event.create', { ...f.event(), customSportName: 'Yok sayılır' })).result.id;
  const snapshot = await f.service.bootstrap(f.host);
  assert.equal(snapshot.events.find(event => event.id === eventId).customSportName, 'Kılıç Kalkan');
  assert.equal(snapshot.events.find(event => event.id === footballId).customSportName, null);
  const named = (await f.cmd(f.host, 'tournament.create', { name: 'Özel Kupa', sport: 'CUSTOM', customSportName: 'Kılıç Kalkan', capacity: 4, dates: 'Aralık' })).result.id;
  const unnamed = (await f.cmd(f.host, 'tournament.create', { name: 'Adsız Kupa', sport: 'CUSTOM', capacity: 4, dates: 'Aralık' })).result.id;
  const tournaments = (await f.service.bootstrap(f.host)).tournaments;
  assert.equal(tournaments.find(item => item.id === named).customSportName, 'Kılıç Kalkan');
  assert.equal(tournaments.find(item => item.id === unnamed).customSportName, null);
});

test('a community stores manual names for its main branch and for its branch list', async t => {
  const f = await fixture(t);
  const base = { area: 'Kadıköy', city: 'İstanbul' };
  const id = (await f.cmd(f.host, 'community.create', { ...base, name: 'Geleneksel Sporlar', sport: 'CUSTOM', sports: ['CUSTOM', 'FOOTBALL'],
    customSportName: ' Kılıç Kalkan ', customSportNames: ['Kılıç Kalkan', ' Matrak ', 'Matrak'] })).result.id;
  let data = await stored(f, 'communities', id);
  assert.deepEqual([data.sport, data.customSportName, data.sports, data.customSportNames], ['CUSTOM', 'Kılıç Kalkan', ['CUSTOM', 'FOOTBALL'], ['Kılıç Kalkan', 'Matrak']]);
  for (const item of [(await f.service.bootstrap(f.guest)).communities.find(c => c.id === id), (await f.service.catalogItem(null, 'communities', id)).item,
    (await f.service.catalog(f.guest, 'communities', { sport: 'CUSTOM' })).items.find(c => c.id === id)])
    assert.deepEqual([item.customSportName, item.customSportNames], ['Kılıç Kalkan', ['Kılıç Kalkan', 'Matrak']]);

  // Either field alone names both the main branch and the list.
  const listOnly = await stored(f, 'communities', (await f.cmd(f.guest, 'community.create', { ...base, name: 'Yalnız Liste', sports: ['CUSTOM', 'TENNIS'], customSportNames: ['Cirit Atma', 'Matrak'] })).result.id);
  assert.deepEqual([listOnly.sport, listOnly.customSportName, listOnly.customSportNames], ['CUSTOM', 'Cirit Atma', ['Cirit Atma', 'Matrak']]);
  const singleOnly = await stored(f, 'communities', (await f.cmd(f.other, 'community.create', { ...base, name: 'Yalnız Tek Ad', sport: 'CUSTOM', customSportName: 'Matrak' })).result.id);
  assert.deepEqual([singleOnly.customSportName, singleOnly.customSportNames], ['Matrak', ['Matrak']]);
  // CUSTOM in the list but not as the main branch: only the list is named.
  const secondary = await stored(f, 'communities', (await f.cmd(f.admin, 'community.create', { ...base, name: 'İkincil Özel', sport: 'FOOTBALL', sports: ['FOOTBALL', 'CUSTOM'], customSportName: 'Yok sayılır', customSportNames: ['Matrak'] })).result.id);
  assert.deepEqual(['customSportName' in secondary, secondary.customSportNames], [false, ['Matrak']]);

  // Released apps: create and edit without the fields.
  const oldId = (await f.cmd(f.host, 'community.create', { ...base, name: 'Eski Uygulama', sport: 'CUSTOM', sports: ['CUSTOM'] })).result.id;
  data = await stored(f, 'communities', oldId);
  assert.deepEqual(['customSportName' in data, 'customSportNames' in data], [false, false]);
  const edit = { communityId: id, name: 'Geleneksel Sporlar', description: 'Düzenlendi', access: 'OPEN' };
  await f.cmd(f.host, 'community.update', { ...edit, expectedVersion: 1, sport: 'CUSTOM', sports: ['CUSTOM', 'FOOTBALL'] });
  data = await stored(f, 'communities', id);
  assert.deepEqual([data.description, data.customSportName, data.customSportNames], ['Düzenlendi', 'Kılıç Kalkan', ['Kılıç Kalkan', 'Matrak']]);
  await f.cmd(f.host, 'community.update', { ...edit, expectedVersion: 2 });
  assert.deepEqual((await stored(f, 'communities', id)).customSportNames, ['Kılıç Kalkan', 'Matrak']);
  // New names replace the stored ones; leaving CUSTOM drops them.
  await f.cmd(f.host, 'community.update', { ...edit, expectedVersion: 3, sport: 'CUSTOM', sports: ['CUSTOM'], customSportName: 'Cirit Atma', customSportNames: ['Cirit Atma'] });
  data = await stored(f, 'communities', id);
  assert.deepEqual([data.customSportName, data.customSportNames], ['Cirit Atma', ['Cirit Atma']]);
  await f.cmd(f.host, 'community.update', { ...edit, expectedVersion: 4, sport: 'FOOTBALL', sports: ['FOOTBALL'], customSportName: 'Cirit Atma', customSportNames: ['Cirit Atma'] });
  data = await stored(f, 'communities', id);
  assert.deepEqual([data.sport, 'customSportName' in data, 'customSportNames' in data], ['FOOTBALL', false, false]);

  for (const customSportName of BAD_NAMES)
    await assert.rejects(f.cmd(f.host, 'community.create', { ...base, name: 'Geçersiz Topluluk', sport: 'CUSTOM', customSportName }), invalid, JSON.stringify(customSportName));
  for (const customSportNames of ['Matrak', ['a'], ['x'.repeat(61)], [5], ['Bir', 'İki', 'Üç', 'Dört', 'Beş', 'Altı']])
    await assert.rejects(f.cmd(f.host, 'community.create', { ...base, name: 'Geçersiz Topluluk', sport: 'CUSTOM', customSportNames }), invalid, JSON.stringify(customSportNames));
});

test('a venue and a venue application store manual names for CUSTOM in their branch list', async t => {
  const f = await fixture(t);
  const venue = { name: 'Geleneksel Spor Salonu', city: 'İstanbul', area: 'Kadıköy', courts: 2, cancellationHours: 24 };
  const venueId = (await f.cmd(f.admin, 'venue.create', { ...venue, sports: ['FOOTBALL', 'CUSTOM'], customSportNames: [' Kılıç Kalkan ', 'Matrak'] })).result.id;
  assert.deepEqual((await stored(f, 'venues', venueId)).customSportNames, ['Kılıç Kalkan', 'Matrak']);
  assert.deepEqual((await f.service.bootstrap(f.guest)).venues.find(v => v.id === venueId).customSportNames, ['Kılıç Kalkan', 'Matrak']);
  assert.deepEqual((await f.service.catalogItem(null, 'venues', venueId)).item.customSportNames, ['Kılıç Kalkan', 'Matrak']);
  assert.deepEqual((await f.service.operatorVenues(f.admin)).items.find(v => v.id === venueId).customSportNames, ['Kılıç Kalkan', 'Matrak']);

  // Released apps edit without the field: the names stay. New names replace them; without CUSTOM they go.
  await f.cmd(f.admin, 'venue.update', { ...venue, venueId, expectedVersion: 1, name: 'Geleneksel Spor Merkezi', sports: ['FOOTBALL', 'CUSTOM'] });
  let data = await stored(f, 'venues', venueId);
  assert.deepEqual([data.name, data.customSportNames], ['Geleneksel Spor Merkezi', ['Kılıç Kalkan', 'Matrak']]);
  await f.cmd(f.admin, 'venue.update', { ...venue, venueId, expectedVersion: 2, sports: ['FOOTBALL', 'CUSTOM'], customSportNames: ['Cirit Atma'] });
  assert.deepEqual((await stored(f, 'venues', venueId)).customSportNames, ['Cirit Atma']);
  await f.cmd(f.admin, 'venue.update', { ...venue, venueId, expectedVersion: 3, sports: ['FOOTBALL'], customSportNames: ['Cirit Atma'] });
  assert.equal('customSportNames' in await stored(f, 'venues', venueId), false);
  const plainId = (await f.cmd(f.admin, 'venue.create', { ...venue, name: 'Eski Uygulama Tesisi', sports: ['CUSTOM'] })).result.id;
  assert.equal('customSportNames' in await stored(f, 'venues', plainId), false);
  for (const customSportNames of ['Matrak', ['a'], ['x'.repeat(61)], [null], ['Bir', 'İki', 'Üç', 'Dört', 'Beş', 'Altı']]) {
    await assert.rejects(f.cmd(f.admin, 'venue.create', { ...venue, sports: ['CUSTOM'], customSportNames }), invalid, JSON.stringify(customSportNames));
    await assert.rejects(f.cmd(f.admin, 'venue.update', { ...venue, venueId: plainId, expectedVersion: 1, sports: ['CUSTOM'], customSportNames }), invalid, JSON.stringify(customSportNames));
  }

  // Application: the applicant, the moderation inbox and the venue it becomes all carry the names.
  const application = { name: 'Matrak Salonu', city: 'İstanbul', area: 'Kadıköy', address: 'Örnek Sokak No: 2, Kadıköy', courts: 1 };
  const applicationId = (await f.cmd(f.guest, 'venue.application.create', { ...application, sports: ['CUSTOM', 'TENNIS'], customSportNames: ['Matrak'] })).result.id;
  assert.deepEqual((await f.service.bootstrap(f.guest)).venueApplications.find(a => a.id === applicationId).customSportNames, ['Matrak']);
  assert.deepEqual((await f.service.adminInbox(f.admin, {})).venueApplications.find(a => a.id === applicationId).customSportNames, ['Matrak']);
  const approved = (await f.cmd(f.admin, 'admin.venue.application.review', { applicationId, expectedVersion: 1, approve: true, response: 'Onaylandı, hoş geldin.' })).result.venueId;
  assert.deepEqual((await f.service.catalogItem(null, 'venues', approved)).item.customSportNames, ['Matrak']);
  const plainApplication = (await f.cmd(f.other, 'venue.application.create', { ...application, name: 'Eski Başvuru', sports: ['CUSTOM'] })).result.id;
  assert.equal('customSportNames' in await stored(f, 'venue_applications', plainApplication), false);
  const dropped = (await f.cmd(f.other, 'venue.application.create', { ...application, name: 'Tenis Kortu', sports: ['TENNIS'], customSportNames: ['Yok sayılır'] })).result.id;
  assert.equal('customSportNames' in await stored(f, 'venue_applications', dropped), false);
  await assert.rejects(f.cmd(f.other, 'venue.application.create', { ...application, name: 'Geçersiz Başvuru', sports: ['CUSTOM'], customSportNames: ['a'] }), invalid);
});

test('a shared memory stores a manual branch name with CUSTOM', async t => {
  const f = await fixture(t);
  const post = { area: 'Kadıköy', city: 'İstanbul' };
  const upload = async actor => (await f.service.upload(actor, await jpeg(), 'image/jpeg')).id;
  await f.cmd(f.guest, 'preferences.save', { privacy: { dmPolicy: 'Herkes' } });
  const threadId = (await f.cmd(f.host, 'chat.direct', { userId: f.guest.id })).result.id;
  const memoryId = (await f.cmd(f.host, 'memory.create', { ...post, caption: 'Gösteri günü', sport: 'CUSTOM', customSportName: ' Kılıç Kalkan ', uploadId: await upload(f.host), shareThreadId: threadId })).result.id;
  assert.equal((await stored(f, 'memories', memoryId)).customSportName, 'Kılıç Kalkan');
  assert.equal((await f.service.bootstrap(f.guest)).memories.find(m => m.id === memoryId).customSportName, 'Kılıç Kalkan');
  assert.equal((await f.service.memories(f.guest, { mode: 'newest' })).items.find(m => m.id === memoryId).customSportName, 'Kılıç Kalkan');
  const shared = (await f.service.thread(f.guest, threadId)).item.messages.find(m => m.memoryMeta);
  assert.deepEqual([shared.memoryMeta.sport, shared.memoryMeta.customSportName], ['CUSTOM', 'Kılıç Kalkan']);

  // Released apps edit without the field: the name stays. A new name replaces it; another branch drops it.
  await f.cmd(f.host, 'memory.update', { memoryId, expectedVersion: 1, caption: 'Gösteri günü, düzeltildi' });
  assert.equal((await stored(f, 'memories', memoryId)).customSportName, 'Kılıç Kalkan');
  await f.cmd(f.host, 'memory.update', { memoryId, expectedVersion: 2, sport: 'CUSTOM', customSportName: 'Matrak' });
  assert.equal((await stored(f, 'memories', memoryId)).customSportName, 'Matrak');
  await f.cmd(f.host, 'memory.update', { memoryId, expectedVersion: 3, sport: 'FOOTBALL', customSportName: 'Matrak' });
  assert.equal('customSportName' in await stored(f, 'memories', memoryId), false);

  const plainId = (await f.cmd(f.guest, 'memory.create', { ...post, sport: 'CUSTOM', uploadId: await upload(f.guest) })).result.id;
  assert.equal('customSportName' in await stored(f, 'memories', plainId), false);
  const footballId = (await f.cmd(f.guest, 'memory.create', { ...post, sport: 'FOOTBALL', customSportName: 'Yok sayılır', uploadId: await upload(f.guest) })).result.id;
  assert.equal('customSportName' in await stored(f, 'memories', footballId), false);
  const plainMeta = (await f.service.bootstrap(f.guest)).memories.find(m => m.id === plainId);
  assert.equal(plainMeta.sport, 'CUSTOM');
  for (const customSportName of BAD_NAMES)
    await assert.rejects(f.cmd(f.guest, 'memory.create', { ...post, sport: 'CUSTOM', customSportName, uploadId: await upload(f.guest) }), invalid, JSON.stringify(customSportName));
});

test('a passport stores manual names for its CUSTOM branch', async t => {
  const f = await fixture(t);
  const save = async (actor, name, skills, extra = {}) => f.cmd(actor, 'profile.save', { ...f.passport(name), skills, expectedVersion: await profileVersion(f, actor), ...extra });

  // The name sent with the skill itself.
  let saved = (await save(f.host, 'Ev sahibi', [skill('FOOTBALL'), skill('CUSTOM', { customSportName: ' Kılıç Kalkan ' })])).result.profile;
  assert.deepEqual(saved.customSportNames, ['Kılıç Kalkan']);
  assert.deepEqual(saved.skills.map(s => [s.sport, s.customSportName ?? null]), [['FOOTBALL', null], ['CUSTOM', 'Kılıç Kalkan']]);
  let snapshot = await f.service.bootstrap(f.host);
  assert.deepEqual(snapshot.profile.customSportNames, ['Kılıç Kalkan']);
  assert.equal(snapshot.profile.skills[1].customSportName, 'Kılıç Kalkan');
  for (const player of [(await f.service.bootstrap(f.guest)).players.find(p => p.id === f.host.id), (await f.service.player(f.guest, f.host.id, 'CUSTOM')).player,
    (await f.service.searchPlayers(f.guest, { sport: 'CUSTOM' })).items.find(p => p.id === f.host.id)]) {
    assert.deepEqual(player.customSportNames, ['Kılıç Kalkan']);
    assert.equal(player.skills.find(s => s.sport === 'CUSTOM').customSportName, 'Kılıç Kalkan');
  }
  assert.equal((await f.service.rankings(f.guest, { sport: 'CUSTOM', scope: 'national' })).items.find(r => r.userId === f.host.id).customSportName, 'Kılıç Kalkan');
  assert.equal(snapshot.rankings.find(r => r.userId === f.host.id && r.sport === 'CUSTOM').customSportName, 'Kılıç Kalkan');
  assert.equal('customSportName' in snapshot.rankings.find(r => r.userId === f.host.id && r.sport === 'FOOTBALL'), false);

  // The list form: up to five names, the first one is shown on the skill.
  saved = (await save(f.host, 'Ev sahibi', [skill('FOOTBALL'), skill('CUSTOM')], { customSportNames: ['Matrak', ' Cirit Atma ', 'Matrak'] })).result.profile;
  assert.deepEqual([saved.customSportNames, saved.skills[1].customSportName], [['Matrak', 'Cirit Atma'], 'Matrak']);
  // Released apps save without the fields: the names stay.
  saved = (await save(f.host, 'Ev sahibi', [skill('FOOTBALL'), skill('CUSTOM')], { bio: 'Yeni biyografi' })).result.profile;
  assert.deepEqual([saved.bio, saved.customSportNames, saved.skills[1].customSportName], ['Yeni biyografi', ['Matrak', 'Cirit Atma'], 'Matrak']);
  // Without a CUSTOM skill there is nothing to name.
  saved = (await save(f.host, 'Ev sahibi', [skill('FOOTBALL', { customSportName: 'Yok sayılır' })], { customSportNames: ['Yok sayılır'] })).result.profile;
  assert.deepEqual(['customSportNames' in saved, 'customSportName' in saved.skills[0]], [false, false]);
  assert.equal('customSportNames' in (await f.service.bootstrap(f.guest)).players.find(p => p.id === f.host.id), false);
  // A CUSTOM skill without a name stays valid, as it is today.
  saved = (await save(f.guest, 'Konuk sporcu', [skill('CUSTOM')])).result.profile;
  assert.deepEqual(['customSportNames' in saved, 'customSportName' in saved.skills[0]], [false, false]);

  for (const customSportNames of ['Matrak', ['a'], ['x'.repeat(61)], [7], ['Bir', 'İki', 'Üç', 'Dört', 'Beş', 'Altı']])
    await assert.rejects(save(f.other, 'Diğer sporcu', [skill('CUSTOM')], { customSportNames }), invalid, JSON.stringify(customSportNames));
  for (const customSportName of BAD_NAMES)
    await assert.rejects(save(f.other, 'Diğer sporcu', [skill('CUSTOM', { customSportName })]), invalid, JSON.stringify(customSportName));
});
