'use strict';
// Yeni sekme sayfasi, kenar cubugu, calisma alanlari, komut cubugu, GX, eklentiler, sayfa araclari.

const WALLS = [
  ['Forge közü', 'radial-gradient(900px 500px at 50% 110%, #ff6a1a55, transparent 70%), linear-gradient(180deg,#0b0b0f,#14100d)'],
  ['Reaktör', 'radial-gradient(600px 600px at 50% 30%, #22d3ee33, transparent 70%), linear-gradient(180deg,#03070d,#061626)'],
  ['Zırh', 'linear-gradient(135deg,#1a0305 0%,#5c0b10 55%,#b8860b 140%)'],
  ['Gece mavisi', 'radial-gradient(800px 400px at 15% 15%, #3b4cca66, transparent), linear-gradient(160deg,#070a1c,#0d1330)'],
  ['Aurora', 'radial-gradient(700px 350px at 20% 20%, #00ffa355, transparent), radial-gradient(700px 400px at 85% 30%, #8b5cf666, transparent), #05080f'],
  ['Neon', 'radial-gradient(600px 400px at 0% 100%, #ff2bd655, transparent), radial-gradient(600px 400px at 100% 0%, #22d3ee55, transparent), #07040f'],
  ['Sade siyah', '#000'],
];
const PANELS = [['WhatsApp', 'https://web.whatsapp.com'], ['Telegram', 'https://web.telegram.org'], ['Discord', 'https://discord.com/app'],
  ['YouTube Music', 'https://music.youtube.com'], ['Instagram', 'https://www.instagram.com']].map(([t, u]) => ({ t, u }));
const panelList = () => S.panels || PANELS;
let customWall = '';

async function initExtras() {
  customWall = await call('wallpaper');
  $('sideClose').append(icon('close')); $('sideReload').append(icon('reload'));
  $('sideClose').onclick = () => openPanelSide(null);
  $('sideReload').onclick = () => sideView?.reload();
  renderSide();
}

let audio;
function beep(freq) {
  if (!S?.sounds) return;
  audio = audio || new AudioContext();
  const o = audio.createOscillator(), g = audio.createGain();
  o.type = 'triangle'; o.frequency.value = freq;
  g.gain.setValueAtTime(0.06, audio.currentTime); g.gain.exponentialRampToValueAtTime(0.001, audio.currentTime + 0.12);
  o.connect(g).connect(audio.destination); o.start(); o.stop(audio.currentTime + 0.12);
}

