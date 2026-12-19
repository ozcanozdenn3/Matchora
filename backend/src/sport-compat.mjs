// Branch catalog compatibility, in one place.
// Released apps (iOS 1.1–1.5, Android 1.2) know only LEGACY_SPORTS and show any other code as "Futbol".
// The 1.6 app announces the 186-code catalog with `X-Matchora-Catalog: 2`; everyone else is answered in legacy mode.
import { ensure, text } from './errors.mjs';
import { NEW_SPORTS, sportLabel } from './sports.mjs';

export const CATALOG_HEADER = 'x-matchora-catalog';
const CATALOG_VERSION = 2;
const added = new Set(NEW_SPORTS);
const blank = value => value == null || (typeof value === 'string' && !value.trim());
const plain = value => { const proto = Object.getPrototypeOf(value); return proto === Object.prototype || proto === null; };

/** True unless the request announces catalog 2 or later. Takes lower-cased request headers. */
export function legacyCatalog(headers) {
  return !(Number.parseInt(String(headers?.[CATALOG_HEADER] ?? ''), 10) >= CATALOG_VERSION);
}

function legacySports(list) {
  if (!list.some(code => added.has(code))) return list;
  const out = [];
  for (const code of list) {
    const known = added.has(code) ? 'CUSTOM' : code;
    if (known !== 'CUSTOM' || !out.includes('CUSTOM')) out.push(known);
  }
  return out;
}

/**
 * The answer an app without the new catalog can read: an object whose `sport` is a new code becomes CUSTOM with the
 * branch label as `customSportName` (unless it already has a name), and a `sports` list holds CUSTOM once instead of
 * its new codes. Copy-on-write: the input is never changed and untouched parts are returned as they are, so shared
 * objects stay safe and an answer without new codes costs one walk and no allocation.
 */
export function legacyCatalogView(value, language = 'tr') {
  if (Array.isArray(value)) {
    let out = null;
    for (let i = 0; i < value.length; i++) {
      const item = value[i], next = item !== null && typeof item === 'object' ? legacyCatalogView(item, language) : item;
      if (next !== item && !out) out = value.slice(0, i);
      if (out) out.push(next);
    }
    return out ?? value;
  }
  if (value === null || typeof value !== 'object' || !plain(value)) return value;
  let out = null, renamed = null;
  for (const key of Object.keys(value)) {
    const item = value[key];
    let next = item;
    if (key === 'sport') { if (added.has(item)) { next = 'CUSTOM'; renamed = item; } }
    else if (key === 'sports' && Array.isArray(item) && item.every(code => typeof code === 'string')) next = legacySports(item);
    else if (key === 'skillArchive' && item !== null && typeof item === 'object' && !Array.isArray(item)) {
      // Server bookkeeping keyed by branch code; no app reads it, so the new keys are simply left out.
      const kept = Object.keys(item).filter(code => !added.has(code));
      if (kept.length !== Object.keys(item).length) next = Object.fromEntries(kept.map(code => [code, item[code]]));
    }
    else if (item !== null && typeof item === 'object') next = legacyCatalogView(item, language);
    if (next !== item) (out ??= { ...value })[key] = next;
  }
  if (renamed && blank(out.customSportName)) out.customSportName = sportLabel(renamed, language);
  return out ?? value;
}

/** English labels for a device whose registered language is not Turkish, Turkish otherwise. Cached per session family. */
export function legacyLabelLanguages(service, ttlMs = 10 * 60000) {
  const cache = new Map();
  return async actor => {
    if (!actor?.id) return 'tr';
    const key = `${actor.id}:${actor.sessionFamily ?? ''}`, now = service.clock(), hit = cache.get(key);
    if (hit && now - hit.at < ttlMs) return hit.language;
    let language = 'tr';
    try {
      const device = await service.store.get('SELECT language_tag FROM push_devices WHERE user_id=? ORDER BY CASE WHEN session_family=? THEN 0 ELSE 1 END,updated_at DESC LIMIT 1', [actor.id, actor.sessionFamily ?? '']);
      if (device?.language_tag && !/^tr\b/i.test(device.language_tag)) language = 'en';
    } catch { /* A label language is never worth a failed request. */ }
    if (cache.size >= 5000) cache.clear();
    cache.set(key, { language, at: now });
    return language;
  };
}

