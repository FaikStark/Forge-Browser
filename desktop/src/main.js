'use strict';
const { app, BrowserWindow, ipcMain, session, shell, dialog, clipboard, Menu, net } = require('electron');
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { execFile } = require('node:child_process');
const L = require('./lib');

const appDir = path.dirname(process.execPath);
const portable = fs.existsSync(path.join(appDir, 'portable.flag'));
const smoke = process.argv.find((a) => a.startsWith('--smoke='));
if (portable) app.setPath('userData', path.join(appDir, 'data'));
if (smoke) app.setPath('userData', fs.mkdtempSync(path.join(require('node:os').tmpdir(), 'forge-smoke-')));

let win, state, vault = null;
const DEFAULTS = {
  engine: 'https://www.google.com/search?q=%s', engines: [], bookmarks: [], history: [], closed: [], tabs: [], downloads: [],
  adblock: true, allowed: [], cookies3: false, httpsOnly: false, shortcuts: true, news: true, aiButton: true,
  noimages: false, bottomBar: false, accent: 0, tiles: [], wallpaper: 0, dim: 30, exts: [], dev: false, sidebar: true, panels: null,
  spaces: ['Genel', 'Okul', 'Oyun', 'İş'], space: 'Genel', ramLimit: 0, cpuRate: 1, netKbps: 0, dark: false, darkOff: [], gestures: true, sounds: false, phish: true, channels: [], pair: '', limit: 8, total: 0, feed: 'https://www.trthaber.com/sondakika_articles.rss',
};
const file = (n) => path.join(app.getPath('userData'), n);
function load() {
  try { state = { ...DEFAULTS, ...JSON.parse(fs.readFileSync(file('forge.json'), 'utf8')) }; }
  catch { state = { ...DEFAULTS }; }
}
let timer;
function flush() {
  clearTimeout(timer);
  fs.mkdirSync(app.getPath('userData'), { recursive: true });
  fs.writeFileSync(file('forge.tmp'), JSON.stringify(state));
  fs.renameSync(file('forge.tmp'), file('forge.json'));
}
const save = () => { clearTimeout(timer); timer = setTimeout(flush, 400); };
const send = (type, data) => { if (win && !win.isDestroyed()) win.webContents.send('forge-event', type, data); };
const host = (u) => { try { return new URL(u.includes('://') ? u : 'https://' + u).hostname.replace(/^www\./, ''); } catch { return ''; } };
const isWeb = (u) => /^https?:\/\//i.test(u);

const X = require('./extras')({ getState: () => state, save, send, getWin: () => win, file, portable, lockVault: () => { vault = null; } });
// WhatsApp gibi siteler "Electron" gorunen tarayiciyi reddediyor.
app.userAgentFallback = app.userAgentFallback.replace(/\s(?:Electron|forge-browser|ForgeBrowser|Forge ?Browser)\/\S+/gi, '');

const sessions = new WeakSet();
function prepare(ses) {
  if (sessions.has(ses)) return;
  sessions.add(ses);
  X.limitNet(ses);
  ses.webRequest.onBeforeRequest((d, cb) => {
    if (d.resourceType === 'mainFrame') return cb({});
    if (state.noimages && d.resourceType === 'image') return cb({ cancel: true });
    const page = d.webContents ? host(d.webContents.getURL()) : '';
    if (state.adblock && !state.allowed.includes(page) && L.blocked(host(d.url))) {
      state.total++; save();
      send('blocked', d.webContentsId);
      return cb({ cancel: true });
    }
    cb({});
  });
  // Ucuncu taraf cerezleri
  ses.webRequest.onBeforeSendHeaders((d, cb) => {
    const h = d.requestHeaders;
    const page = d.webContents ? host(d.webContents.getURL()) : '';
    if (!state.cookies3 && d.resourceType !== 'mainFrame' && page && !sameSite(page, host(d.url))) delete h.Cookie;
    cb({ requestHeaders: h });
  });
  const ask = new Set(['media', 'geolocation', 'notifications']);
  ses.setPermissionRequestHandler((wc, perm, cb, details) => {
    if (perm === 'fullscreen' || perm === 'clipboard-sanitized-write') return cb(true);
    if (!ask.has(perm)) return cb(false);
    const names = { media: 'kamera/mikrofon', geolocation: 'konum', notifications: 'bildirim' };
    dialog.showMessageBox(win, { type: 'question', buttons: ['Engelle', 'İzin ver'], defaultId: 0, cancelId: 0,
      message: `${host(details.requestingUrl || wc.getURL())} ${names[perm]} izni istiyor` }).then((r) => cb(r.response === 1));
  });
  ses.setPermissionCheckHandler((_wc, perm) => perm === 'fullscreen' || perm === 'clipboard-sanitized-write');
  ses.on('will-download', (_e, item) => {
    const dir = portable ? file('Indirilenler') : app.getPath('downloads');
    fs.mkdirSync(dir, { recursive: true });
    const ext = path.extname(item.getFilename()), base = path.basename(item.getFilename(), ext);
    let target = path.join(dir, base + ext);
    for (let i = 1; fs.existsSync(target); i++) target = path.join(dir, `${base} (${i})${ext}`);
    item.setSavePath(target);
    send('toast', 'İndirme başladı: ' + path.basename(target));
    item.once('done', (_ev, result) => {
      if (result === 'completed') { state.downloads.unshift({ t: path.basename(target), u: target }); state.downloads.length = Math.min(state.downloads.length, 100); save(); }
      send('toast', result === 'completed' ? 'İndirildi: ' + path.basename(target) : 'İndirme başarısız');
    });
  });
}
// Kabaca ayni site kontrolu (son iki ya da ".com.tr" gibi son uc etiket).
function sameSite(a, b) {
  const root = (h) => { const p = h.split('.'); return p.slice(p.length > 2 && p[p.length - 2].length <= 3 ? -3 : -2).join('.'); };
  return root(a) === root(b);
}

