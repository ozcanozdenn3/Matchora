import { json } from './errors.mjs';
import { canonicalTurkish, sameTurkishPlace } from './turkish-locale.mjs';

/**
 * The registered facility a venue text means. The app's venue picker writes "Name, address · Area", so the name may be
 * followed by more. A facility in the given city wins; otherwise one that has a map pin.
 */
export async function registeredVenue(ctx, venue, city) {
  const wanted = canonicalTurkish(venue ?? '');
  if (!wanted) return null;
  const named = (await ctx.db.all('SELECT id,payload FROM venues')).map(v => ({ id: v.id, data: json(v.payload) })).filter(v => {
    if (v.data.archived) return false;
    const name = canonicalTurkish(v.data.name ?? '');
    return name && (wanted === name || wanted.startsWith(`${name},`) || wanted.startsWith(`${name} ·`));
  });
  return named.find(v => sameTurkishPlace(v.data.city, city)) ?? named.find(v => v.data.approximateLocation) ?? null;
}