// ---------- Yeni sekme ----------
let clockTimer;
function renderHome() {
  const t = current;
  const home = $('home');
  const wall = customWall && S.wallpaper === -1 ? `url("${customWall}")` : (WALLS[S.wallpaper] || WALLS[0])[1];
  home.style.background = t.incognito ? '#0a0a10' : wall;
  home.style.backgroundSize = 'cover'; home.style.backgroundPosition = 'center';
  home.style.setProperty('--dim-wall', S.wallpaper === -1 ? S.dim / 100 : 0);
  const time = h('div', { className: 'clock' }), hello = h('p', { className: 'hello' });
  const tick = () => {
    const d = new Date(), hr = d.getHours();
    time.textContent = d.toLocaleTimeString('tr-TR', { hour: '2-digit', minute: '2-digit' });
    hello.textContent = (hr < 6 ? 'İyi geceler' : hr < 12 ? 'Günaydın' : hr < 18 ? 'İyi günler' : 'İyi akşamlar') + ' · ' + d.toLocaleDateString('tr-TR', { day: 'numeric', month: 'long', weekday: 'long' });
  };
  tick(); clearInterval(clockTimer); clockTimer = setInterval(tick, 5000);
  const search = h('input', { placeholder: engineName() + ' ile ara ya da adres yaz' });
  const col = h('div', { className: 'col home' }, t.incognito ? h('h1', {}, 'Gizli sekme') : time,
    t.incognito ? h('p', { className: 'hello' }, 'Geçmiş ve çerezler kaydedilmez.') : hello,
    h('form', { className: 'search glass', onsubmit: (e) => { e.preventDefault(); go(search.value); } }, icon('search'), search),
    h('div', { className: 'pills' }, S.aiButton ? button('AI Modu', () => go('https://www.google.com/search?udm=50'), 'glass') : null,
      button('Gizli mod', () => newTab('', true), 'glass'), button('Arka plan', openWalls, 'glass')));
  if (S.shortcuts) col.append(tiles());
  home.replaceChildren(col);
  if (S.news && !t.incognito) loadNews(col);
}
function tiles() {
  const list = S.tiles.length ? S.tiles : [['YouTube', 'https://youtube.com'], ['Wikipedia', 'https://tr.wikipedia.org'], ['GitHub', 'https://github.com'], ['Stark Forge', 'https://starkforge.site']].map(([n, u]) => ({ t: n, u }));
  const save = (l) => { set('tiles', l); renderHome(); };
  return h('div', { className: 'tiles' }, ...list.map((x) => h('div', { className: 'tile glass', tabIndex: 0, title: x.u, onclick: () => go(x.u), onkeydown: (e) => { if (e.key === 'Enter') go(x.u); } },
    h('b', {}, (x.t || '?')[0].toLocaleUpperCase('tr')), h('span', {}, x.t),
    h('button', { title: 'Kaldır', onclick: (e) => { e.stopPropagation(); save(list.filter((y) => y !== x)); } }, icon('close')))),
  h('div', { className: 'tile glass', tabIndex: 0, onclick: () => modal('Kısayol ekle', '', [{ hint: 'Ad' }, { hint: 'https://…' }], [['Ekle', ([n, u]) => {
    if (!u) return;
    const url = /^https?:\/\//i.test(u) ? u : 'https://' + u;
    save([...list, { t: n || hostOf(url), u: url }]);
  }]]) }, h('b', {}, '+'), h('span', {}, 'Ekle')));
}
function openWalls() {
  const pick = (i) => { set('wallpaper', i); if (!current.view) renderHome(); openWalls(); };
  const custom = async () => {
    try { const data = await call('pickWallpaper'); if (data) { customWall = data; pick(-1); } } catch (e) { toast(errorText(e)); }
  };
  const swatch = (name, css, i) => {
    const b = h('button', { className: 'swatch' + (S.wallpaper === i ? ' on' : ''), onclick: () => pick(i) }, h('span', {}, name));
    b.style.background = css; b.style.backgroundSize = 'cover';
    return b;
  };
  const dim = h('input', { type: 'range', min: 0, max: 80, value: S.dim, onchange: () => { set('dim', Number(dim.value)); if (!current.view) renderHome(); } });
  openPanel('Arka plan', h('div', { className: 'swatches' }, ...WALLS.map((w, i) => swatch(w[0], w[1], i)), customWall ? swatch('Senin resmin', `url("${customWall}") center/cover`, -1) : null),
    h('div', { className: 'actions' }, button('Bilgisayardan resim seç', custom, 'btn primary')), h('h3', {}, 'Resim karartma'), dim);
}