const SHORTCUTS = { t: 'newTab', w: 'closeTab', l: 'address', r: 'reload', f: 'find', d: 'bookmark', h: 'history', j: 'downloads', p: 'print', '+': 'zoomIn', '=': 'zoomIn', '-': 'zoomOut', 0: 'zoomReset', tab: 'nextTab' };
function shortcut(e, input) {
  if (input.type !== 'keyDown') return;
  const k = input.key.toLowerCase();
  let action;
  if (input.control && input.shift && k === 'n') action = 'incognito';
  else if (input.control && input.shift && k === 't') action = 'reopen';
  else if (input.control && !input.alt) action = SHORTCUTS[k];
  else if (input.alt && k === 'arrowleft') action = 'back';
  else if (input.alt && k === 'arrowright') action = 'forward';
  else if (k === 'f5') action = 'reload';
  if (input.control && !input.shift && k === 'k') action = 'command';
  else if (input.control && input.shift && k === 'x') action = 'panic';
  else if (input.control && input.shift && k === 's') action = 'shot';
  else if (k === 'escape') action = 'escape';
  if (action) { if (action !== 'escape') e.preventDefault(); send('shortcut', action); }
}

app.on('web-contents-created', (_e, wc) => {
  wc.on('will-attach-webview', (ev, prefs, params) => {
    delete prefs.preload;
    prefs.nodeIntegration = false; prefs.contextIsolation = true; prefs.sandbox = true;
    if (!isWeb(params.src)) ev.preventDefault();
  });
  wc.on('before-input-event', shortcut);
  if (wc.getType() !== 'webview') return;
  prepare(wc.session);
  X.watch(wc);
  wc.setWindowOpenHandler(({ url }) => { if (isWeb(url)) send('open', url); return { action: 'deny' }; });
  const guard = (ev, url) => {
    if (isWeb(url)) {
      if (state.httpsOnly && url.startsWith('http://') && ev.isMainFrame !== false) { ev.preventDefault(); wc.loadURL('https://' + url.slice(7)); }
      return;
    }
    ev.preventDefault();
    if (/^(mailto|tel):/i.test(url)) shell.openExternal(url);
  };
  wc.on('will-navigate', guard);
  wc.on('will-redirect', (ev, url) => { if (!isWeb(url)) ev.preventDefault(); });
});

function drives() {
  if (process.platform !== 'win32') return Promise.resolve([]);
  const cmd = 'Get-CimInstance Win32_LogicalDisk -Filter "DriveType=2" | Select-Object DeviceID,VolumeName,FreeSpace | ConvertTo-Json -Compress';
  return new Promise((done) => execFile('powershell.exe', ['-NoProfile', '-Command', cmd], { windowsHide: true, timeout: 15000 }, (err, out) => {
    try { done(err || !out.trim() ? [] : [].concat(JSON.parse(out)).filter((d) => d.FreeSpace != null)); } catch { done([]); }
  }));
}

function writeVault() { fs.mkdirSync(app.getPath('userData'), { recursive: true }); fs.writeFileSync(file('vault.json'), L.seal(vault.list, vault.key, vault.salt)); }
function putLogin(l) {
  const i = vault.list.findIndex((x) => host(x.url) === host(l.url) && x.user === l.user);
  if (i >= 0) vault.list[i] = l; else vault.list.push(l);
}
const need = () => { if (!vault) throw new Error('Kasa kilitli'); };

