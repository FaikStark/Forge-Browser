'use strict';
const assert = require('node:assert');
const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const L = require('../desktop/src/lib');

const out = fs.mkdtempSync(path.join(os.tmpdir(), 'logic-'));
execFileSync('javac', ['-d', out, 'app/src/main/java/com/starkforge/browser/Logic.java', 'tools/LogicTest.java']);
const java = (...a) => execFileSync('java', ['-cp', out, 'LogicTest', ...a]).toString().trim();

for (const [p, u] of [['youtube.com', 'https://www.youtube.com/watch?v=1'], ['*.site.com/*', 'https://a.site.com/x'], ['https://a.com/yol*', 'https://a.com/yol/1'],
  ['youtube.com', 'https://youtube.com.kotu.net/'], ['*.site.com', 'https://evilsite.com'], ['*', 'file:///etc/passwd'], ['example.com', 'https://example.com']]) {
  assert.strictEqual(java('matches', p, u), String(L.matches(p, u)), p + ' ' + u);
}
for (const u of ['https://paypa1.com', 'https://instagrarn.com', 'https://paypal-login.net', 'https://google.com@kotu.net', 'https://xn--pypal-4ve.com',
  'https://google.com', 'https://www.google.com.tr', 'https://example.org', 'http://192.168.1.1']) {
  assert.strictEqual(java('suspicious', u), String(!!L.suspicious(u)), u);
}
const code = L.newCode(), text = 'https://örnek.com/şğü?a=1';
assert.strictEqual(java('topic', code), L.topic(code));
assert.strictEqual(L.openLink(code, java('seal', code, 'abc https://a.com')), 'abc https://a.com');
assert.strictEqual(java('unseal', code, L.sealLink(code, 'https://a.com/x')), 'https://a.com/x');
console.log('Java-PC uyum testleri geçti');
