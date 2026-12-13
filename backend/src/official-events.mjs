// Real public sports events (city runs, trail races, orienteering meets) shown as information listings.
// They are hosted by one system account that nobody can sign in to, cost nothing, and take no roster: people register
// with the real organiser, whose address is in the description. The list itself lives in official-events-data.mjs;
// a job keeps the database in step with it, so a correction or a withdrawal there reaches the live app on the next run.
import { createHash } from 'node:crypto';
import { json } from './errors.mjs';
import { encode } from './model.mjs';
import { canonicalTurkishCity } from './turkish-locale.mjs';
import { OFFICIAL_EVENTS } from './official-events-data.mjs';

export const OFFICIAL_HOST_SUBJECT = 'system:matchora-events';
const HOST_NAME = 'Matchora Etkinlik Rehberi';
const HOST_BIO = 'Türkiye\'deki halka açık spor etkinliklerini kaynağıyla duyurur. Etkinlikleri Matchora düzenlemez; kayıt her zaman düzenleyicinin resmi sayfasından yapılır.';
const SYNC_INTERVAL = 10 * 60000;
// Turkey keeps UTC+3 all year.
const TURKEY_OFFSET = 3 * 3600000;

/** A stable id per listing, so every run finds the row it created before. */
function listingId(key) {
  const h = createHash('sha256').update(`official-event:${key}`).digest('hex');
  return `${h.slice(0, 8)}-${h.slice(8, 12)}-5${h.slice(13, 16)}-${(8 + parseInt(h[16], 16) % 4).toString(16)}${h.slice(17, 20)}-${h.slice(20, 32)}`;
}
function startsAt(listing) {
  const [y, m, d] = listing.date.split('-').map(Number), [hh, mm] = listing.time.split(':').map(Number);
  return Date.UTC(y, m - 1, d, hh, mm) - TURKEY_OFFSET;
}
const shortDate = iso => { const [y, m, d] = iso.split('-'); return `${d}.${m}.${y}`; };
function description(listing) {
  return [
    `Resmi etkinlik bilgisi. Düzenleyen: ${listing.organiser}.`,
    'Matchora bu etkinliğin düzenleyicisi değil; burada kadroya katılım yok. Katılmak için düzenleyicinin kayıt sayfasını kullan.',
    `Kayıt: ${listing.registrationUrl}`,
    '',
    listing.details,
    '',
    `Kaynak: ${listing.sourceUrl}`,
    `Bilgiler ${shortDate(listing.checkedOn)} tarihinde kaynağından alındı. Tarih, saat veya yer değişebilir; gitmeden önce resmi sayfadan kontrol et.`,
  ].join('\n');
}
function payloadOf(listing) {
  return {
    official: true, officialKey: listing.key, approvalRequired: false, emergency: false,
    title: listing.title, sport: listing.sport, venue: listing.venue, venueId: null,
    city: canonicalTurkishCity(listing.city), area: listing.area, durationMin: listing.durationMin,
    mode: 'SOCIAL', levelRange: 'Her seviye', minReliability: 0, verifiedOnly: false,
    description: description(listing), neededRoles: [], customSportName: listing.customSportName ?? null,
    networkScope: 'CITY', networkName: null, communityId: null, listingType: 'OPEN_MATCH', format: 'Resmi etkinlik',
    gamePlatform: '', gameServer: '', voiceChannel: '', hostGameTag: '', pricePerPersonTry: listing.pricePerPersonTry,
  };
}
const point = value => value == null ? null : Math.round(value * 100) / 100;

