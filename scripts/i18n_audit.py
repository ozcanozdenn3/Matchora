#!/usr/bin/env python3
"""Audit UI string coverage of the in-app translation catalog.

Extracts every string literal from the Kotlin app sources and the backend
modules (whose Turkish messages are shown by the app), keeps the ones that look
like user-facing source text, and checks that the catalog
(composeResources/files/app-translations.json) can translate each of them with
the same lookup rules the runtime uses (AppUiTranslations.kt).

Usage:
  scripts/i18n_audit.py                 # summary + exit 1 when something is missing
  scripts/i18n_audit.py -v              # list every missing string with its location
  scripts/i18n_audit.py --json out.json # also dump missing static/template keys

Strings that must stay untranslated (code tokens the heuristics cannot tell
apart from copy) go in scripts/i18n_ignore.txt, one literal per line.
"""
import json, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "composeApp", "src")
CATALOG = os.path.join(SRC, "commonMain", "composeResources", "files", "app-translations.json")
SOURCE_SETS = ("commonMain", "androidMain", "iosMain")


# ---------------------------------------------------------------- extraction
def extract_literals(code):
    """Yield (line, template) for each string literal; interpolations -> {{n}}."""
    out = []
    i, n, line = 0, len(code), 1

    def skip_expr(j):
        # j is just after '${'; return index just after matching '}'
        depth = 1
        nonlocal line
        while j < n and depth:
            c = code[j]
            if c == '"':
                j = read_string(j)
                continue
            if c == "'":
                j += 1
                while j < n and code[j] != "'":
                    j += 2 if code[j] == "\\" else 1
                j += 1
                continue
            if c == "{":
                depth += 1
            elif c == "}":
                depth -= 1
            elif c == "\n":
                line += 1
            j += 1
        return j

    def read_string(j):
        nonlocal line
        start_line = line
        raw = code.startswith('"""', j)
        j += 3 if raw else 1
        parts, idx = [], 0
        while j < n:
            c = code[j]
            if raw and code.startswith('"""', j):
                j += 3
                while j < n and code[j] == '"':
                    parts.append('"'); j += 1
                break
            if not raw and c == '"':
                j += 1
                break
            if not raw and c == "\\":
                e = code[j + 1]
                if e == "u":
                    parts.append(chr(int(code[j + 2:j + 6], 16))); j += 6
                else:
                    parts.append({"n": "\n", "t": "\t", "r": "\r", "b": "\b"}.get(e, e)); j += 2
                continue
            if c == "$":
                if code.startswith("${", j):
                    j = skip_expr(j + 2)
                    parts.append("{{%d}}" % idx); idx += 1
                    continue
                m = re.compile(r"[A-Za-z_][A-Za-z0-9_]*").match(code, j + 1)
                if m:
                    j = m.end()
                    parts.append("{{%d}}" % idx); idx += 1
                    continue
            if c == "\n":
                line += 1
            parts.append(c); j += 1
        out.append((start_line, "".join(parts)))
        return j

    while i < n:
        c = code[i]
        if code.startswith("//", i):
            i = code.find("\n", i)
            if i < 0:
                break
            continue
        if code.startswith("/*", i):
            e = code.find("*/", i)
            line += code.count("\n", i, e)
            i = e + 2
            continue
        if c == '"':
            i = read_string(i)
            continue
        if c == "'":
            m = re.compile(r"'(\\u[0-9a-fA-F]{4}|\\.|[^'\\])'").match(code, i)
            i = m.end() if m else i + 1
            continue
        if c == "\n":
            line += 1
        i += 1
    return out


PLACEHOLDER = re.compile(r"\{\{(\d+)\}\}")
TR_CHARS = set("çğıöşüÇĞİÖŞÜâîû")
WORD = re.compile(r"[^\W\d_]{2,}")
CODE_PATTERNS = [re.compile(p) for p in (
    r"^[a-z][A-Za-z0-9]*$",                 # camelCase / lowercase token (json keys, ids)
    r"^[A-Za-z0-9]*_[A-Za-z0-9_]*$",        # snake_case / CONSTANT_CASE
    r"^[a-z]{2}-[A-Z][A-Za-z]+$",           # language tags
    r"^#[0-9A-Fa-f]{6,8}$",                 # colours
    r"^[A-Z][a-z]+(-[A-Z][a-z]+)+$",        # HTTP headers
    r"^[a-z0-9_.\-/:#?=&%+@]*$",            # routes, formats, lowercase keys
    r"^[0-9X ]+$",                          # phone masks
    r"^#?[A-Z0-9\-]+$",                     # enum names, country codes, id prefixes
    r"^(SELECT|INSERT|UPDATE|DELETE|CREATE|ALTER|WITH)\b",  # SQL
)]
CODE_SUBSTRINGS = ("://", "[A-", "[a-", "(?", "\\d", "\\s", "{1,", "<!DOCTYPE", "</",
                   # SQL and HTTP plumbing in the backend modules
                   "=?", "<?", "<>?", "SELECT ", "PRAGMA ", "ORDER BY", "LIMIT ", "COALESCE", "WHERE",
                   " AND ", " OR ", "BEGIN", "COMMIT", "ROLLBACK", "CAST(", "status='", "charset=",
                   "filename=", "max-age", "no-cache", "default-src", "json_", "::jsonb",
                   " IN (", "LIKE ?", "replace(", "sin(", "heartbeat")
