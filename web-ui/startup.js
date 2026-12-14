(function () {
  'use strict';
  var shell = document.getElementById('shell');
  var platformSettings, liveFilter = null;
  var started = false, port, apiClient, realData, sequence = 5000000000, pending = {};
  window.fervoRefreshLanguage = function () {
    return platformSettings.read().catch(function () { /* Keep the last confirmed language while unavailable. */ });
  };
  function call(op, args) {
    return new Promise(function (resolve, reject) {
      if (!port) { reject(new Error('NO_HOST')); return; }
      var id = String(++sequence);
      var message = JSON.stringify({v: 1, id: id, op: op, args: args || {}});
      if (message.length > 8192) { reject(new Error('TOO_LARGE')); return; }
      var timer = setTimeout(function () {
        if (pending[id]) pending[id]({error: 'TIMEOUT'});
      }, /^source\.(add|update|retry|refresh)$/.test(op) ? 120000 : 15000);
      pending[id] = function (r) {
        clearTimeout(timer);
        delete pending[id];
        if (r.error) reject(new Error(r.error)); else resolve(r.value);
      };
      try { port.postMessage(message); }
      catch (error) { pending[id]({error: 'UNAVAILABLE'}); }
    });
  }
  function setChannels(rows) {
    rows.forEach(function (row) { row.programmes = []; row.tone = 'gold'; });
    var data = window.FervoData;
    var favorites = data.favorites || (data.favorites = {});
    Object.keys(favorites).forEach(function (key) { delete favorites[key]; });
    rows.forEach(function (row) { if (row.favorite) favorites['channels:' + row.id] = true; });
    data.catalogs.channels = rows;
    data.catalogAvailable = true;
  }
  function invalidateCatalog() {
    var data = window.FervoData;
    if (data.live) {
      if (liveFilter === null) liveFilter = data.live.currentFilter === 'favorites' ? 'favorites' : 'all';
      data.live.invalidate();
    }
    setChannels([]);
    window.FervoData.catalogAvailable = false;
  }
  function reloadCatalog() {
    var data = window.FervoData;
    // Discard reads started while the source command was pending.
    if (data.live) data.live.invalidate();
    var loading = data.live ? data.live.load('all').then(function () {
      if (liveFilter === 'favorites') return data.live.load('favorites');
    }).then(function () { return data.catalogs.channels; }) : call('catalog.channels');
    return loading.then(setChannels).then(function () { liveFilter = null; }).catch(function (error) {
      invalidateCatalog();
      throw error;
    });
  }
  window.fervoSources = window.FervoSources.create(call, reloadCatalog, invalidateCatalog);
  function launch(data) {
    if (started) return;
    started = true;
    if (data) window.FervoData = data;
    shell.hidden = false;
    var script = document.createElement('script');
    script.src = 'app.js';
    document.body.appendChild(script);
  }
  shell.hidden = true;
  var timeout = setTimeout(function () { launch(realData); }, 8000);
  function prepareData() {
    if (!realData) {
      realData = {};
      Object.keys(window.FervoData).forEach(function (key) { realData[key] = window.FervoData[key]; });
      realData.connected = true;
      realData.settings = platformSettings;
      window.FervoGuide.create(realData, apiClient);
      realData.catalogs = {channels: [], movies: [], series: []};
      realData.home = {feature: null, picks: []};
      realData.item = function (kind, id) { return realData.catalogs[kind].filter(function (row) { return row.id === id; })[0]; };
      window.FervoLive.create(realData, apiClient);
    }
    if (window.FervoLibrary && !realData.library) window.FervoLibrary.create(realData, apiClient);
    if (window.FervoDiscovery && !realData.discovery) window.FervoDiscovery.create(realData, apiClient);
    window.FervoData = realData;
  }
  function connect(connection) {
    if (port) return;
    port = connection;
    port.onmessage = function (event) {
      var r;
      try { r = JSON.parse(event.data); } catch (error) { return; }
      if (!r || r.v !== 1) return;
      apiClient.receive(r);
      var finish = pending[r.id];
      if (finish) finish(r);
    };
    port.postMessage('fervo-design-ready-v1');
    platformSettings.read().catch(function () {}).then(function () {
      return window.fervoSources.read();
    }).then(function () { return realData.live.load('all'); }).catch(function () {
      invalidateCatalog();
    }).then(function () { clearTimeout(timeout); launch(realData); });
  }
  window.addEventListener('message', function (event) {
    if (event.data !== 'fervo-design-v1' || event.ports.length !== 1) return;
    connect(event.ports[0]);
  });
  window.fervoConnectNative = function (documentId) {
    if (!window.FervoNative || port) return;
    var connection = {
      postMessage: function (raw) { window.FervoNative.postMessage(JSON.stringify({document: documentId, data: raw})); }
    };
    window.FervoNative.onmessage = function (event) { if (connection.onmessage) connection.onmessage(event); };
    connect(connection);
  };
  apiClient = window.FervoApi.create(function (raw) {
    if (!port) throw new Error('NO_HOST');
    port.postMessage(raw);
  });
  platformSettings = window.FervoSettings.create(apiClient);
  prepareData();
  realData.catalogAvailable = false;
}());