const api = {
  ...X.api,
  init: () => ({ state, portable, version: app.getVersion() }),
  set: (key, value) => { if (Object.hasOwn(DEFAULTS, key) && key !== 'total') { state[key] = value; save(); } },
  clearData: async () => {
    state.history = []; state.closed = []; state.downloads = []; save();
    for (const p of ['persist:forge']) { const s = session.fromPartition(p); await s.clearStorageData(); await s.clearCache(); }
  },
  feed: async () => {
    const r = await net.fetch(state.feed, { signal: AbortSignal.timeout(8000) });
    return L.parseFeed((await r.text()).slice(0, 2_000_000));
  },
  openDownload: (p) => { if (state.downloads.some((d) => d.u === p)) shell.showItemInFolder(p); },
  copy: (s) => clipboard.writeText(String(s)),
  defaultBrowser: () => shell.openExternal('ms-settings:defaultapps'),
  vaultState: () => (vault ? 'open' : fs.existsSync(file('vault.json')) ? 'locked' : 'new'),
  vaultUnlock: (password) => {
    if (fs.existsSync(file('vault.json'))) vault = L.open(fs.readFileSync(file('vault.json'), 'utf8'), password);
    else {
      if (String(password).length < 8) throw new Error('Ana parola en az 8 karakter olmalı');
      const salt = crypto.randomBytes(16);
      vault = { list: [], salt, key: L.derive(password, salt) };
      writeVault();
    }
  },
  vaultLock: () => { vault = null; },
  vaultList: () => { need(); return vault.list; },
  vaultSave: (login, index) => { need(); if (index >= 0) vault.list.splice(index, 1); putLogin(login); writeVault(); },
  vaultDelete: (index) => { need(); vault.list.splice(index, 1); writeVault(); },
  vaultFor: (url) => { need(); return url.startsWith('https://') ? vault.list.filter((l) => host(l.url) === host(url)) : []; },
  vaultImport: async () => {
    need();
    const r = await dialog.showOpenDialog(win, { title: 'Chrome/Edge/Firefox şifre CSV dosyası', filters: [{ name: 'CSV', extensions: ['csv'] }], properties: ['openFile'] });
    if (r.canceled) return null;
    const list = L.csvToLogins(fs.readFileSync(r.filePaths[0], 'utf8'));
    if (!list) throw new Error('Bu dosya şifre CSV dosyası değil');
    list.forEach(putLogin); writeVault();
    return list.length;
  },
  vaultExport: async () => {
    need();
    const r = await dialog.showSaveDialog(win, { title: 'Dışa aktar (şifreler açık yazılır)', defaultPath: 'forge-sifreler.csv' });
    if (r.canceled) return false;
    fs.writeFileSync(r.filePath, L.loginsToCsv(vault.list));
    return true;
  },
  importBookmarks: async () => {
    const r = await dialog.showOpenDialog(win, { filters: [{ name: 'Yer imleri (HTML)', extensions: ['html', 'htm'] }], properties: ['openFile'] });
    if (r.canceled) return null;
    const html = fs.readFileSync(r.filePaths[0], 'utf8');
    let n = 0;
    for (const m of html.matchAll(/<A HREF="(https?:\/\/[^"]+)"[^>]*>([^<]*)<\/A>/gi)) {
      if (n < 2000 && !state.bookmarks.some((b) => b.u === m[1])) { state.bookmarks.push({ u: m[1], t: m[2] }); n++; }
    }
    save();
    return { count: n, bookmarks: state.bookmarks };
  },
  usbDrives: drives,
  usbFolder: async () => {
    const r = await dialog.showOpenDialog(win, { title: 'USB belleği ya da klasörü seç', properties: ['openDirectory'] });
    return r.canceled ? null : r.filePaths[0];
  },
  usbInstall: async (root, withSettings) => {
    if (portable) throw new Error('USB kurulumu yalnızca bilgisayardaki programdan yapılır');
    if (!app.isPackaged) throw new Error('Geliştirme kipinde kurulamaz');
    const target = path.join(/^[A-Za-z]:$/.test(root) ? root + '\\' : root, 'ForgeBrowser');
    process.noAsar = true; // app.asar dosya olarak kopyalansin
    try { await L.copyApp(appDir, target, (p) => send('usb', p)); }
    finally { process.noAsar = false; }
    if (withSettings) {
      // Yalnizca ayarlar ve yer imleri; gecmis ve sifreler tasinmaz.
      const keep = { ...state, history: [], closed: [], tabs: [], downloads: [], total: 0 };
      fs.mkdirSync(path.join(target, 'data'), { recursive: true });
      fs.writeFileSync(path.join(target, 'data', 'forge.json'), JSON.stringify(keep));
    }
    return target;
  },
};

