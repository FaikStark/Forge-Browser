'use strict';
const test = require('node:test');
const assert = require('node:assert');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const crypto = require('node:crypto');
const L = require('../src/lib');

test('reklam engelleyici', () => { assert(L.blocked('ad.doubleclick.net')); assert(!L.blocked('notdoubleclick.net')); });
test('csv gidis donus', () => {
  const list = [{ url: 'https://x.com', user: 'a', pass: 'p,"q' }];
  assert.deepStrictEqual(L.csvToLogins(L.loginsToCsv(list)), list);
  assert.strictEqual(L.csvToLogins('a,b\n1,2'), null);
});
test('kasa', () => {
  const salt = crypto.randomBytes(16), s = L.seal([{ pass: 'x' }], L.derive('parola123', salt), salt);
  assert.strictEqual(L.open(s, 'parola123').list[0].pass, 'x');
  assert.throws(() => L.open(s, 'yanlis'));
});
test('haber akisi', () => {
  const n = L.parseFeed('<rss><item><title><![CDATA[A &amp; B]]></title><link>https://a.com/1</link><enclosure url="https://a.com/i.jpg"/></item></rss>');
  assert.deepStrictEqual(n, [{ title: 'A & B', link: 'https://a.com/1', image: 'https://a.com/i.jpg' }]);
});
test('usb kopyalama veriyi tasimaz', async () => {
  const d = fs.mkdtempSync(path.join(os.tmpdir(), 'forge-')), a = path.join(d, 'app'), b = path.join(d, 'usb');
  fs.mkdirSync(path.join(a, 'data'), { recursive: true }); fs.mkdirSync(path.join(a, 'resources'));
  fs.writeFileSync(path.join(a, 'x.exe'), '1'); fs.writeFileSync(path.join(a, 'resources', 'app.asar'), '2'); fs.writeFileSync(path.join(a, 'data', 'vault'), '3');
  assert.strictEqual(await L.copyApp(a, b), 2);
  assert(fs.existsSync(path.join(b, 'portable.flag'))); assert(!fs.existsSync(path.join(b, 'data')));
  await assert.rejects(L.copyApp(a, path.join(a, 'ic')));
});
test('eklenti eslesmesi', () => {
  assert(L.matches('youtube.com', 'https://www.youtube.com/watch?v=1'));
  assert(L.matches('*.site.com/*', 'https://a.site.com/x')); assert(L.matches('*', 'http://a.com'));
  assert(L.matches('https://a.com/yol*', 'https://a.com/yol/1'));
  assert(!L.matches('youtube.com', 'https://youtube.com.kotu.net/')); assert(!L.matches('*.site.com', 'https://evilsite.com'));
  assert(!L.matches('*', 'file:///etc/passwd'));
});
test('sahte site sezgisi', () => {
  for (const u of ['https://paypa1.com', 'https://g00gle.com/x', 'https://instagrarn.com', 'https://paypal-login.net', 'https://google.com@kotu.net', 'https://xn--pypal-4ve.com']) assert(L.suspicious(u), u);
  for (const u of ['https://google.com', 'https://www.google.com.tr', 'https://github.com/a', 'https://example.org', 'http://192.168.1.1', 'https://trthaber.com']) assert.strictEqual(L.suspicious(u), '', u);
  assert(L.newer('1.2.0', '1.1.9')); assert(!L.newer('1.1.0', '1.1.0'));
});