const HOST_PRIVACY = { dmPolicy: 'Kapalı', showInRankings: false, showReliability: false, approximateAreaOnly: true };
async function hostId(ctx) {
  await ctx.db.run("INSERT INTO users(id,subject,role,status,created_at) VALUES(?,?,'user','active',?) ON CONFLICT(subject) DO NOTHING", [listingId('host'), OFFICIAL_HOST_SUBJECT, ctx.now]);
  const user = await ctx.db.get('SELECT id,status FROM users WHERE subject=?', [OFFICIAL_HOST_SUBJECT]), id = user.id;
  // The listings are withdrawn through the data file, never by suspending their publisher.
  if (user.status !== 'active') await ctx.db.run("UPDATE users SET status='active' WHERE id=?", [id]);
  // Never messaged, never ranked; the profile exists only so the app can show who published the listing.
  await ctx.db.run('INSERT INTO preferences(user_id,privacy) VALUES(?,?) ON CONFLICT(user_id) DO NOTHING', [id, encode(HOST_PRIVACY)]);
  const prefs = await ctx.db.get('SELECT privacy FROM preferences WHERE user_id=?', [id]);
  if (prefs.privacy !== encode(HOST_PRIVACY)) await ctx.db.run('UPDATE preferences SET privacy=? WHERE user_id=?', [encode(HOST_PRIVACY), id]);
  const profile = {
    name: HOST_NAME, city: 'İstanbul', area: 'Türkiye', bio: HOST_BIO, birthYear: 2000, phone: '', email: '',
    skills: [{ sport: 'RUNNING', level: 'INTERMEDIATE', position: '', rating: 1000, wonMatches: 0, verifiedMatches: 0, winRate: 0, localRank: null }],
    campus: null, company: null, dominantSide: '', availability: [], jerseyNumber: null, avatarUploadId: null,
    skillArchive: {}, verifications: [], reliability: 100, fairPlay: 0, verifiedMatches: 0, streakWeeks: 0,
  };
  const stored = await ctx.db.get('SELECT payload FROM profiles WHERE user_id=?', [id]);
  if (!stored) await ctx.db.run('INSERT INTO profiles(user_id,payload,version,updated_at) VALUES(?,?,1,?) ON CONFLICT(user_id) DO NOTHING', [id, encode(profile), ctx.now]);
  else if (stored.payload !== encode(profile)) await ctx.db.run('UPDATE profiles SET payload=?,version=version+1,updated_at=? WHERE user_id=?', [encode(profile), ctx.now, id]);
  return id;
}

/** Brings the official listings in the database in line with [listings]. Safe to run any number of times. */
export async function syncOfficialEvents(ctx, listings = OFFICIAL_EVENTS) {
  const host = await hostId(ctx), wanted = new Set();
  for (const listing of listings) {
    const id = listingId(listing.key), starts = startsAt(listing), ends = starts + listing.durationMin * 60000;
    wanted.add(id);
    const payload = payloadOf(listing), lat = point(listing.location?.latitude), lon = point(listing.location?.longitude);
    const existing = await ctx.db.get('SELECT * FROM events WHERE id=?', [id]);
    if (!existing) {
      if (starts <= ctx.now) continue;
      await ctx.db.run("INSERT INTO events(id,host_id,sport,status,capacity,starts_at,ends_at,commitment,city,district,latitude,longitude,payload,created_at) VALUES(?,?,?,'PUBLISHED',100,?,?,0,?,?,?,?,?,?) ON CONFLICT(id) DO NOTHING",
        [id, host, listing.sport, starts, ends, payload.city, listing.area, lat, lon, encode(payload), ctx.now]);
      continue;
    }
    if (existing.host_id !== host) continue;
    const open = ['PUBLISHED', 'FILLING', 'FULL'].includes(existing.status);
    // Rows the sync withdrew, and past ones whose event was moved to a later day, come back; a moderator's cancellation is final.
    const revivable = (existing.status === 'CANCELLED' && json(existing.payload).withdrawnBySync) || existing.status === 'COMPLETED';
    if (starts <= ctx.now || !(open || revivable)) continue;
    const same = open && Number(existing.starts_at) === starts && Number(existing.ends_at) === ends && existing.sport === listing.sport && existing.city === payload.city
      && existing.district === listing.area && point(existing.latitude) === lat && point(existing.longitude) === lon && existing.payload === encode(payload);
    if (!same) await ctx.db.run("UPDATE events SET status='PUBLISHED',sport=?,starts_at=?,ends_at=?,city=?,district=?,latitude=?,longitude=?,payload=?,version=version+1 WHERE id=?",
      [listing.sport, starts, ends, payload.city, listing.area, lat, lon, encode(payload), id]);
  }
  // A listing taken out of the file is withdrawn while it is still upcoming.
  for (const event of await ctx.db.all("SELECT id,payload FROM events WHERE host_id=? AND status IN ('PUBLISHED','FILLING','FULL') AND starts_at>?", [host, ctx.now]))
    if (!wanted.has(event.id) && json(event.payload).official)
      await ctx.db.run("UPDATE events SET status='CANCELLED',payload=?,version=version+1 WHERE id=?", [encode({ ...json(event.payload), withdrawnBySync: true }), event.id]);
}

/** The job entry: runs the sync at most every ten minutes. */
export async function scheduleOfficialEvents(ctx) {
  const last = await ctx.db.get("SELECT ran_at FROM job_checkpoints WHERE name='official-events'");
  if (last && ctx.now - Number(last.ran_at) < SYNC_INTERVAL) return;
  await syncOfficialEvents(ctx);
  await ctx.db.run('INSERT INTO job_checkpoints(name,ran_at) VALUES(?,?) ON CONFLICT(name) DO UPDATE SET ran_at=?', ['official-events', ctx.now, ctx.now]);
}