// ---------- Kenar cubugu ve calisma alanlari ----------
let sideView, sideOpen = null;
const sideViews = new Map();
function renderSide() {
  document.documentElement.style.setProperty('--left', S.sidebar ? (sideOpen ? '428px' : '48px') : '0px');
  $('side').hidden = !S.sidebar;
  const space = (name) => h('button', { className: 'space' + (S.space === name ? ' on' : ''), title: 'Çalışma alanı: ' + name, onclick: () => switchSpace(name) }, name.slice(0, 2));
  const panel = (p) => h('button', { className: 'app' + (sideOpen?.u === p.u ? ' on' : ''), title: p.t, onclick: () => openPanelSide(sideOpen?.u === p.u ? null : p) }, p.t.split(' ').map((w) => w[0]).join('').slice(0, 2));
  $('side').replaceChildren(...S.spaces.map(space),
    h('button', { title: 'Yeni çalışma alanı', onclick: () => modal('Yeni çalışma alanı', '', [{ hint: 'Ad' }], [['Ekle', ([n]) => { if (n && !S.spaces.includes(n)) { set('spaces', [...S.spaces, n]); switchSpace(n); } }]]) }, icon('add')),
    h('hr'), ...panelList().map(panel),
    h('button', { title: 'Kenar çubuğuna site ekle', onclick: () => modal('Kenar çubuğuna ekle', '', [{ hint: 'Ad' }, { hint: 'https://…' }], [['Ekle', ([t, u]) => {
      if (!t || !u.startsWith('https://')) return toast('Ad ve https:// adresi gerekli');
      set('panels', [...panelList(), { t, u }]); renderSide();
    }]]) }, icon('add')));
}
function openPanelSide(p) {
  sideOpen = p;
  $('sidePanel').hidden = !p;
  if (p) {
    if (!sideViews.has(p.u)) {
      const v = h('webview', { src: p.u });
      v.setAttribute('partition', 'persist:forge'); v.setAttribute('allowpopups', '');
      sideViews.set(p.u, v); $('sideViews').append(v);
    }
    sideView = sideViews.get(p.u);
    for (const v of $('sideViews').children) v.classList.toggle('active', v === sideView);
    $('sideTitle').textContent = p.t;
  }
  renderSide();
}
function switchSpace(name) {
  set('space', name); split = null; renderSide();
  const list = inSpace();
  if (list.length) select(list.reduce((a, b) => (b.used > a.used ? b : a))); else newTab();
}

// ---------- Bolunmus ekran ----------
function splitWith(t) {
  split = t;
  if (!t.view && t.url) createView(t);
  closePanel(); show();
}
function toggleSplit() {
  if (split) { split = null; return show(); }
  const others = inSpace().filter((t) => t !== current && t.url);
  if (!current.view || !others.length) return toast('Yan yana için iki açık sayfa gerekli');
  if (others.length === 1) return splitWith(others[0]);
  openPanel('Yanına hangi sekme gelsin?', ...others.map((t) => row(t.title, t.url, () => splitWith(t))));
}

// ---------- Komut cubugu ----------
function commands() {
  return [...inSpace().filter((t) => t !== current).map((t) => ['Sekme', t.title, () => select(t)]),
    ...[['Yeni sekme', () => newTab()], ['Gizli sekme', () => newTab('', true)], ['GX Kontrol', openGx], ['Eklentiler', openExtensions], ['Arka plan değiştir', openWalls],
      ['Geçmiş', ACTIONS.history], ['İndirilenler', ACTIONS.downloads], ['Ayarlar', openSettings], ['Şifreler', openVault], ['Okuma modu', reader], ['Sayfayı çevir', translate],
      ['Video küçük pencere', pip], ['Tam sayfa ekran görüntüsü', fullShot], ['Yan yana aç', toggleSplit], ['Mini oyun', () => openGame()], ['Panik düğmesi', panic]].map(([t, f]) => ['Komut', t, f]),
    ...S.spaces.map((s) => ['Alan', s, () => switchSpace(s)]),
    ...S.bookmarks.map((b) => ['Yer imi', b.t || b.u, () => go(b.u)]),
    ...S.history.slice(0, 150).map((x) => ['Geçmiş', x.t || x.u, () => go(x.u)])];
}
function closeCommand() { $('cmd').hidden = true; }
function openCommand() {
  closeMenu();
  const all = commands();
  let found = [], at = 0;
  const list = h('div', {});
  const run = (i) => { closeCommand(); if (found[i]) found[i][2](); else if (input.value.trim()) go(input.value); };
  const fill = () => {
    const q = input.value.toLocaleLowerCase('tr');
    found = all.filter(([k, t]) => (k + ' ' + t).toLocaleLowerCase('tr').includes(q)).slice(0, 9);
    at = Math.min(at, Math.max(0, found.length - 1));
    list.replaceChildren(...found.map(([k, t], i) => h('button', { className: i === at ? 'on' : '', onclick: () => run(i) }, h('span', {}, t), h('small', {}, k))));
  };
  const input = h('input', { placeholder: 'Sekme, komut, yer imi ya da arama…', oninput: () => { at = 0; fill(); }, onkeydown: (e) => {
    if (e.key === 'ArrowDown') at = (at + 1) % Math.max(1, found.length);
    else if (e.key === 'ArrowUp') at = (at + found.length - 1) % Math.max(1, found.length);
    else if (e.key === 'Enter') return run(at);
    else if (e.key === 'Escape') return closeCommand();
    else return;
    e.preventDefault(); fill();
  } });
  $('cmd').replaceChildren(h('div', { className: 'box' }, input, list));
  $('cmd').onclick = (e) => { if (e.target === $('cmd')) closeCommand(); };
  $('cmd').hidden = false; fill(); input.focus();
}

