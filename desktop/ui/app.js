'use strict';
const $ = (id) => document.getElementById(id);
const ENGINES = [['Google', 'https://www.google.com/search?q=%s'], ['DuckDuckGo', 'https://duckduckgo.com/?q=%s'], ['Bing', 'https://www.bing.com/search?q=%s'],
  ['Yandex', 'https://yandex.com.tr/search/?text=%s'], ['Brave Search', 'https://search.brave.com/search?q=%s'], ['Startpage', 'https://www.startpage.com/do/search?q=%s']];
const ACCENTS = [['Kor turuncu', '#ff6a1a'], ['Zırh kırmızısı', '#ff2d2d'], ['Reaktör mavisi', '#22d3ee'], ['Mor', '#8b5cf6'], ['Neon yeşil', '#7cff4f'], ['Neon pembe', '#ff2bd6'], ['Neon sarı', '#f5ff3b']];
const ICONS = {
  back: 'M15 5l-7 7 7 7', forward: 'M9 5l7 7-7 7', reload: 'M19 12a7 7 0 1 1-2-5M19 4v5h-5', home: 'M4 11l8-7 8 7M6 10v10h12V10',
  add: 'M12 5v14M5 12h14', close: 'M6 6l12 12M18 6L6 18', search: 'M11 5a6 6 0 1 0 0 12 6 6 0 0 0 0-12zM16 16l4 4', more: 'M12 5v.1M12 12v.1M12 19v.1',
  shield: 'M12 3l8 3v5c0 5-4 9-8 10-4-1-8-5-8-10V6z', star: 'M12 3l2.7 6 6.3.6-4.8 4.2 1.4 6.2-5.6-3.3L6.4 20l1.4-6.2L3 9.6 9.3 9z',
  download: 'M12 4v11M7 10l5 5 5-5M5 20h14', key: 'M8 12a4 4 0 1 0 .1 0M11 12l9-9M16 7l3 3',
};
function icon(name) {
  const s = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  s.setAttribute('viewBox', '0 0 24 24');
  const p = document.createElementNS(s.namespaceURI, 'path');
  p.setAttribute('d', ICONS[name]);
  s.append(p);
  return s;
}
// Guvenli DOM: metinler her zaman textContent olarak eklenir.
function h(tag, props = {}, ...kids) {
  const e = Object.assign(document.createElement(tag), props);
  e.append(...kids.filter((k) => k != null && k !== false));
  return e;
}
const button = (label, onclick, cls = 'btn') => h('button', { type: 'button', className: cls, onclick }, label);
const call = (...a) => window.forge.call(...a);

let S, portable, version, nextId = 1, current;
const tabs = [];
let split = null;
const inSpace = () => tabs.filter((t) => t.ws === S.space);
const set = (key, value) => { S[key] = value; call('set', key, value); };
const engines = () => [...ENGINES.map(([t, u]) => ({ t, u })), ...S.engines];
const engineName = () => (engines().find((e) => e.u === S.engine) || engines()[0]).t;
const hostOf = (u) => { try { return new URL(u).hostname.replace(/^www\./, ''); } catch { return ''; } };
const errorText = (e) => String(e.message || e).replace(/^.*?Error: /, '');

let toastTimer;
function toast(text) {
  $('toast').textContent = text; $('toast').hidden = false;
  clearTimeout(toastTimer); toastTimer = setTimeout(() => { $('toast').hidden = true; }, 3000);
}

// ---------- Pencereler ----------
function modal(title, text, fields, actions) {
  const inputs = fields.map((f) => h('input', { placeholder: f.hint, value: f.value || '', type: f.type || 'text' }));
  const close = () => { $('modal').hidden = true; };
  const form = h('form', {}, h('h2', {}, title), text ? h('p', {}, text) : null, ...inputs,
    h('div', { className: 'actions' }, button('Vazgeç', close, ''), ...actions.map(([label, fn], i) =>
      h('button', { type: i === actions.length - 1 ? 'submit' : 'button', className: i === actions.length - 1 ? 'primary' : '',
        onclick: (e) => { e.preventDefault(); close(); fn(inputs.map((x) => x.value.trim())); } }, label))));
  $('modal').replaceChildren(form); $('modal').hidden = false;
  (inputs[0] || form.querySelector('.primary'))?.focus();
}

