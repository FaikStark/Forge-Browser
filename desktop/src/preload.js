'use strict';
const { contextBridge, ipcRenderer } = require('electron');
contextBridge.exposeInMainWorld('forge', {
  call: (name, ...args) => ipcRenderer.invoke('forge', name, ...args),
  on: (fn) => ipcRenderer.on('forge-event', (_e, type, data) => fn(type, data)),
});