// ---------- GX Kontrol ----------
let gxTimer;
function openGx() {
  const meter = (name) => { const v = h('b', {}, '…'), bar = h('progress', { max: 100, value: 0 }); return { v, bar, box: h('div', { className: 'meter' }, h('small', {}, name), v, bar) }; };
  const ram = meter('Bellek'), cpu = meter('İşlemci');
  const choice = (title, key, options) => [h('h3', {}, title), h('div', { className: 'chips' }, ...options.map(([label, value]) =>
    button(label, async () => { await call('gx', key, value); S[key] = value; openGx(); }, 'btn' + (S[key] === value ? ' primary' : ''))))];
  openPanel('GX Kontrol', h('div', { className: 'meters' }, ram.box, cpu.box),
    ...choice('Bellek sınırı (aşılınca eski sekmeler uyutulur)', 'ramLimit', [['Kapalı', 0], ['1 GB', 1024], ['2 GB', 2048], ['4 GB', 4096]]),
    ...choice('İşlemci frenleyici (sayfaları yavaşlatır)', 'cpuRate', [['Kapalı', 1], ['Yarı hız', 2], ['Çeyrek hız', 4]]),
    ...choice('İnternet hızı sınırı', 'netKbps', [['Kapalı', 0], ['1 Mbit', 1000], ['5 Mbit', 5000], ['20 Mbit', 20000]]));
  const mark = $('panel').firstChild;
  clearInterval(gxTimer);
  const update = async () => {
    if (!mark.isConnected) return clearInterval(gxTimer);
    const s = await call('stats');
    ram.v.textContent = s.ram + ' MB'; ram.bar.value = Math.min(100, s.ram / (S.ramLimit || 4096) * 100);
    cpu.v.textContent = '%' + s.cpu; cpu.bar.value = Math.min(100, s.cpu);
  };
  gxTimer = setInterval(update, 1500); update();
}
function ramOver() {
  const t = tabs.filter((x) => x.view && x !== current && x !== split).sort((a, b) => a.used - b.used)[0];
  if (t) { sleep(t); toast('Bellek sınırı: “' + t.title + '” uyutuldu'); }
}

