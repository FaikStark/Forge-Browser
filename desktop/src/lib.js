'use strict';
// Electron'a bagli olmayan mantik: test edilebilir.
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');

const AD_HOSTS = new Set(('doubleclick.net googlesyndication.com googleadservices.com google-analytics.com googletagmanager.com '
  + 'googletagservices.com adservice.google.com adnxs.com adsrvr.org amazon-adsystem.com criteo.com criteo.net taboola.com '
  + 'outbrain.com pubmatic.com rubiconproject.com openx.net casalemedia.com smartadserver.com adform.net scorecardresearch.com '
  + 'quantserve.com hotjar.com mixpanel.com segment.io moatads.com serving-sys.com popads.net popcash.net propellerads.com '
  + 'adsterra.com mgid.com revcontent.com zedo.com yieldmo.com bidswitch.net sharethrough.com 3lift.com indexww.com teads.tv '
  + 'appsflyer.com adjust.com admatic.com.tr connect.facebook.net an.yandex.ru mc.yandex.ru').split(' '));

function blocked(host) {
  let h = String(host || '').toLowerCase();
  while (h.includes('.')) {
    if (AD_HOSTS.has(h)) return true;
    h = h.slice(h.indexOf('.') + 1);
  }
  return false;
}

function parseCsv(text) {
  const rows = [];
  let row = [], field = '', quoted = false;
  const s = text.replace(/^\uFEFF/, '');
  for (let i = 0; i < s.length; i++) {
    const c = s[i];
    if (quoted) {
      if (c !== '"') field += c;
      else if (s[i + 1] === '"') { field += '"'; i++; }
      else quoted = false;
    } else if (c === '"') quoted = true;
    else if (c === ',') { row.push(field); field = ''; }
    else if (c === '\n') { row.push(field); rows.push(row); row = []; field = ''; }
    else if (c !== '\r') field += c;
  }
  if (field || row.length) { row.push(field); rows.push(row); }
  return rows;
}

function csvToLogins(text) {
  const [head = [], ...rows] = parseCsv(text);
  const at = (...names) => head.findIndex((h) => names.includes(h.trim().toLowerCase()));
  const u = at('url', 'login_uri'), n = at('username', 'login_username'), p = at('password', 'login_password');
  if (u < 0 || n < 0 || p < 0) return null;
  return rows.filter((r) => r[p]).map((r) => ({ url: r[u], user: r[n] || '', pass: r[p] }));
}

const cell = (v) => '"' + String(v).replace(/"/g, '""') + '"';
const loginsToCsv = (list) => 'url,username,password\r\n' + list.map((l) => [l.url, l.user, l.pass].map(cell).join(',') + '\r\n').join('');

// Sifre kasasi: ana parola -> scrypt -> AES-256-GCM. USB ile baska bilgisayarda da acilir.
function seal(list, key, salt) {
  const iv = crypto.randomBytes(12);
  const c = crypto.createCipheriv('aes-256-gcm', key, iv);
  const data = Buffer.concat([c.update(JSON.stringify(list), 'utf8'), c.final()]);
  return JSON.stringify({ v: 1, salt: salt.toString('base64'), iv: iv.toString('base64'), tag: c.getAuthTag().toString('base64'), data: data.toString('base64') });
}
const derive = (password, salt) => crypto.scryptSync(password, salt, 32, { N: 32768, r: 8, p: 1, maxmem: 64 * 1024 * 1024 });
function open(sealed, password) {
  const o = JSON.parse(sealed);
  const salt = Buffer.from(o.salt, 'base64');
  const key = derive(password, salt);
  const d = crypto.createDecipheriv('aes-256-gcm', key, Buffer.from(o.iv, 'base64'));
  d.setAuthTag(Buffer.from(o.tag, 'base64'));
  const list = JSON.parse(Buffer.concat([d.update(Buffer.from(o.data, 'base64')), d.final()]).toString('utf8'));
  return { list, key, salt };
}

async function listFiles(root, skip, rel = '') {
  const out = [];
  for (const e of await fs.promises.readdir(path.join(root, rel), { withFileTypes: true })) {
    const r = path.join(rel, e.name);
    if (!rel && skip(e.name)) continue;
    if (e.isDirectory()) out.push(...await listFiles(root, skip, r));
    else if (e.isFile()) out.push(r);
  }
  return out;
}

// Programi USB'ye kopyalar. Kullanici verisi (data) hic kopyalanmaz.
async function copyApp(from, to, onProgress = () => {}) {
  const rel = path.relative(path.resolve(from), path.resolve(to));
  if (!rel || (!rel.startsWith('..') && !path.isAbsolute(rel))) throw new Error('Hedef, program klasorunun icinde olamaz');
  const files = await listFiles(from, (n) => n === 'data' || n === 'portable.flag' || /^Uninstall /i.test(n));
  let done = 0;
  for (const f of files) {
    await fs.promises.mkdir(path.dirname(path.join(to, f)), { recursive: true });
    await fs.promises.copyFile(path.join(from, f), path.join(to, f));
    onProgress(Math.round((++done / files.length) * 100));
  }
  await fs.promises.writeFile(path.join(to, 'portable.flag'), 'Forge Browser tasinabilir surum\r\n');
  return files.length;
}

function parseFeed(xml) {
  const text = (s) => (s || '').replace(/<!\[CDATA\[|\]\]>/g, '').replace(/&lt;/g, '<').replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"').replace(/&#39;|&apos;/g, "'").replace(/&amp;/g, '&').trim();
  return (xml.match(/<(item|entry)[\s>][\s\S]*?<\/\1>/g) || []).slice(0, 20).map((b) => {
    const tag = (n) => text((b.match(new RegExp(`<${n}(?:\\s[^>]*)?>([\\s\\S]*?)</${n}>`)) || [])[1]);
    const link = tag('link') || text((b.match(/<link[^>]+href="([^"]+)"/) || [])[1]);
    const image = text((b.match(/<(?:enclosure|media:content|media:thumbnail)[^>]+url="([^"]+)"/) || [])[1]) || tag('imageUrl')
      || (text(b).match(/<img[^>]+src=["'](https:\/\/[^"']+)/) || [])[1] || '';
    return { title: tag('title'), link, image: image.startsWith('https://') ? image : '' };
  }).filter((n) => n.title && /^https?:\/\//.test(n.link));
}

module.exports = { blocked, parseCsv, csvToLogins, loginsToCsv, seal, open, derive, copyApp, parseFeed };
