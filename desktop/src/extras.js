'use strict';
// GX sinirlari, eklentiler, duvar kagidi, ekran goruntusu, YouTube takibi, guncelleme.
const { app, session, webContents, dialog, net, shell, Notification } = require('electron');
const fs = require('node:fs');
const path = require('node:path');
const L = require('./lib');

module.exports = ({ getState, save, send, getWin, file, portable, lockVault }) => {
  const S = () => getState();
  const views = () => webContents.getAllWebContents().filter((w) => w.getType() === 'webview' && !w.isDestroyed());
  const privateSes = () => session.fromPartition('gizli');
  const attach = (wc) => { if (!wc.debugger.isAttached()) wc.debugger.attach('1.3'); };

  async function throttle(wc) {
    const rate = Number(S().cpuRate) || 1;
    if (rate === 1 && !wc.debugger.isAttached()) return;
    try { attach(wc); await wc.debugger.sendCommand('Emulation.setCPUThrottlingRate', { rate }); } catch { /* gelistirici araclari acik */ }
  }
  function limitNet(ses) {
    const bytes = (Number(S().netKbps) || 0) * 125;
    if (bytes) ses.enableNetworkEmulation({ downloadThroughput: bytes, uploadThroughput: bytes });
    else ses.disableNetworkEmulation();
  }

  async function runExtensions(wc) {
    if (wc.session === privateSes()) return;
    const url = wc.getURL();
    for (const [i, x] of S().exts.entries()) {
      if (!x.on || !String(x.match).split(/[\n,]+/).some((p) => L.matches(p, url))) continue;
      try {
        if (x.css) await wc.insertCSS(x.css);
        if (x.js) {
          // Ayri dunya: sayfanin betikleri eklentiye karisamaz, DOM ortaktir.
          const code = `(()=>{try{\n${x.js}\n;return ''}catch(e){return String(e)}})()`;
          const error = await wc.executeJavaScriptInIsolatedWorld(1000 + i, [{ code }]);
          if (error) send('toast', `${x.name}: ${error}`);
        }
      } catch (e) { send('toast', `${x.name}: kod çalışmadı (yazım hatası olabilir)`); }
    }
  }

  const DARK = 'html{filter:invert(.9) hue-rotate(180deg)!important;background:#fff!important}'
    + 'img,video,picture,canvas,iframe,svg image{filter:invert(1) hue-rotate(180deg)!important}';

  function watch(wc) {
    throttle(wc);
    wc.on('dom-ready', () => {
      const host = (() => { try { return new URL(wc.getURL()).hostname.replace(/^www\./, ''); } catch { return ''; } })();
      if (S().dark && !S().darkOff.includes(host)) wc.insertCSS(DARK).catch(() => {});
      throttle(wc);
      runExtensions(wc);
    });
    // Sag tus basili surukleme hareketleri
    let start = null;
    wc.on('input-event', (_e, ev) => {
      if (!S().gestures) return;
      if (ev.type === 'mouseDown' && ev.button === 'right') start = { x: ev.x, y: ev.y };
      else if (ev.type === 'mouseUp' && ev.button === 'right' && start) {
        const dx = ev.x - start.x, dy = ev.y - start.y;
        start = null;
        if (Math.max(Math.abs(dx), Math.abs(dy)) < 80) return;
        send('gesture', { id: wc.id, way: Math.abs(dx) > Math.abs(dy) ? (dx < 0 ? 'left' : 'right') : (dy < 0 ? 'up' : 'down') });
      }
    });
  }

  function stats() {
    let ram = 0, cpu = 0;
    for (const m of app.getAppMetrics()) { ram += m.memory.workingSetSize; cpu += m.cpu.percentCPUUsage; }
    return { ram: Math.round(ram / 1024), cpu: Math.round(cpu) };
  }
  setInterval(() => { const max = Number(S()?.ramLimit) || 0; if (max && stats().ram > max) send('ramover'); }, 5000).unref();

  const downloads = () => { const d = portable ? file('Indirilenler') : app.getPath('downloads'); fs.mkdirSync(d, { recursive: true }); return d; };
  const view = (id) => views().find((w) => w.id === id);

  const wallFile = () => ['png', 'jpg', 'jpeg', 'webp', 'gif'].map((e) => file('wallpaper.' + e)).find((f) => fs.existsSync(f));
  const wallData = () => {
    const f = wallFile();
    if (!f) return '';
    const type = path.extname(f).slice(1).replace('jpg', 'jpeg');
    return `data:image/${type};base64,` + fs.readFileSync(f).toString('base64');
  };

  async function text(url) {
    const r = await net.fetch(url, { signal: AbortSignal.timeout(10000), headers: { cookie: 'CONSENT=YES+1; SOCS=CAI' } });
    if (!r.ok) throw new Error('Bağlanılamadı (' + r.status + ')');
    return (await r.text()).slice(0, 3_000_000);
  }
  async function checkChannels(quiet) {
    for (const c of S().channels) {
      try {
        const [first] = L.parseFeed(await text('https://www.youtube.com/feeds/videos.xml?channel_id=' + c.id));
        if (!first || first.link === c.last) continue;
        const known = c.last;
        c.last = first.link; c.title = first.title; save();
        if (known && !quiet && Notification.isSupported()) {
          const n = new Notification({ title: c.name + ' yeni video / yayın', body: first.title });
          n.on('click', () => { getWin()?.focus(); send('open', first.link); });
          n.show();
        }
      } catch { /* internet yok */ }
    }
  }
  setTimeout(() => checkChannels(false), 15000).unref();
  setInterval(() => checkChannels(false), 15 * 60000).unref();

  const api = {
    stats,
    gx: (key, value) => {
      if (!['cpuRate', 'netKbps', 'ramLimit'].includes(key)) return;
      S()[key] = Number(value) || (key === 'cpuRate' ? 1 : 0); save();
      if (key === 'cpuRate') views().forEach(throttle);
      if (key === 'netKbps') ['persist:forge', 'gizli'].forEach((p) => limitNet(session.fromPartition(p)));
    },
    suspicious: (url) => (S().phish ? L.suspicious(url) : ''),
    pickWallpaper: async () => {
      const r = await dialog.showOpenDialog(getWin(), { title: 'Arka plan resmi seç', filters: [{ name: 'Resim', extensions: ['png', 'jpg', 'jpeg', 'webp', 'gif'] }], properties: ['openFile'] });
      if (r.canceled) return null;
      const src = r.filePaths[0];
      if (fs.statSync(src).size > 12e6) throw new Error('Resim 12 MB’den küçük olmalı');
      for (let f; (f = wallFile());) fs.unlinkSync(f);
      fs.mkdirSync(app.getPath('userData'), { recursive: true });
      fs.copyFileSync(src, file('wallpaper' + path.extname(src).toLowerCase()));
      return wallData();
    },
    wallpaper: wallData,
    screenshot: async (id) => {
      const wc = view(id);
      if (!wc) throw new Error('Açık sayfa yok');
      attach(wc);
      const { cssContentSize: c } = await wc.debugger.sendCommand('Page.getLayoutMetrics');
      const { data } = await wc.debugger.sendCommand('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true,
        clip: { x: 0, y: 0, width: Math.ceil(c.width), height: Math.min(Math.ceil(c.height), 16000), scale: 1 } });
      const target = path.join(downloads(), `Forge-ekran-${Date.now()}.png`);
      fs.writeFileSync(target, Buffer.from(data, 'base64'));
      S().downloads.unshift({ t: path.basename(target), u: target }); save();
      return path.basename(target);
    },
    extExport: async (x) => {
      const r = await dialog.showSaveDialog(getWin(), { defaultPath: String(x.name).replace(/[^\p{L}\p{N} _-]/gu, '') + '.forge.json' });
      if (r.canceled) return false;
      fs.writeFileSync(r.filePath, JSON.stringify({ forge: 1, name: x.name, match: x.match, js: x.js, css: x.css }, null, 2));
      return true;
    },
    extImport: async () => {
      const r = await dialog.showOpenDialog(getWin(), { filters: [{ name: 'Forge eklentisi', extensions: ['json'] }], properties: ['openFile'] });
      if (r.canceled) return null;
      if (fs.statSync(r.filePaths[0]).size > 1e6) throw new Error('Dosya çok büyük');
      const x = JSON.parse(fs.readFileSync(r.filePaths[0], 'utf8'));
      if (x.forge !== 1 || typeof x.name !== 'string') throw new Error('Bu bir Forge eklentisi değil');
      // Ice aktarilan eklenti kapali gelir; kullanici kodu gorup acar.
      return { name: x.name.slice(0, 60), match: String(x.match || ''), js: String(x.js || ''), css: String(x.css || ''), on: false };
    },
    panic: async () => {
      const s = S();
      s.history = []; s.closed = []; s.downloads = []; s.tabs = []; lockVault(); save();
      for (const p of ['persist:forge', 'gizli']) { const ses = session.fromPartition(p); await ses.clearStorageData(); await ses.clearCache(); }
    },
    ytFollow: async (input) => {
      let s = String(input).trim();
      if (s.startsWith('@')) s = 'https://www.youtube.com/' + s;
      let id = (s.match(/(UC[\w-]{22})/) || [])[1], name = '';
      if (!id) {
        if (!/^https:\/\/(www\.)?youtube\.com\//.test(s)) throw new Error('YouTube kanal adresi ya da @adı yaz');
        const page = await text(s);
        id = (page.match(/"(?:externalId|channelId)":"(UC[\w-]{22})"/) || [])[1];
        name = (page.match(/<meta property="og:title" content="([^"]+)"/) || [])[1] || '';
      }
      if (!id) throw new Error('Kanal bulunamadı');
      if (!S().channels.some((c) => c.id === id)) S().channels.push({ id, name: name || String(input).trim().slice(0, 40), last: '', title: '' });
      save(); await checkChannels(true);
      return S().channels;
    },
    pairNew: () => { S().pair = L.newCode(); save(); return S().pair; },
    pairSet: (value) => { const c = value === '' ? '' : L.cleanCode(value); if (value !== '' && !c) throw new Error('Kod 12 karakter olmalı'); S().pair = c; save(); return c; },
    linkSend: async (u, t) => {
      const code = S().pair;
      if (!code || !/^https?:\/\//i.test(u)) throw new Error('Önce bir sayfa aç');
      const r = await net.fetch(`https://ntfy.sh/${L.topic(code)}?firebase=no`, { method: 'POST', body: L.sealLink(code, JSON.stringify({ from: 'pc', u, t: String(t).slice(0, 200) })), signal: AbortSignal.timeout(10000) });
      if (!r.ok) throw new Error('Gönderilemedi (' + r.status + ')');
    },
    linkReceive: async () => {
      const code = S().pair;
      if (!code) return [];
      const out = [];
      for (const line of (await text(`https://ntfy.sh/${L.topic(code)}/json?poll=1`)).split('\n')) {
        try {
          const m = JSON.parse(line);
          if (m.event !== 'message') continue;
          const o = JSON.parse(L.openLink(code, m.message));
          if (o.from !== 'pc' && /^https?:\/\//i.test(o.u)) out.unshift({ u: o.u, t: String(o.t || o.u) });
        } catch { /* baska kodla yazilmis ya da bozuk */ }
      }
      return out;
    },
    ytDrop: (id) => { S().channels = S().channels.filter((c) => c.id !== id); save(); return S().channels; },
    update: async () => {
      const r = JSON.parse(await text('https://api.github.com/repos/FaikStark/Forge-Browser/releases/tags/windows'));
      const latest = (String(r.name).match(/\d+\.\d+\.\d+/) || [])[0];
      return { latest: latest || '', newer: !!latest && L.newer(latest, app.getVersion()) };
    },
    downloadUpdate: () => shell.openExternal('https://github.com/FaikStark/Forge-Browser/releases/download/windows/ForgeBrowser-Kurulum.exe'),
  };
  return { api, watch, limitNet };
};