// ---------- Eklentiler ----------
const EXAMPLE = { name: 'Yeni eklentim', match: 'example.com', js: "// Sayfa açılınca çalışır. document ile sayfayı değiştirebilirsin.\ndocument.querySelector('h1').textContent = 'Forge eklentisi çalışıyor!';", css: 'h1 { color: #ff6a1a; }', on: true };
function openExtensions() {
  const save = (list) => { set('exts', list); openExtensions(); };
  openPanel('Eklentiler',
    row('Geliştirici modu', S.dev ? 'Açık · kendi eklentini yazabilirsin' : 'Kapalı', () => { set('dev', !S.dev); openExtensions(); }),
    h('div', { className: 'actions' }, S.dev ? button('Yeni eklenti yaz', () => editExtension(-1), 'btn primary') : null,
      button('Dosyadan ekle', async () => { try { const x = await call('extImport'); if (x) { save([...S.exts, x]); toast('Eklendi, kapalı. Güveniyorsan aç.'); } } catch (e) { toast(errorText(e)); } })),
    h('p', {}, 'Eklenti, eşleştiği sayfada yazdığın her şeyi (şifreler dahil) okuyabilir. Tanımadığın kişinin eklentisini açma. Gizli sekmede eklentiler çalışmaz.'),
    S.exts.length ? null : h('p', {}, 'Henüz eklenti yok.'),
    ...S.exts.map((x, i) => row(x.name, (x.on ? 'Açık · ' : 'Kapalı · ') + x.match, () => { save(S.exts.map((y, j) => (j === i ? { ...y, on: !y.on } : y))); toast('Sayfayı yenileyince geçerli olur'); },
      S.dev ? button('Düzenle', (e) => { e.stopPropagation(); editExtension(i); }) : null,
      button('Dışa aktar', (e) => { e.stopPropagation(); call('extExport', x); }),
      h('button', { title: 'Sil', onclick: (e) => { e.stopPropagation(); modal('Eklenti silinsin mi?', x.name, [], [['Sil', () => save(S.exts.filter((_, j) => j !== i))]]); } }, icon('close')))));
}
function editExtension(i) {
  const x = i < 0 ? EXAMPLE : S.exts[i];
  const name = h('input', { value: x.name }), match = h('input', { value: x.match });
  const js = h('textarea', { value: x.js, spellcheck: false, rows: 14 }), css = h('textarea', { value: x.css, spellcheck: false, rows: 6 });
  for (const area of [js, css]) area.onkeydown = (e) => { if (e.key === 'Tab') { e.preventDefault(); area.setRangeText('  ', area.selectionStart, area.selectionEnd, 'end'); } };
  openPanel(i < 0 ? 'Yeni eklenti' : 'Eklentiyi düzenle', h('div', { className: 'editor' },
    h('label', {}, 'Ad', name), h('label', {}, 'Hangi sitelerde (youtube.com, *.site.com/*, * = hepsi)', match), h('label', {}, 'JavaScript', js), h('label', {}, 'CSS', css)),
  h('div', { className: 'actions' }, button('Vazgeç', openExtensions), button('Kaydet', () => {
    if (!name.value.trim() || !match.value.trim()) return toast('Ad ve site gerekli');
    const next = { name: name.value.trim(), match: match.value.trim(), js: js.value, css: css.value, on: i < 0 ? true : x.on };
    set('exts', i < 0 ? [...S.exts, next] : S.exts.map((y, j) => (j === i ? next : y)));
    openExtensions(); toast('Kaydedildi. Sayfayı yenile.');
  }, 'btn primary')));
}

