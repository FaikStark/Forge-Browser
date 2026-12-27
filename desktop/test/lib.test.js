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