# All-caps single words are treated as enum names unless listed here.
FORCE_UI = {"SPORCU", "PROTOKOL", "DEMO"}
# Files whose literals are data, not UI copy (place names, language self-names).
SKIP_FILES = ("TurkishLocale.kt", "TurkeyCities.kt", "WorldProvinces.kt", "AppLanguage.kt", "AppUiTranslations.kt",
              "turkish-locale.mjs", "legal-pages.mjs")


def load_ignore():
    path = os.path.join(ROOT, "scripts", "i18n_ignore.txt")
    if not os.path.exists(path):
        return set()
    with open(path, encoding="utf-8") as f:
        return {l.rstrip("\n") for l in f if l.strip() and not l.startswith("# ")}


def looks_like_ui_text(t, ignore=frozenset()):
    if t in ignore or len(t) > 600:
        return False
    lit = PLACEHOLDER.sub("", t).strip()
    if not WORD.search(lit):
        return False
    if any(sub in lit for sub in CODE_SUBSTRINGS):
        return False
    if "|" in lit and " " not in lit:
        return False
    if any(c in TR_CHARS for c in lit) or lit in FORCE_UI:
        return True
    return not any(p.match(lit) for p in CODE_PATTERNS)


def extract_js_literals(code):
    """String literals of a JS/TS module; template interpolations -> {{n}}."""
    out = []
    i, n = 0, len(code)

    def read_quoted(j, q):
        buf = []
        while j < n and code[j] != q and code[j] != "\n":
            if code[j] == "\\":
                buf.append({"n": "\n", "t": "\t"}.get(code[j + 1], code[j + 1])); j += 2
            else:
                buf.append(code[j]); j += 1
        out.append((code.count("\n", 0, j) + 1, "".join(buf)))
        return j + 1

    def read_template(j):
        parts, idx, start = [], 0, j
        while j < n:
            c = code[j]
            if c == "\\":
                parts.append({"n": "\n", "t": "\t"}.get(code[j + 1], code[j + 1])); j += 2
                continue
            if c == "`":
                j += 1
                break
            if code.startswith("${", j):
                depth, j = 1, j + 2
                while j < n and depth:
                    ch = code[j]
                    if ch == "`":
                        j = read_template(j + 1)
                        continue
                    if ch in "'\"":
                        j = read_quoted(j + 1, ch)
                        continue
                    depth += (ch == "{") - (ch == "}")
                    j += 1
                parts.append("{{%d}}" % idx); idx += 1
                continue
            parts.append(c); j += 1
        out.append((code.count("\n", 0, start) + 1, "".join(parts)))
        return j

    while i < n:
        c = code[i]
        if code.startswith("//", i) and (i == 0 or code[i - 1] != ":"):
            i = code.find("\n", i)
            if i < 0:
                break
            continue
        if code.startswith("/*", i):
            e = code.find("*/", i)
            i = n if e < 0 else e + 2
            continue
        if c == "`":
            i = read_template(i + 1)
            continue
        if c in "'\"":
            i = read_quoted(i + 1, c)
            continue
        i += 1
    return out


# ---------------------------------------------------------------- runtime port
SEPS = ["\n", " · ", " • ", " | ", " — ", " – "]