/** A manual name needs at least two visible characters: zero-width and control characters do not count. */
function manualName(value) {
  const name = text(value, 'Branş adı', 2, 60);
  ensure(name.replace(/[\p{Cf}\p{Cc}\s]/gu, '').length >= 2, 400, 'INVALID_INPUT', 'Branş adı alanını kontrol et.');
  return name.replace(/\s*[\r\n]+\s*/g, ' ');
}

/** Manual name of a single-branch record: optional, 2–60 characters, kept only with CUSTOM. `stored` survives an edit that does not send it. */
export function applyCustomSportName(payload, sport, input, stored = null) {
  const name = sport !== 'CUSTOM' ? null : input == null ? stored : manualName(input);
  if (name) payload.customSportName = name; else delete payload.customSportName;
  return payload;
}

/** Manual names of a multi-branch record: optional, at most five, kept only while CUSTOM is in the list. */
export function applyCustomSportNames(payload, sports, input, stored = null) {
  let names = null;
  if (sports.includes('CUSTOM')) {
    if (input == null) names = stored;
    else { ensure(Array.isArray(input) && input.length <= 5); names = [...new Set(input.map(name => manualName(name)))]; }
  }
  if (Array.isArray(names) && names.length) payload.customSportNames = names; else delete payload.customSportNames;
  return payload;
}

/** A community has a main branch and a branch list; either name field alone names both. `stored` is the record being edited. */
export function applyCommunitySportNames(payload, input, stored = {}) {
  applyCustomSportName(payload, payload.sport, input.customSportName ?? (Array.isArray(input.customSportNames) ? input.customSportNames[0] : null), stored.customSportName);
  return applyCustomSportNames(payload, payload.sports, input.customSportNames ?? (input.customSportName == null ? null : [input.customSportName]), stored.customSportNames);
}

// An old app edits what it was shown: a CUSTOM it sends back may stand for stored codes it could not display.
// These keep the stored codes instead of overwriting them with CUSTOM. A 1.6 app is always taken at its word.

/** Single branch: CUSTOM echoed for a stored new code keeps that code. */
export function legacySportInput(ctx, incoming, stored) {
  return ctx.legacyCatalog && incoming === 'CUSTOM' && added.has(stored) ? stored : incoming;
}

/** Branch list: one echoed CUSTOM stands for every stored code the old app saw as CUSTOM. */
export function legacySportsInput(ctx, incoming, stored) {
  if (!ctx.legacyCatalog || !Array.isArray(incoming) || !Array.isArray(stored) || !stored.some(code => added.has(code))) return incoming;
  const shown = stored.filter(code => code === 'CUSTOM' || added.has(code));
  return [...new Set(incoming.flatMap(code => code === 'CUSTOM' ? shown : [code]))];
}

/** Passport skills: the echoed CUSTOM entries stand for the stored new-code skills, which keep their level and position. */
export function legacySkillsInput(ctx, incoming, stored) {
  if (!ctx.legacyCatalog || !Array.isArray(incoming) || !Array.isArray(stored)) return incoming;
  const hidden = stored.filter(skill => added.has(skill?.sport));
  if (!hidden.length) return incoming;
  const ownCustom = stored.some(skill => skill?.sport === 'CUSTOM'), out = [];
  let placed = false;
  for (const skill of incoming) {
    if (skill?.sport !== 'CUSTOM') { out.push(skill); continue; }
    if (placed) continue;
    placed = true;
    if (ownCustom) out.push(skill);
    out.push(...hidden.map(({ sport, level, position }) => ({ sport, level, position })));
  }
  return out;
}