// ---------- Sayfa araclari ----------
const page = () => (current.view && current.ready ? current.view : null);
async function reader() {
  const v = page();
  if (!v) return toast('Açık sayfa yok');
  const a = await v.executeJavaScript(`(function(){var best=null,score=0;document.querySelectorAll('article,main,section,div').forEach(function(e){var s=0;e.querySelectorAll(':scope > p').forEach(function(p){s+=p.innerText.length});if(s>score){score=s;best=e}});
    return best&&score>200?{title:document.title,parts:Array.from(best.querySelectorAll('h2,h3,p,li')).map(function(e){return[e.tagName,e.innerText.trim()]}).filter(function(x){return x[1]}).slice(0,600)}:null})()`);
  if (!a) return toast('Bu sayfada okunacak bir yazı bulunamadı');
  openPanel('Okuma modu', h('article', { className: 'reader' }, h('h1', {}, a.title), ...a.parts.map(([tag, text]) => h(tag === 'H2' || tag === 'H3' ? 'h3' : 'p', {}, text))));
}
function translate() { if (current.url) go('https://translate.google.com/translate?sl=auto&tl=tr&u=' + encodeURIComponent(current.url)); }
async function pip() {
  const v = page();
  if (!v) return toast('Açık sayfa yok');
  const ok = await v.executeJavaScript(`(function(){var v=Array.from(document.querySelectorAll('video')).sort(function(a,b){return b.clientWidth-a.clientWidth})[0];if(!v)return false;v.disablePictureInPicture=false;return v.requestPictureInPicture().then(function(){return true},function(){return false})})()`, true);
  if (!ok) toast('Küçük pencere açılamadı (video oynuyor mu?)');
}
async function fullShot() {
  const v = page();
  if (!v) return toast('Açık sayfa yok');
  try { toast('Kaydedildi: ' + await call('screenshot', v.getWebContentsId())); } catch (e) { toast(errorText(e)); }
}
function darkSite() {
  const host = hostOf(current.url);
  if (!S.dark) { set('dark', true); set('darkOff', S.darkOff.filter((x) => x !== host)); }
  else set('darkOff', S.darkOff.includes(host) ? S.darkOff.filter((x) => x !== host) : [...S.darkOff, host]);
  ACTIONS.reload();
}
function gesture({ id, way }) {
  if (!current.view || !current.ready || current.view.getWebContentsId() !== id) return;
  if (way === 'left') ACTIONS.back(); else if (way === 'right') ACTIONS.forward(); else if (way === 'up') newTab(); else close(current);
}
const trusted = new Set();
async function guard(url, open) {
  const host = hostOf(url);
  const reason = trusted.has(host) ? '' : await call('suspicious', url);
  if (!reason) return open();
  modal('Dikkat: sahte site olabilir', host + ' — ' + reason, [], [['Yine de aç', () => { trusted.add(host); open(); }]]);
}
let armed = 0;
async function panic() {
  if (Date.now() - armed > 3000) { armed = Date.now(); return toast('Her şeyi silmek için 3 saniye içinde bir daha bas'); }
  armed = 0;
  split = null; openPanelSide(null);
  for (const v of sideViews.values()) v.remove();
  sideViews.clear();
  tabs.splice(0).forEach(sleep);
  await call('panic');
  S.history = []; S.closed = []; S.downloads = []; S.tabs = [];
  newTab(); toast('Her şey silindi, kasa kilitlendi');
}

// ---------- Ayarlar ----------
function openFeatures() {
  openPanel('Özellikler',
    toggle('Karanlık mod', 'Tüm sitelerde', 'dark', () => { openFeatures(); current.view?.reload(); }),
    toggle('Fare hareketleri', 'Sağ tuşu basılı sürükle: ← geri, → ileri, ↑ yeni sekme, ↓ kapat', 'gestures', openFeatures),
    toggle('Sekme sesleri', 'Açma ve kapatma sesi', 'sounds', openFeatures),
    toggle('Sahte site uyarısı', 'Adrese bakarak şüpheli siteleri sorar', 'phish', openFeatures),
    toggle('Kenar çubuğu', 'Çalışma alanları ve mesajlaşma', 'sidebar', () => { if (!S.sidebar) openPanelSide(null); else renderSide(); openFeatures(); }));
}
function openChannels() {
  const add = () => modal('YouTube kanalı takip et', '', [{ hint: '@kanaladı ya da kanal adresi' }], [['Takip et', async ([v]) => {
    try { toast('Kanal aranıyor…'); S.channels = await call('ytFollow', v); openChannels(); } catch (e) { toast(errorText(e)); }
  }]]);
  openPanel('YouTube bildirimleri', h('p', {}, 'Forge açıkken 15 dakikada bir bakar; yeni video ya da yayın olunca bildirim gelir.'),
    h('div', { className: 'actions' }, button('Kanal ekle', add, 'btn primary')),
    ...S.channels.map((c) => row(c.name, c.title || 'Henüz video görülmedi', c.last ? () => go(c.last) : null,
      h('button', { title: 'Takibi bırak', onclick: async (e) => { e.stopPropagation(); S.channels = await call('ytDrop', c.id); openChannels(); } }, icon('close')))));
}
async function checkUpdate() {
  try {
    const u = await call('update');
    if (!u.newer) return toast('En güncel sürümdesin (' + version + ')');
    modal('Yeni sürüm: ' + u.latest, 'Kurulum dosyasını indirip çalıştır; ayarların kalır.', [], [['İndir', () => call('downloadUpdate')]]);
  } catch (e) { toast('Güncelleme denetlenemedi'); }
}