class Catalog:
    def __init__(self, data, lang):
        self.static = data["static"][lang]
        tpls = []
        for src, dst in data["templates"][lang].items():
            pat, cur = "", 0
            for m in PLACEHOLDER.finditer(src):
                pat += re.escape(src[cur:m.start()]) + r"([\s\S]*?)"
                cur = m.end()
            pat += re.escape(src[cur:])
            literal = PLACEHOLDER.sub("", src)
            generic = not any(ch.isalnum() for ch in literal)
            tpls.append((re.compile(pat), dst, len(literal), generic))
        tpls.sort(key=lambda t: (t[3], -t[2]))
        self.templates = tpls

    def covered(self, raw, depth=0):
        """True when the runtime would fully localize `raw` (placeholders are opaque)."""
        if not raw or depth > 4:
            return not raw
        if raw in self.static:
            return True
        if not any(c.isalpha() for c in PLACEHOLDER.sub("", raw)):
            return True  # numbers, symbols, a bare placeholder
        t = raw.strip()
        if t != raw:
            return self.covered(t, depth + 1)
        for pat, _dst, _spec, generic in self.templates:
            if generic:
                continue
            m = pat.fullmatch(raw)
            if m:
                return all(self.covered(g, depth + 1) for g in m.groups() if g and g != raw)
        if depth < 3:
            for sep in SEPS:
                if sep in raw:
                    parts = raw.split(sep)
                    if all(self.covered(p, depth + 1) for p in parts if p.strip()):
                        return True
            if ", " in raw and len(raw) <= 64 and not raw.endswith("."):
                parts = raw.split(", ")
                if 2 <= len(parts) <= 7 and all(len(p) <= 20 for p in parts):
                    if all(self.covered(p, depth + 1) for p in parts):
                        return True
            ci = raw.find(": ")
            if ci > 0 and raw.find(": ", ci + 2) < 0 and raw[:ci] in self.static:
                return self.covered(raw[ci + 2:], depth + 1)
            fs = raw.find(" ")
            if 1 <= fs <= 6:
                head, tail = raw[:fs], raw[fs + 1:]
                if not any(c.isalnum() for c in head) and tail.strip() and self.covered(tail, depth + 1):
                    return True
            ls = raw.rfind(" ")
            if ls > 0 and 1 <= len(raw) - ls - 1 <= 6:
                body, end = raw[:ls], raw[ls + 1:]
                if not any(c.isalnum() for c in end) and body.strip() and self.covered(body, depth + 1):
                    return True
        return False


def collect():
    found = {}

    def scan(path, extractor):
        if os.path.basename(path) in SKIP_FILES:
            return
        with open(path, encoding="utf-8") as f:
            code = f.read()
        rel = os.path.relpath(path, ROOT)
        for line, tpl in extractor(code):
            found.setdefault(tpl, []).append("%s:%d" % (rel, line))

    for ss in SOURCE_SETS:
        for dp, _dn, fns in os.walk(os.path.join(SRC, ss)):
            for fn in sorted(fns):
                if fn.endswith(".kt"):
                    scan(os.path.join(dp, fn), extract_literals)
    backend = os.path.join(ROOT, "backend", "src")
    for fn in sorted(os.listdir(backend)):
        if fn.endswith(".mjs"):
            scan(os.path.join(backend, fn), extract_js_literals)
    return found


def find_missing(data, lang="en-US"):
    ignore = load_ignore()
    literals = collect()
    ui = {t: locs for t, locs in literals.items() if looks_like_ui_text(t, ignore)}
    cat = Catalog(data, lang)
    # Multi-line literals are looked up line by line at runtime, so judge them the same way.
    return literals, ui, {t: locs for t, locs in ui.items()
                          if not all(cat.covered(seg.strip()) for seg in t.split("\n"))}


def catalog_keys(missing, cat):
    """Catalog keys that would cover `missing`: one per line, trimmed, like the runtime looks them up."""
    keys = set()
    for t in missing:
        for seg in t.split("\n"):
            seg = seg.strip()
            if seg and not cat.covered(seg):
                keys.add(seg)
    return sorted(keys)


def main():
    data = json.load(open(CATALOG, encoding="utf-8"))
    langs = list(data["static"])
    literals, ui, missing = find_missing(data)
    keys = catalog_keys(missing, Catalog(data, "en-US"))
    static = [t for t in keys if not PLACEHOLDER.search(t)]
    templates = [t for t in keys if PLACEHOLDER.search(t)]
    print("literals: %d  ui-candidates: %d  missing: %d (static %d, templates %d)" % (
        len(literals), len(ui), len(missing), len(static), len(templates)))
    by_file = {}
    for t, locs in missing.items():
        f = locs[0].rsplit(":", 1)[0]
        by_file[f] = by_file.get(f, 0) + 1
    for f, c in sorted(by_file.items(), key=lambda x: -x[1]):
        print("%5d  %s" % (c, f))
    if "-v" in sys.argv:
        for t in sorted(missing):
            print("  %-60s %s" % (missing[t][0], t.replace("\n", "\\n")[:120]))
    problems = len(missing)
    # every language must carry exactly the same keys and keep the placeholders
    for sec in ("static", "templates"):
        keys = set(data[sec]["en-US"])
        for l in langs:
            if set(data[sec][l]) != keys:
                print("PARITY: %s/%s differs from en-US" % (sec, l)); problems += 1
            for k, v in data[sec][l].items():
                if sorted(PLACEHOLDER.findall(k)) != sorted(PLACEHOLDER.findall(v)):
                    print("PLACEHOLDERS: %s/%s %r -> %r" % (sec, l, k, v)); problems += 1
    if "--json" in sys.argv:
        out = sys.argv[sys.argv.index("--json") + 1]
        json.dump({"static": static, "templates": templates,
                   "locations": {t: missing[t] for t in missing}}, open(out, "w", encoding="utf-8"),
                  ensure_ascii=False, indent=1)
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
