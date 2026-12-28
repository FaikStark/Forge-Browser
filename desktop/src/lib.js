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

// Eklenti eslesmesi: "*", "youtube.com", "*.site.com/yol*", "https://site.com/*"
function matches(pattern, url) {
  let u;
  try { u = new URL(url); } catch { return false; }
  if (!/^https?:$/.test(u.protocol)) return false;
  let p = String(pattern || '').trim().toLowerCase();
  if (!p) return false;
  if (p === '*' || p === '<all_urls>') return true;
  const scheme = p.match(/^(\*|https?):\/\//);
  if (scheme) { if (scheme[1] !== '*' && scheme[1] + ':' !== u.protocol) return false; p = p.slice(scheme[0].length); }
  const slash = p.indexOf('/');
  const hp = slash < 0 ? p : p.slice(0, slash), pp = slash < 0 ? '*' : p.slice(slash);
  const glob = (g) => new RegExp('^' + g.split('*').map((x) => x.replace(/[.+?^${}()|[\]\\]/g, '\\$&')).join('.*') + '$', 'i');
  const host = u.hostname.toLowerCase();
  const okHost = hp === '*' || (hp.startsWith('*.') ? host === hp.slice(2) || host.endsWith(hp.slice(1)) : host.replace(/^www\./, '') === hp.replace(/^www\./, ''));
  return okHost && glob(pp).test(u.pathname + u.search);
}

// Sahte site sezgisi: kara liste degil, adresin kendisine bakar.
const BRANDS = 'google youtube paypal instagram facebook whatsapp github microsoft apple netflix steamcommunity discord twitter trendyol hepsiburada sahibinden ziraatbank garantibbva isbank akbank roblox'.split(' ');
function oneEdit(a, b) {
  if (a === b || Math.abs(a.length - b.length) > 1) return false;
  let i = 0;
  while (i < a.length && a[i] === b[i]) i++;
  if (a.length === b.length) return a.slice(i + 1) === b.slice(i + 1) || (a[i] === b[i + 1] && a[i + 1] === b[i] && a.slice(i + 2) === b.slice(i + 2));
  return a.length > b.length ? a.slice(i + 1) === b.slice(i) : a.slice(i) === b.slice(i + 1);
}
function suspicious(url) {
  let u;
  try { u = new URL(url); } catch { return ''; }
  if (!/^https?:$/.test(u.protocol)) return '';
  if (u.username) return 'Adresin içinde kullanıcı adı var; gerçek site "@" işaretinden sonraki yer.';
  const host = u.hostname.toLowerCase().replace(/\.$/, '');
  if (host.split('.').some((l) => l.startsWith('xn--'))) return 'Adres, başka harflere benzeyen özel karakterler içeriyor.';
  if (/^[\d.]+$/.test(host) || !host.includes('.')) return '';
  const parts = host.split('.');
  const short = parts.length > 2 && ['com', 'net', 'org', 'gov', 'edu', 'co'].includes(parts[parts.length - 2]);
  const name = parts[parts.length - (short ? 3 : 2)];
  if (BRANDS.includes(name)) return '';
  const plain = name.replace(/0/g, 'o').replace(/1/g, 'l').replace(/rn/g, 'm').replace(/vv/g, 'w');
  for (const b of BRANDS) {
    if (plain === b || (b.length >= 6 && oneEdit(name, b))) return `"${name}" adı "${b}" adına çok benziyor.`;
    if (name.includes('-') && name.split('-').includes(b) && /(login|giris|secure|guvenli|verify|dogrula|hediye|free|bonus)/.test(name)) return `Adres "${b}" markasını giriş/hediye sözcükleriyle birlikte kullanıyor.`;
  }
  return '';
}

const newer = (a, b) => { const x = String(a).split('.').map(Number), y = String(b).split('.').map(Number); for (let i = 0; i < 3; i++) if ((x[i] || 0) !== (y[i] || 0)) return (x[i] || 0) > (y[i] || 0); return false; };

// Telefon <-> PC baglanti gonderme (Android'deki Logic.java ile ayni bicim)
const CODE = '23456789ABCDEFGHJKLMNPQRSTUVWXYZ';
const newCode = () => Array.from(crypto.randomBytes(12), (n) => CODE[n & 31]).join('');
const cleanCode = (s) => { const c = String(s).toUpperCase().replace(/[^A-Z0-9]/g, ''); return new RegExp(`^[${CODE}]{12}$`).test(c) ? c : ''; };
const pbkdf = (code, salt, n) => crypto.pbkdf2Sync(code, salt, 100000, n, 'sha256');
const topic = (code) => 'fb-' + pbkdf(code, 'forge-topic', 16).toString('hex');
function sealLink(code, text) {
  const iv = crypto.randomBytes(12), c = crypto.createCipheriv('aes-256-gcm', pbkdf(code, 'forge-key', 32), iv);
  const data = Buffer.concat([c.update(text, 'utf8'), c.final()]);
  return Buffer.concat([iv, data, c.getAuthTag()]).toString('base64url');
}
function openLink(code, sealed) {
  const all = Buffer.from(sealed, 'base64url'), d = crypto.createDecipheriv('aes-256-gcm', pbkdf(code, 'forge-key', 32), all.subarray(0, 12));
  d.setAuthTag(all.subarray(-16));
  return Buffer.concat([d.update(all.subarray(12, -16)), d.final()]).toString('utf8');
}

module.exports = { newCode, cleanCode, topic, sealLink, openLink, matches, suspicious, newer, blocked, parseCsv, csvToLogins, loginsToCsv, seal, open, derive, copyApp, parseFeed };