// ---------- Telefona gonder ----------
function openDevices() {
  const pair = async (fn) => { try { S.pair = await fn(); openDevices(); } catch (e) { toast(errorText(e)); } };
  if (!S.pair) {
    return openPanel('Cihaza gönder', h('p', {}, 'Telefon ve bilgisayardaki Forge aynı eşleştirme kodunu kullanır. Kodu bir cihazda oluştur, diğerine yaz.'),
      h('div', { className: 'actions' }, button('Diğer cihazın kodunu yaz', () => modal('Eşleştirme kodu', '', [{ hint: '12 karakter' }], [['Tamam', ([v]) => pair(() => call('pairSet', v))]])),
        button('Yeni kod oluştur', () => pair(() => call('pairNew')), 'btn primary')));
  }
  const inbox = h('div', {});
  const send = async () => { try { await call('linkSend', current.url, current.title); toast('Gönderildi'); } catch (e) { toast(errorText(e)); } };
  const receive = async () => {
    try {
      const list = await call('linkReceive');
      inbox.replaceChildren(...(list.length ? list.map((x) => row(x.t, x.u, () => newTab(x.u))) : [h('p', {}, 'Gelen bağlantı yok')]));
    } catch (e) { toast('Alınamadı (internet?)'); }
  };
  openPanel('Cihaza gönder', h('h1', {}, S.pair.replace(/(.{4})(?!$)/g, '$1 ')),
    h('div', { className: 'actions' }, button('Açık sayfayı gönder', send, 'btn primary'), button('Gelenleri getir', receive),
      button('Eşleştirmeyi kaldır', () => pair(() => call('pairSet', '')))),
    h('p', {}, 'Bağlantılar şifrelenip ntfy.sh sunucusundan geçer ve orada birkaç saat bekler. Kodu başkasıyla paylaşma.'), inbox);
}

// ---------- Mini oyun ----------
function openGame(offline) {
  const c = h('canvas', { width: 700, height: 240, tabIndex: 0, className: 'game' });
  openPanel(offline ? 'İnternet yok' : 'Mini oyun', h('p', {}, 'Boşluk ya da tıkla: zıpla. Kor taşlarına çarpma.'), c);
  const g = c.getContext('2d');
  let y = 0, v = 0, rocks = [], score = 0, over = false, last = 0;
  const jump = () => { if (over) { rocks = []; score = 0; over = false; } else if (y === 0) { v = 11; beep(880); } };
  c.onkeydown = (e) => { if (e.code === 'Space' || e.code === 'ArrowUp') { e.preventDefault(); jump(); } };
  c.onmousedown = jump;
  const step = (now) => {
    if (!c.isConnected) return;
    const k = Math.min(3, (now - (last || now)) / 16.7); last = now;
    if (!over) {
      score += k / 6; v -= 0.55 * k; y = Math.max(0, y + v * k);
      const speed = 5 + score / 120;
      rocks.forEach((r) => { r.x -= speed * k; });
      rocks = rocks.filter((r) => r.x > -40);
      if (!rocks.length || rocks[rocks.length - 1].x < 420 - Math.random() * 300) rocks.push({ x: 720 + Math.random() * 160, s: 18 + Math.random() * 22 });
      over = rocks.some((r) => r.x < 92 && r.x + r.s > 62 && y < r.s - 4);
    }
    g.fillStyle = '#0b0b0f'; g.fillRect(0, 0, 700, 240);
    g.fillStyle = '#34343f'; g.fillRect(0, 200, 700, 2);
    g.fillStyle = getComputedStyle(document.documentElement).getPropertyValue('--accent');
    g.fillRect(60, 168 - y, 32, 32);
    g.fillStyle = '#8a3b12';
    for (const r of rocks) g.fillRect(r.x, 200 - r.s, r.s, r.s);
    g.fillStyle = '#f2f2f4'; g.font = '16px sans-serif';
    g.fillText('Skor ' + Math.floor(score), 600, 28);
    if (over) g.fillText('Yandın! Tekrar için tıkla', 260, 100);
    requestAnimationFrame(step);
  };
  requestAnimationFrame(step); c.focus();
}