const urlFrom = (argv) => argv.slice(1).find(isWeb);

async function create() {
  load();
  Menu.setApplicationMenu(null);
  win = new BrowserWindow({
    width: 1280, height: 820, minWidth: 720, minHeight: 480, backgroundColor: '#000000', icon: path.join(__dirname, '..', 'ui', 'logo.png'),
    titleBarStyle: 'hidden', titleBarOverlay: { color: '#000000', symbolColor: '#f2f2f4', height: 40 },
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, sandbox: true, webviewTag: true },
  });
  win.webContents.setWindowOpenHandler(() => ({ action: 'deny' }));
  win.webContents.on('will-navigate', (e) => e.preventDefault());
  await win.loadFile(path.join(__dirname, '..', 'ui', 'index.html'));
  const first = urlFrom(process.argv);
  if (first) send('open', first);
  if (smoke) runSmoke(smoke.slice(8));
}

// Otomatik acilis testi: arayuz ekran goruntuleri alir.
async function runSmoke(dir) {
  const wait = (ms) => new Promise((r) => setTimeout(r, ms));
  const errors = [];
  win.webContents.on('console-message', (e) => { if (e.level === 'error') errors.push(e.message); });
  fs.mkdirSync(dir, { recursive: true });
  const shot = async (n) => { await wait(1500); fs.writeFileSync(path.join(dir, n + '.png'), (await win.webContents.capturePage()).toPNG()); };
  const js = (c) => win.webContents.executeJavaScript(c);
  try {
    await wait(2500); await shot('1-yeni-sekme');
    await js("document.getElementById('menuBtn').click()"); await shot('2-menu');
    await js("closeMenu(); openSettings()"); await shot('3-ayarlar');
    await js("openUsb()"); await shot('4-usb');
    await js("closePanel(); go('https://example.com')"); await wait(3000); await shot('5-sayfa');
    await js('openTabs()'); await shot('6-sekmeler');
    // Yeni ozellikler: gercek sayfada eklenti, bolunmus ekran, ekran goruntusu
    await js("closePanel(); set('exts', [{ name: 'Test', match: 'example.com', js: \"document.title='EKLENTI-OK'\", css: 'body{background:#ffd9b3!important}', on: true }]); ACTIONS.reload()");
    await wait(3000);
    const title = await js('current.title');
    if (title !== 'EKLENTI-OK') throw new Error('eklenti calismadi: ' + title);
    await js("newTab('https://example.org'); splitWith(tabs[0])"); await wait(3000); await shot('7-bolunmus');
    await js('openGx()'); await shot('8-gx');
    await js('closePanel(); openCommand()'); await shot('9-komut');
    await js('closeCommand(); openExtensions()'); await shot('10-eklentiler');
    await js("closePanel(); split=null; openPanelSide(S.panels ? S.panels[0] : PANELS[0])"); await wait(2000); await shot('11-kenar');
    const saved = await js('call("screenshot", current.view.getWebContentsId())');
    errors.push(...(saved ? [] : ['ekran goruntusu alinamadi']));
    await js("openPanelSide(null); openGame()"); await shot('12-oyun');
    fs.writeFileSync(path.join(dir, 'errors.txt'), errors.join('\n'));
    // Arayuzde kod hatasi varsa surum yayinlanmasin
    const bad = errors.filter((x) => /(Reference|Type|Syntax|Range)Error/.test(x));
    if (bad.length) console.log('ARAYUZ HATASI: ' + bad.join(' | '));
    app.exit(bad.length ? 1 : 0);
  } catch (e) { fs.writeFileSync(path.join(dir, 'errors.txt'), String(e && e.stack)); app.exit(1); }
}

if (!smoke && !app.requestSingleInstanceLock()) app.quit();
else {
  app.on('second-instance', (_e, argv) => {
    if (!win) return;
    if (win.isMinimized()) win.restore();
    win.focus();
    const u = urlFrom(argv);
    if (u) send('open', u);
  });
  ipcMain.handle('forge', (e, name, ...args) => {
    if (e.sender !== win.webContents || !Object.hasOwn(api, name)) throw new Error('izin yok');
    return api[name](...args);
  });
  app.whenReady().then(create);
  app.on('before-quit', () => { if (state) flush(); });
  app.on('window-all-closed', () => app.quit());
}