// ---------- Sekmeler ----------
function newTab(url = '', incognito = false, group = '') {
  const t = { id: nextId++, url, title: 'Yeni sekme', incognito, group, ws: S.space, view: null, used: 0, blocked: 0, thumb: '' };
  tabs.push(t);
  beep(660);
  select(t);
  return t;
}
async function snapshot() {
  const t = current;
  if (!t?.view || !t.ready) return;
  try { t.thumb = (await t.view.capturePage()).resize({ width: 400 }).toDataURL(); } catch { /* resimsiz */ }
}
function createView(t) {
  const v = h('webview', { src: t.url });
  v.setAttribute('partition', t.incognito ? 'gizli' : 'persist:forge');
  v.setAttribute('allowpopups', '');
  t.view = v; t.ready = false;
  v.addEventListener('dom-ready', () => { t.ready = true; refreshBar(); });
  const moved = (e) => { if (e.isMainFrame === false) return; t.url = e.url; refreshBar(); };
  v.addEventListener('did-navigate', (e) => { t.blocked = 0; moved(e); });
  v.addEventListener('did-navigate-in-page', moved);
  v.addEventListener('page-title-updated', (e) => { t.title = e.title; renderTabs(); });
  v.addEventListener('did-stop-loading', () => {
    if (!t.incognito) set('history', [{ t: t.title, u: t.url }, ...S.history.filter((x) => x.u !== t.url)].slice(0, 500));
    persist(); refreshBar();
  });
  v.addEventListener('did-fail-load', (e) => {
    if (!e.isMainFrame || e.errorCode === -3) return;
    toast('Sayfa açılamadı: ' + e.errorDescription);
    if (t === current && [-106, -105, -130].includes(e.errorCode)) openGame(true);
  });
  v.addEventListener('render-process-gone', () => { sleep(t); if (t === current) show(); });
  $('views').append(v);
}
function sleep(t) { t.view?.remove(); t.view = null; }
function sleepOld() {
  tabs.filter((t) => t.view && t !== current && t !== split).sort((a, b) => b.used - a.used).slice(Math.max(0, S.limit - 1)).forEach(sleep);
}
function select(t) {
  snapshot();
  current = t; t.used = performance.now();
  if (!t.view && t.url) createView(t);
  closePanel(); show(); sleepOld(); persist();
}
function show() {
  const two = split && split !== current && current.view && split.view;
  for (const v of $('views').children) {
    v.classList.toggle('active', v === current.view || (two && v === split.view));
    v.classList.toggle('left', !!two && v === current.view);
    v.classList.toggle('right', !!two && v === split.view);
  }
  $('home').hidden = !!current.view;
  $('findBar').hidden = true;
  if (!current.view) renderHome();
  refreshBar(); renderTabs();
}
function close(t) {
  const i = tabs.indexOf(t);
  if (!t.incognito && t.url) set('closed', [{ t: t.title, u: t.url }, ...S.closed].slice(0, 25));
  if (t === split) split = null;
  beep(330);
  const at = inSpace().indexOf(t);
  sleep(t); tabs.splice(i, 1);
  if (!inSpace().length) newTab();
  else if (t === current) { current = null; select(inSpace()[Math.max(0, at - 1)]); }
  else { show(); persist(); }
}
function persist() {
  const open = tabs.filter((t) => !t.incognito);
  set('tabs', open.map((t) => ({ t: t.title, u: t.url, g: t.group, w: t.ws, a: t === current })));
}
let dragged;
function renderTabs() {
  $('tabs').replaceChildren(...inSpace().map((t) => {
    const x = h('button', { title: 'Sekmeyi kapat', onclick: (e) => { e.stopPropagation(); close(t); } }, icon('close'));
    return h('div', { className: 'tab' + (t === current ? ' active' : ''), title: t.title, draggable: true,
      onclick: () => select(t), onauxclick: (e) => { if (e.button === 1) close(t); },
      ondragstart: () => { dragged = t; }, ondragover: (e) => e.preventDefault(),
      ondrop: () => { if (dragged && dragged !== t) { tabs.splice(tabs.indexOf(dragged), 1); tabs.splice(tabs.indexOf(t), 0, dragged); renderTabs(); persist(); } } },
    t.group ? h('b', {}, t.group) : null, h('span', {}, (t.incognito ? '[Gizli] ' : '') + t.title), x);
  }));
}
function refreshBar() {
  if (!current) return;
  if (document.activeElement !== $('address')) $('address').value = current.url;
  const v = current.view && current.ready ? current.view : null;
  $('backBtn').disabled = !v?.canGoBack(); $('fwdBtn').disabled = !v?.canGoForward();
  $('shieldBtn').classList.toggle('off', !S.adblock);
  $('starBtn').style.color = S.bookmarks.some((b) => b.u === current.url) ? 'var(--accent)' : '';
}
function go(input) {
  const s = input.trim();
  if (!s) return;
  let url = /^https?:\/\//i.test(s) ? s
    : !s.includes(' ') && /^[^.]+(\.[^.]+)+/.test(s) ? 'https://' + s
      : S.engine.replace('%s', encodeURIComponent(s));
  if (S.httpsOnly) url = url.replace(/^http:\/\//i, 'https://');
  guard(url, () => {
    closePanel(); current.url = url; $('address').blur();
    if (!current.view) createView(current);
    else current.view.setAttribute('src', url);
    show();
  });
}
function home() { sleep(current); current.url = ''; current.title = 'Yeni sekme'; closePanel(); show(); persist(); }

let newsCache;
async function loadNews(col) {
  const box = h('div', { className: 'news' }, 'Haberler yükleniyor…');
  col.classList.add('wide');
  col.append(box);
  try {
    if (!newsCache || Date.now() - newsCache.time > 600000 || newsCache.feed !== S.feed) newsCache = { feed: S.feed, time: Date.now(), list: await call('feed') };
    if (!newsCache.list.length) throw new Error('bos');
    box.replaceChildren(...newsCache.list.map((n) => {
      const b = button('', () => go(n.link), '');
      if (n.image && !S.noimages) b.append(h('img', { src: n.image, loading: 'lazy', alt: '' }));
      b.append(h('p', {}, n.title), h('small', {}, hostOf(n.link)));
      return b;
    }));
  } catch { newsCache = null; box.textContent = 'Haberler alınamadı'; }
}

// ---------- Paneller ----------
function openPanel(title, ...kids) {
  closeMenu();
  $('panel').replaceChildren(h('div', { className: 'col' }, h('h2', {}, h('button', { title: 'Kapat', className: 'btn', onclick: closePanel }, icon('back')), title), ...kids));
  $('panel').hidden = false;
}
function closePanel() { $('panel').hidden = true; $('panel').replaceChildren(); }
function row(title, sub, onclick, ...extra) {
  return h('div', { className: 'row', tabIndex: 0, onclick: onclick || null, onkeydown: (e) => { if (e.key === 'Enter') onclick?.(); } },
    h('div', {}, title, h('small', {}, sub)), ...extra);
}
const toggle = (title, sub, key, redraw) => row(title, (S[key] ? 'Açık · ' : 'Kapalı · ') + sub, () => { set(key, !S[key]); applyLook(); redraw(); });

function applyLook() {
  document.documentElement.style.setProperty('--accent', ACCENTS[S.accent % ACCENTS.length][1]);
  document.body.classList.toggle('bottom', S.bottomBar);
  refreshBar();
}
function choose(title, options, selected, pick) {
  openPanel(title, ...options.map((o, i) => row(o[0], o[1] || '', () => { pick(i); openSettings(); }, i === selected ? h('b', {}, '✓') : null)));
}
function openSettings() {
  openPanel('Ayarlar', h('h3', {}, 'Temel'),
    row('Arama motoru', engineName(), () => choose('Arama motoru', engines().map((e) => [e.t, e.u]), engines().findIndex((e) => e.u === S.engine), (i) => set('engine', engines()[i].u))),
    row('Arama motoru ekle', 'Kendi arama adresini tanımla', () => modal('Arama motoru ekle', 'Adreste arama yerine %s yaz.', [{ hint: 'Ad' }, { hint: 'https://…?q=%s' }], [['Ekle', ([t, u]) => {
      if (!t || !u.startsWith('https://') || !u.includes('%s')) return toast('Adres https:// ile başlamalı ve %s içermeli');
      set('engines', [...S.engines, { t, u }]); set('engine', u); openSettings();
    }]])),
    row('Adres çubuğu', S.bottomBar ? 'Altta' : 'Üstte', () => { set('bottomBar', !S.bottomBar); applyLook(); openSettings(); }),
    row('Gizlilik ve güvenlik', 'Engelleyici, çerezler, veriler', openPrivacy),
    row('Güvenlik kontrolü', 'Şifreler ve korumayı denetle', openCheck),
    row('Varsayılan tarayıcı', 'Windows ayarlarında Forge Browser seç', () => call('defaultBrowser')),
    row('Otomatik doldurma ve şifreler', 'Kasayı aç, Chrome’dan aktar', openVault),
    portable ? null : row('USB Kurulum', 'Adım adım USB belleğe kur', openUsb),
    row('Özellikler', 'Karanlık mod, hareketler, sesler, kenar çubuğu', openFeatures),
    row('Güncellemeleri denetle', 'Sürüm ' + version, checkUpdate),
    h('h3', {}, 'Gelişmiş'),
    row('Tema rengi', ACCENTS[S.accent % ACCENTS.length][0], () => choose('Tema rengi', ACCENTS.map((a) => [a[0]]), S.accent, (i) => { set('accent', i); applyLook(); })),
    row('RAM sınırı', S.limit + ' açık sekme', () => { const l = [2, 4, 8, 16, 32]; choose('RAM sınırı', l.map((n) => [n + ' sekme', 'Fazlası uyutulur']), l.indexOf(S.limit), (i) => { set('limit', l[i]); sleepOld(); }); }),
    toggle('Veri tasarrufu', 'Resimleri yükleme', 'noimages', openSettings),
    row('Yer imlerini içe aktar', 'Chrome HTML dosyasından', async () => { const r = await call('importBookmarks'); if (r) { S.bookmarks = r.bookmarks; toast(r.count + ' yer imi aktarıldı'); } }),
    row('Yeni sekme sayfası', 'Kısayollar, haberler', openCustomize),
    row('Hakkında', 'Forge Browser ' + version + (portable ? ' · USB sürümü' : '')));
}
function openPrivacy() {
  openPanel('Gizlilik ve güvenlik', toggle('Forge Kalkan', 'Reklam ve izleyicileri engelle', 'adblock', openPrivacy),
    toggle('Üçüncü taraf çerezleri', 'Kapalıyken daha gizli', 'cookies3', openPrivacy),
    toggle('Her zaman https', 'http adreslerini https olarak aç', 'httpsOnly', openPrivacy),
    row('Tarama verilerini sil', 'Geçmiş, çerezler, önbellek', clearData));
}
function clearData() {
  modal('Tarama verileri silinsin mi?', 'Geçmiş, son sekmeler, indirme listesi, çerezler ve önbellek silinir. Şifreler ve dosyalar kalır.', [], [['Sil', async () => {
    await call('clearData'); S.history = []; S.closed = []; S.downloads = []; toast('Temizlendi'); if (!current.view) renderHome();
  }]]);
}
async function openCheck() {
  const state = await call('vaultState');
  let text = state === 'new' ? 'Kasa henüz kurulmadı' : 'Kontrol için kasayı aç';
  if (state === 'open') {
    const list = await call('vaultList');
    text = `${list.length} kayıt, ${list.filter((l) => l.pass.length < 10).length} kısa, ${list.filter((l) => list.filter((x) => x.pass === l.pass).length > 1).length} tekrar kullanılan`;
  }
  openPanel('Güvenlik kontrolü', row('Şifreler', text, openVault), row('Forge Kalkan', S.adblock ? 'Açık' : 'Kapalı', openPrivacy),
    row('Https zorlaması', S.httpsOnly ? 'Açık' : 'Kapalı', openPrivacy), row('Güncelleme', 'Sürüm ' + version + ' · Yeni sürümler GitHub’da'));
}
function openCustomize() {
  openPanel('Yeni sekme sayfası', toggle('Kısayollar', 'Yer imleri ve sık gidilenler', 'shortcuts', openCustomize),
    toggle('Haber akışı', 'Sayfanın altında haberler', 'news', openCustomize), toggle('AI Modu düğmesi', 'Google AI Modu’nu açar', 'aiButton', openCustomize),
    row('Haber kaynağı (RSS)', S.feed, () => modal('RSS adresi', '', [{ hint: 'https://…', value: S.feed }], [['Kaydet', ([u]) => {
      if (!u.startsWith('https://')) return toast('Adres https:// ile başlamalı');
      set('feed', u); newsCache = null; openCustomize();
    }]])));
}
function openList(title, key) {
  const list = S[key];
  openPanel(title, key === 'history' && list.length ? button('Geçmişi temizle', () => { set('history', []); openList(title, key); }) : null,
    list.length ? null : h('p', {}, 'Henüz bir şey yok'),
    ...list.slice(0, 300).map((x) => row(x.t || x.u, x.u, () => (key === 'downloads' ? call('openDownload', x.u) : go(x.u)),
      h('button', { title: 'Listeden sil', onclick: (e) => { e.stopPropagation(); set(key, S[key].filter((y) => y !== x)); openList(title, key); } }, icon('close')))));
}

// ---------- Sekme izgarasi ----------
async function openTabs() {
  await snapshot();
  const grid = h('div', { className: 'grid' });
  const search = h('input', { placeholder: 'Sekmelerinizde arayın', oninput: () => fill() });
  const fill = () => {
    const q = search.value.toLocaleLowerCase('tr');
    grid.replaceChildren(...inSpace().sort((a, b) => a.group.localeCompare(b.group)).filter((t) => `${t.title} ${t.url} ${t.group}`.toLocaleLowerCase('tr').includes(q)).map((t) =>
      h('div', { className: 'card' + (t === current ? ' active' : ''), tabIndex: 0, onclick: () => select(t), onkeydown: (e) => { if (e.key === 'Enter') select(t); } },
        h('header', {}, h('span', {}, (t.group ? t.group + ' · ' : '') + t.title),
          h('button', { title: 'Sekmeyi kapat', onclick: (e) => { e.stopPropagation(); close(t); openTabs(); } }, icon('close'))),
        h('img', { src: t.thumb || 'logo.png', className: t.thumb ? '' : 'blank', alt: '' }))));
  };
  openPanel(S.space + ' · ' + inSpace().length + ' sekme', h('div', { className: 'search' }, search), grid);
  $('panel').firstChild.style.maxWidth = '1100px';
  fill(); search.focus();
}

// ---------- Sifreler ----------
async function openVault() {
  const state = await call('vaultState');
  if (state !== 'open') {
    return modal(state === 'new' ? 'Şifre kasası kur' : 'Kasayı aç',
      state === 'new' ? 'En az 8 karakterlik bir ana parola belirle. Unutursan şifreler kurtarılamaz.' : '',
      [{ hint: 'Ana parola', type: 'password' }], [['Aç', async ([p]) => {
        try { await call('vaultUnlock', p); openVault(); } catch (e) { toast(state === 'new' ? errorText(e) : 'Ana parola yanlış'); }
      }]]);
  }
  const list = await call('vaultList');
  const generate = () => Array.from(crypto.getRandomValues(new Uint32Array(18)), (n) => 'abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789!@#$%*-_'[n % 64]).join('');
  const edit = (l, i) => modal(i < 0 ? 'Yeni şifre' : 'Düzenle', '', [{ hint: 'Site', value: l.url }, { hint: 'Kullanıcı adı', value: l.user }, { hint: 'Şifre', value: l.pass }],
    [['Kaydet', async ([url, user, pass]) => { if (url && pass) { await call('vaultSave', { url, user, pass }, i); openVault(); } }]]);
  openPanel('Şifreler', h('div', { className: 'actions' },
    button('Ekle', () => edit({ url: '', user: '', pass: generate() }, -1)),
    button('İçe aktar (CSV)', async () => { try { const n = await call('vaultImport'); if (n != null) { toast(n + ' şifre aktarıldı. CSV dosyasını sil.'); openVault(); } } catch (e) { toast(errorText(e)); } }),
    button('Dışa aktar', async () => { if (await call('vaultExport')) toast('Dışa aktarıldı'); }),
    button('Kasayı kilitle', async () => { await call('vaultLock'); closePanel(); })),
  h('p', {}, 'Chrome: Ayarlar › Google Şifre Yöneticisi › Ayarlar › Şifreleri dışa aktar'),
  ...list.map((l, i) => row(hostOf(l.url.includes('://') ? l.url : 'https://' + l.url), l.user, () => edit(l, i),
    button('Kopyala', (e) => { e.stopPropagation(); call('copy', l.pass); toast('Şifre kopyalandı'); }),
    h('button', { title: 'Sil', onclick: (e) => { e.stopPropagation(); modal('Silinsin mi?', l.user, [], [['Sil', async () => { await call('vaultDelete', i); openVault(); }]]); } }, icon('close')))));
}
async function fillPassword() {
  if (!current.view || !current.url.startsWith('https://')) return toast('Şifre yalnızca https sayfalara doldurulur');
  if (await call('vaultState') !== 'open') return openVault();
  const found = await call('vaultFor', current.url);
  if (!found.length) return toast('Bu site için kayıtlı şifre yok');
  const view = current.view, host = hostOf(current.url);
  modal('Şifre doldur', host, [], found.slice(0, 5).map((l) => [l.user || 'Kullanıcı', () => {
    if (hostOf(view.getURL()) !== host) return;
    view.executeJavaScript(`(function(u,p){var f=document.querySelector('input[type=password]');if(!f)return;
      var a=Array.from(document.querySelectorAll('input')),i=a.indexOf(f),n=null;while(--i>=0){if(['text','email','tel'].includes(a[i].type)){n=a[i];break}}
      var s=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;
      function put(e,v){s.call(e,v);e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}))}
      if(n)put(n,u);put(f,p)})(${JSON.stringify(l.user)},${JSON.stringify(l.pass)})`);
  }]));
}
async function savePassword() {
  if (!current.view) return;
  if (await call('vaultState') !== 'open') return openVault();
  const url = current.url;
  const pair = await current.view.executeJavaScript(`(function(){var f=document.querySelector('input[type=password]');if(!f||!f.value)return null;
    var a=Array.from(document.querySelectorAll('input')),i=a.indexOf(f),u='';while(--i>=0){if(['text','email','tel'].includes(a[i].type)){u=a[i].value;break}}return[u,f.value]})()`);
  if (!pair) return toast('Önce şifreyi sayfadaki kutuya yaz');
  modal('Şifre kaydedilsin mi?', hostOf(url) + ' · ' + pair[0], [], [['Kaydet', async () => { await call('vaultSave', { url, user: String(pair[0]), pass: String(pair[1]) }, -1); toast('Kaydedildi'); }]]);
}

// ---------- USB kurulum sihirbazi ----------
function wizard(step, ...kids) {
  openPanel('USB Kurulum', h('div', { className: 'steps' }, ...[1, 2, 3, 4].map((i) => h('i', { className: i <= step ? 'on' : '' }))), ...kids);
}
async function openUsb() {
  if (portable) return;
  wizard(1, h('p', {}, 'USB belleği tak ve seç. Mevcut dosyaların silinmez; program ForgeBrowser klasörüne kopyalanır.'), h('p', {}, 'Sürücüler aranıyor…'));
  const list = await call('usbDrives');
  wizard(1, h('p', {}, 'USB belleği tak ve seç. Mevcut dosyaların silinmez; program ForgeBrowser klasörüne kopyalanır.'),
    ...list.map((d) => row(`${d.VolumeName || 'USB'} (${d.DeviceID})`, (d.FreeSpace / 1e9).toFixed(1) + ' GB boş', () => usbOptions(d.DeviceID, d.FreeSpace))),
    list.length ? null : h('p', {}, 'Takılı USB bellek bulunamadı.'),
    h('div', { className: 'actions' }, button('Yenile', openUsb), button('Klasör seç', async () => { const f = await call('usbFolder'); if (f) usbOptions(f); })));
}
function usbOptions(target, free) {
  if (free != null && free < 600e6) return toast('En az 600 MB boş alan gerekli');
  let copy = false;
  const option = h('input', { type: 'checkbox', onchange: () => { copy = option.checked; } });
  wizard(2, h('p', {}, 'Hedef: ' + target), h('label', { className: 'row' }, option, h('div', {}, 'Ayarlarımı ve yer imlerimi de kopyala', h('small', {}, 'Şifreler ve geçmiş kopyalanmaz'))),
    h('div', { className: 'actions' }, button('Geri', openUsb), button('USB’ye kur', () => usbRun(target, copy), 'btn primary')));
}
async function usbRun(target, copy) {
  const bar = h('progress', { id: 'usbBar', max: 100, value: 0 });
  wizard(3, h('p', {}, 'Kopyalanıyor. USB belleği çıkarma.'), bar);
  try {
    const dir = await call('usbInstall', target, copy);
    wizard(4, h('p', {}, 'Kurulum tamamlandı: ' + dir), h('p', {}, 'Herhangi bir Windows bilgisayarda bu klasörden “Forge Browser.exe” dosyasını aç. Veriler USB’de kalır.'),
      h('div', { className: 'actions' }, button('Bitti', closePanel, 'btn primary')));
  } catch (e) {
    wizard(3, h('p', {}, 'Kurulum başarısız: ' + errorText(e)), h('div', { className: 'actions' }, button('Başa dön', openUsb)));
  }
}

// ---------- Menu ve kisayollar ----------
function bookmark() {
  if (!current.url) return;
  const has = S.bookmarks.some((b) => b.u === current.url);
  set('bookmarks', has ? S.bookmarks.filter((b) => b.u !== current.url) : [...S.bookmarks, { t: current.title, u: current.url }]);
  toast(has ? 'Yer iminden çıkarıldı' : 'Yer imine eklendi'); refreshBar();
}
const zoom = (d) => { if (current.view && current.ready) current.view.setZoomLevel(d === 0 ? 0 : current.view.getZoomLevel() + d * 0.5); };
const ACTIONS = {
  newTab: () => newTab(), incognito: () => newTab('', true), closeTab: () => close(current),
  address: () => { $('address').focus(); $('address').select(); }, reload: () => current.view?.reload(),
  back: () => { if (current.view?.canGoBack()) current.view.goBack(); }, forward: () => { if (current.view?.canGoForward()) current.view.goForward(); },
  find: () => { if (current.view) { $('findBar').hidden = false; $('findText').focus(); } }, bookmark, history: () => openList('Geçmiş', 'history'),
  downloads: () => openList('İndirilenler', 'downloads'), print: () => current.view?.print(), zoomIn: () => zoom(1), zoomOut: () => zoom(-1), zoomReset: () => zoom(0),
  nextTab: () => { const l = inSpace(); select(l[(l.indexOf(current) + 1) % l.length]); },
  command: () => openCommand(), panic: () => panic(), shot: () => fullShot(),
  reopen: () => { const [x, ...rest] = S.closed; if (x) { set('closed', rest); newTab(x.u); } },
  escape: () => { closeMenu(); closeCommand(); $('modal').hidden = true; closePanel(); closeFind(); },
};
function closeFind() { if (!$('findBar').hidden) { $('findBar').hidden = true; current.view?.stopFindInPage('clearSelection'); } }
function closeMenu() { $('menu').hidden = true; }
function openMenu() {
  if (!$('menu').hidden) return closeMenu();
  const item = (label, fn, key) => h('button', { className: 'item', onclick: () => { closeMenu(); fn(); } }, label, key ? h('kbd', {}, key) : null);
  const quick = (name, title, fn) => h('button', { title, onclick: () => { closeMenu(); fn(); } }, icon(name));
  $('menu').replaceChildren(h('div', { className: 'icons' }, quick('back', 'Geri', ACTIONS.back), quick('forward', 'İleri', ACTIONS.forward), quick('star', 'Yer imi', bookmark), quick('download', 'PDF / yazdır', ACTIONS.print), quick('reload', 'Yenile', ACTIONS.reload)),
    item('Yeni sekme', ACTIONS.newTab, 'Ctrl+T'), item('Yeni gizli sekme', ACTIONS.incognito, 'Ctrl+Shift+N'),
    item('Sekmeyi gruba ekle', () => modal('Sekme grubu', 'Boş bırakırsan gruptan çıkar.', [{ hint: 'Grup adı', value: current.group }], [['Tamam', ([g]) => { current.group = g; renderTabs(); persist(); }]])), h('hr'),
    item('Geçmiş', ACTIONS.history, 'Ctrl+H'), item('Tarama verilerini sil', clearData), h('hr'),
    item('İndirilenler', ACTIONS.downloads, 'Ctrl+J'), item('Yer imleri', () => openList('Yer imleri', 'bookmarks')), item('Son sekmeler', () => openList('Son kapatılan sekmeler', 'closed')), item('Şifreler', openVault),
    current.view ? h('hr') : '', ...(current.view ? [item('Bu siteye şifre doldur', fillPassword), item('Bu sayfadaki şifreyi kaydet', savePassword), item('Sayfada bul', ACTIONS.find, 'Ctrl+F'),
      item('Adresi kopyala', () => { call('copy', current.url); toast('Kopyalandı'); })] : []), h('hr'),
    item('Komut çubuğu', openCommand, 'Ctrl+K'), item('GX Kontrol', openGx), item('Eklentiler', openExtensions), item('YouTube bildirimleri', openChannels), item('Cihaza gönder (telefon)', openDevices),
    current.view ? h('hr') : '', ...(current.view ? [item('Okuma modu', reader), item('Sayfayı Türkçeye çevir', translate), item('Videoyu küçük pencerede aç', pip),
      item('Tam sayfa ekran görüntüsü', fullShot, 'Ctrl+Shift+S'), item(split ? 'Bölünmüş ekranı kapat' : 'Yan yana aç', toggleSplit), item('Bu sitede karanlık mod aç/kapat', darkSite)] : []),
    item('Mini oyun', () => openGame()), item('Panik düğmesi', panic, 'Ctrl+Shift+X'), h('hr'),
    item('Ayarlar', openSettings), portable ? '' : item('USB Kurulum', openUsb), item('Yeni sekmeyi özelleştir', openCustomize),
    item('Yardım', () => go('https://github.com/FaikStark/Forge-Browser/issues')));
  $('menu').hidden = false;
}

// ---------- Baslangic ----------
(async () => {
  for (const [id, name] of [['backBtn', 'back'], ['fwdBtn', 'forward'], ['reloadBtn', 'reload'], ['homeBtn', 'home'], ['addBtn', 'add'], ['searchBtn', 'search'],
    ['shieldBtn', 'shield'], ['starBtn', 'star'], ['keyBtn', 'key'], ['menuBtn', 'more'], ['findClose', 'close']]) $(id).append(icon(name));
  ({ state: S, portable, version } = await call('init'));
  $('backBtn').onclick = ACTIONS.back; $('fwdBtn').onclick = ACTIONS.forward; $('reloadBtn').onclick = ACTIONS.reload; $('homeBtn').onclick = home;
  $('addBtn').onclick = ACTIONS.newTab; $('searchBtn').onclick = openTabs; $('starBtn').onclick = bookmark; $('keyBtn').onclick = openVault; $('menuBtn').onclick = openMenu;
  $('shieldBtn').onclick = () => {
    const host = hostOf(current.url), allowed = S.allowed.includes(host);
    modal('Forge Kalkan', `Bu sayfada engellenen: ${current.blocked} · Toplam: ${S.total}`, [], [
      ...(host ? [[allowed ? 'Bu sitede engelle' : 'Bu sitede izin ver', () => { set('allowed', allowed ? S.allowed.filter((x) => x !== host) : [...S.allowed, host]); ACTIONS.reload(); }]] : []),
      [S.adblock ? 'Kalkanı kapat' : 'Kalkanı aç', () => { set('adblock', !S.adblock); applyLook(); ACTIONS.reload(); }]]);
  };
  $('addressForm').onsubmit = (e) => { e.preventDefault(); go($('address').value); };
  $('address').onfocus = () => $('address').select();
  $('findBar').onsubmit = (e) => { e.preventDefault(); if ($('findText').value) current.view?.findInPage($('findText').value, { findNext: true }); };
  $('findClose').onclick = closeFind;
  document.addEventListener('mousedown', (e) => { if (!$('menu').contains(e.target) && !$('menuBtn').contains(e.target)) closeMenu(); });
  $('views').addEventListener('focusin', closeMenu);
  window.forge.on((type, data) => {
    if (type === 'open') newTab(data);
    else if (type === 'toast') toast(data);
    else if (type === 'shortcut') ACTIONS[data]?.();
    else if (type === 'gesture') gesture(data);
    else if (type === 'ramover') ramOver();
    else if (type === 'usb') { const bar = $('usbBar'); if (bar) bar.value = data; }
    else if (type === 'blocked') { S.total++; const t = tabs.find((x) => x.view && x.ready && x.view.getWebContentsId() === data); if (t) t.blocked++; }
  });
  applyLook();
  await initExtras();
  const saved = S.tabs;
  if (saved.length) {
    for (const s of saved) tabs.push({ id: nextId++, url: s.u, title: s.t, group: s.g || '', ws: s.w || 'Genel', incognito: false, view: null, used: 0, blocked: 0, thumb: '' });
    const active = tabs[Math.max(0, saved.findIndex((s) => s.a))];
    S.space = active.ws;
    renderSide();
    select(active);
  } else newTab();
})();
