#!/usr/bin/env python3
"""Builds composeApp/.../state/WorldProvinces.kt from Natural Earth (public domain).

Inputs are the attribute tables of two Natural Earth 1:10m layers:
  ne_10m_admin_1_states_provinces.dbf   first-level divisions of every country
  ne_10m_populated_places_simple.dbf    used only to find each country's capital

Usage: gen_world_provinces.py <admin1.dbf> <populated_places.dbf> <output.kt>

Türkiye is left out on purpose: the app keeps its own list in TurkeyCities.kt.
"""
import struct
import sys
import unicodedata

# Names in these languages are kept as aliases, so a place found by the device
# geocoder or typed by the user in another language still resolves to one name.
LATIN_LANGS = ['en', 'tr', 'es', 'nl', 'de', 'it', 'id', 'pt', 'fr']
LOCAL_SCRIPT_LANGS = {
    'ja': 'JP', 'ko': 'KR KP', 'zh': 'CN TW HK MO SG', 'ru': 'RU BY KZ KG', 'hi': 'IN',
    'ar': 'SA AE EG IQ JO KW LB LY MA OM QA SY TN YE BH DZ SD PS MR',
}
# Where Natural Earth's own spelling has a typo or lost its accents, the name in
# the country's language is used instead, when it is clearly the same word.
SPELLING_LANG = {
    'de': 'DE AT LI', 'fr': 'FR MC', 'it': 'IT SM', 'nl': 'NL', 'pt': 'BR PT', 'hu': 'HU', 'vi': 'VN',
    'es': 'ES MX AR CO CL PE VE EC BO PY UY CR PA DO GT HN SV NI CU',
    'en': 'US GB AU CA IE NZ IN ZA NG PH KE GH SG MY PK',
}
POSTAL_ALIAS = {'US', 'CA', 'AU'}
SKIPPED = {'Neutral Zone'}
CHUNK = 6000


def read_dbf(path):
    with open(path, 'rb') as f:
        count, header_len, record_len = struct.unpack('<xxxxIHH', f.read(32)[:12])
        fields = []
        while True:
            d = f.read(32)
            if d[0] == 0x0D:
                break
            fields.append((d[:11].split(b'\x00')[0].decode('ascii'), d[16]))
        f.seek(header_len)
        for _ in range(count):
            rec = f.read(record_len)
            if not rec or rec[:1] == b'\x1a':
                break
            pos, row = 1, {}
            for name, length in fields:
                row[name] = rec[pos:pos + length].decode('utf-8', 'replace').strip(' \x00')
                pos += length
            if rec[:1] != b'*':
                yield row


EXTRA_FOLD = {'ı': 'i', 'ß': 's', 'ø': 'o', 'đ': 'd', 'ł': 'l', 'ə': 'e', 'æ': 'a', 'œ': 'o', 'ð': 'd', 'þ': 't', 'ħ': 'h'}


def fold_char(ch):
    low = ch.lower()
    if low in EXTRA_FOLD:
        return EXTRA_FOLD[low]
    # Only Latin letters lose their accents; other scripts are compared as written.
    if len(low) != 1 or not unicodedata.name(low, '').startswith('LATIN'):
        return low
    base = ''.join(c for c in unicodedata.normalize('NFKD', low) if not unicodedata.combining(c))
    return base[:1] if base else low


def fold(text):
    return ''.join(fold_char(c) for c in text if not unicodedata.combining(c)).strip()


def distance(a, b):
    prev = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        cur = [i]
        for j, cb in enumerate(b, 1):
            cur.append(min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (ca != cb)))
        prev = cur
    return prev[-1]


def clean(text):
    return ' '.join(text.replace('‏', '').replace('‎', '').split())


def expand(table):
    return {cc: lang for lang, codes in table.items() for cc in codes.split()}


