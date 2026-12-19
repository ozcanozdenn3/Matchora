import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { SPORTS } from '../src/sports.mjs';

const MODELS = new URL('../../composeApp/src/commonMain/kotlin/com/matchora/app/domain/Models.kt', import.meta.url);

/** Entry names of `enum class Sport`, read from Kotlin source without running it. */
function kotlinSportNames(source) {
  const head = /\benum\s+class\s+Sport\b[^{]*\{/.exec(source);
  assert.ok(head, 'enum class Sport was not found in Models.kt');
  const entries = [];
  let entry = '', depth = 0, i = head.index + head[0].length;
  const flush = () => { if (entry.trim()) entries.push(entry.trim()); entry = ''; };
  scan: for (; i < source.length; i++) {
    const char = source[i], next = source[i + 1];
    if (char === '/' && next === '/') { while (i < source.length && source[i] !== '\n') i++; continue; }
    if (char === '/' && next === '*') { i = source.indexOf('*/', i + 2) + 1; assert.ok(i > 0, 'unterminated comment'); continue; }
    if (char === '"') {
      const raw = source.startsWith('"""', i), close = raw ? '"""' : '"';
      i += close.length;
      while (i < source.length && !source.startsWith(close, i)) i += !raw && source[i] === '\\' ? 2 : 1;
      i += close.length - 1; continue;
    }
    if (char === "'") { i += source[i + 1] === '\\' ? 3 : 2; continue; }
    if ('({['.includes(char)) depth++;
    else if (')]'.includes(char)) depth--;
    else if (char === '}') { if (depth === 0) break scan; depth--; }
    else if (depth === 0 && char === ',') { flush(); continue; }
    else if (depth === 0 && char === ';') break scan;
    if (depth === 0 || entry) entry += char;
  }
  flush();
  return entries.map(text => {
    const name = /^(?:@[\w.]+(?:\([^)]*\))?\s*)*([A-Za-z_][A-Za-z0-9_]*)/.exec(text)?.[1];
    assert.ok(name, `unreadable enum entry: ${text.slice(0, 40)}`);
    return name;
  });
}

test('the Kotlin enum reader handles comments, constructor arguments and members', () => {
  const sample = `enum class SportCategory { A, B }
    enum class Sport(val label: String = "x, y") {
      FOOTBALL("Futbol, saha"), // TENNIS,
      /* PADEL, */ CHESS('c') { override fun x() = listOf(1, 2) },
      @Deprecated("old") CUSTOM;
      val other = listOf(ONE, TWO)
    }`;
  assert.deepEqual(kotlinSportNames(sample), ['FOOTBALL', 'CHESS', 'CUSTOM']);
  assert.deepEqual(kotlinSportNames('enum class Sport {\n  A,\n  B, C\n}'), ['A', 'B', 'C']);
});

test('the app Sport enum and the server catalog hold exactly the same codes', async () => {
  const names = kotlinSportNames(await readFile(MODELS, 'utf8'));
  assert.equal(new Set(names).size, names.length, 'the app enum repeats a code');
  const app = new Set(names), server = new Set(SPORTS);
  assert.deepEqual(
    { missingInApp: SPORTS.filter(code => !app.has(code)), unknownToServer: names.filter(code => !server.has(code)) },
    { missingInApp: [], unknownToServer: [] });
});