def main(admin_path, places_path, out_path):
    spelling = expand(SPELLING_LANG)
    local_script = {}
    for lang, codes in LOCAL_SCRIPT_LANGS.items():
        for cc in codes.split():
            local_script.setdefault(cc, []).append(lang)

    countries, centers = {}, {}
    for r in read_dbf(admin_path):
        cc = r['iso_a2']
        if len(cc) != 2 or not cc.isalpha() or cc == 'TR':
            continue
        name = clean(r['name'])
        lang = spelling.get(cc)
        better = clean(r.get('name_' + lang, '')) if lang else ''
        if better and better != name and better[:1].isupper() and len(better.split()) == len(name.split()):
            a, b = fold(name), fold(better)
            if a == b or (len(a) >= 4 and abs(len(a) - len(b)) <= 1 and distance(a, b) <= 2):
                name = better
        if not name or name in SKIPPED or '|' in name or '~' in name:
            continue
        aliases = []
        keys = ['name', 'name_alt', 'name_local', 'gn_name', 'woe_name']
        keys += ['name_' + l for l in LATIN_LANGS + local_script.get(cc, [])]
        for key in keys:
            for part in r.get(key, '').split('|'):
                part = clean(part)
                if part and len(part) <= 48 and '~' not in part:
                    aliases.append(part)
        if cc in POSTAL_ALIAS and r.get('postal'):
            aliases.append(r['postal'])
        countries.setdefault(cc, {}).setdefault(name, []).extend(aliases)
        try:
            centers.setdefault(cc, {}).setdefault(name, (float(r['latitude']), float(r['longitude'])))
        except ValueError:
            pass

    rows = {}
    for cc, provinces in countries.items():
        own = {fold(n) for n in provinces}
        owners = {}
        for n, aliases in provinces.items():
            for alias in aliases:
                owners.setdefault(fold(alias), set()).add(n)
        rows[cc] = []
        for n in sorted(provinces, key=fold):
            seen, kept = {fold(n)}, []
            for alias in provinces[n]:
                k = fold(alias)
                # An alias shared by two provinces of one country cannot identify either.
                if not k or k in seen or k in own or len(owners[k]) != 1:
                    continue
                seen.add(k)
                kept.append(alias)
            rows[cc].append([n] + kept)

    defaults = {}
    for p in read_dbf(places_path):
        cc = p.get('iso_a2', '')
        if p.get('featurecla') != 'Admin-0 capital' or cc not in rows or cc in defaults:
            continue
        wanted = {fold(p.get('adm1name', '')), fold(p.get('name', ''))} - {''}
        hit = next((row[0] for row in rows[cc] if fold(row[0]) in wanted), None)
        hit = hit or next((row[0] for row in rows[cc] if any(fold(x) in wanted for x in row)), None)
        if not hit:
            try:
                lat, lon = float(p['latitude']), float(p['longitude'])
                hit = min(centers[cc], key=lambda n: (centers[cc][n][0] - lat) ** 2 + (centers[cc][n][1] - lon) ** 2)
            except (KeyError, ValueError):
                hit = None
        if hit:
            defaults[cc] = hit

    letters = sorted({c.lower() for cc in rows for row in rows[cc] for text in row for c in text})
    pairs = ''.join(c + fold_char(c) for c in letters if len(c) == 1 and fold_char(c) != c and len(fold_char(c)) == 1 and ord(c) > 127)

    def lit(text):
        return '"' + text.replace('\\', '\\\\').replace('"', '\\"').replace('$', '\\$') + '"'

    out = [
        '// Generated by scripts/gen_world_provinces.py from Natural Earth (public domain). Do not edit by hand.',
        'package com.matchora.app.state',
        '',
        '/** Letter pairs: an accented letter followed by the plain letter it is searched as. */',
        'internal const val worldLetterFoldPairs = ' + lit(pairs),
        '',
        '/** Country code to the province its capital is in. */',
        'internal val worldDefaultProvince: Map<String, String> = mapOf(',
    ]
    out += ['    ' + lit(cc) + ' to ' + lit(defaults[cc]) + ',' for cc in sorted(defaults)]
    out += [
        ')',
        '',
        '/**',
        ' * Country code to its provinces. Provinces are separated by "|"; each one is its name',
        ' * followed by "~" and the other spellings it is also known by.',
        ' */',
        'internal val worldProvinceRows: Map<String, List<String>> = mapOf(',
    ]
    for cc in sorted(rows):
        chunks, cur = [], ''
        for row in rows[cc]:
            item = '~'.join(row)
            if cur and len(cur) + len(item) + 1 > CHUNK:
                chunks.append(cur)
                cur = ''
            cur = item if not cur else cur + '|' + item
        if cur:
            chunks.append(cur)
        out.append('    ' + lit(cc) + ' to listOf(' + ', '.join(lit(c) for c in chunks) + '),')
    out.append(')')
    with open(out_path, 'w', encoding='utf-8') as f:
        f.write('\n'.join(out) + '\n')
    total = sum(len(v) for v in rows.values())
    print(f'{len(rows)} countries, {total} provinces, {sum(len(r) - 1 for v in rows.values() for r in v)} aliases, '
          f'{len(defaults)} capitals, {len(pairs) // 2} folded letters')


if __name__ == '__main__':
    main(*sys.argv[1:4])
