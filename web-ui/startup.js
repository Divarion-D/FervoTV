(function () {
  'use strict';
  var i18n = window.FervoI18n;
  var shell = document.getElementById('shell');
  var setup = document.getElementById('setup');
  var form = document.getElementById('playlist-form');
  var url = document.getElementById('playlist-url');
  var status = document.getElementById('setup-status');
  var submit = document.getElementById('import-playlist');
  var type = document.getElementById('startup-type');
  var user = document.getElementById('startup-user');
  var password = document.getElementById('startup-password');
  var language = document.getElementById('startup-language'), platformSettings;
  window.fervoRefreshLanguage = function () {
    if (platformSettings) return platformSettings.read().then(function () {
      language.value = i18n.selection();
    }).catch(function () { /* Keep the last confirmed language while unavailable. */ });
  };
  i18n.languages().forEach(function (item) {
    var option = document.createElement('option'); option.value = item[0]; option.textContent = item[1];
    if (!item[0]) option.setAttribute('data-i18n', 'system_language');
    language.appendChild(option);
  });
  language.value = i18n.selection();
  language.onchange = function () {
    var previous = i18n.selection(), focused = document.activeElement === language;
    language.disabled = true;
    platformSettings.write({language: language.value}).catch(function () {
      language.value = previous;
      i18n.text(status, 'could_not_save_the_setting_try_again');
    }).then(function () {
      language.disabled = false;
      if (focused && document.activeElement === document.body) language.focus();
    });
  };
  var pendingSourceId, liveFilter = null;
  var retry = false, checking = false, started = false, port, apiClient, realData, sequence = 5000000000, pending = {};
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
    setup.hidden = true;
    shell.hidden = false;
    var script = document.createElement('script');
    script.src = 'app.js';
    document.body.appendChild(script);
  }
  shell.hidden = true;
  setup.hidden = false;
  submit.disabled = true;
  language.disabled = true;
  i18n.text(status, "connecting_to_the_app");
  document.getElementById('source-file').onclick = function () { call('settings.action', {action: 'source-file'}).catch(function () { i18n.text(status, 'action_unavailable'); }); };
  type.onchange = function () { document.getElementById('startup-account').hidden = type.value !== 'XTREAM'; };
  var timeout = setTimeout(function () {
    checking = true; submit.disabled = false; url.required = false; submit.formNoValidate = true;
    i18n.text(submit, "retry_reading");
    i18n.text(status, "could_not_read_the_state_or_catalog_press_retry_reading");
  }, 8000);
  function loadLive() {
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
    return realData.live.load('all').then(function () { launch(realData); });
  }
  function showForm(state) {
    if (started) return;
    if (state.loading) {
      i18n.text(status, "playlist_is_still_loading");
      setTimeout(readState, 1000);
      return;
    }
    retry = state.pending;
    pendingSourceId = state.pendingSourceId;
    if (state.cached || (state.configured && !retry)) return window.fervoSources.read().then(loadLive);
    checking = false;
    url.required = !retry;
    submit.formNoValidate = false;
    submit.disabled = false;
    i18n.text(submit, retry ? "retry_loading" : "load_playlist");
    i18n.text(status, retry ? "import_is_incomplete_leave_the_address_empty_to_retry_enter_a_new_m3u_address_to_replace_it" : "");
    (retry ? submit : url).focus();
  }
  function readState(failed) {
    if (started) return;
    checking = true;
    url.required = false;
    submit.formNoValidate = true;
    submit.disabled = true;
    i18n.text(submit, "retry_reading");
    var stateRead = call('source.state');
    var languageRead = language.disabled && platformSettings ? platformSettings.read().then(function () {
      language.value = i18n.selection();
      language.disabled = false;
    }) : Promise.resolve();
    return Promise.all([stateRead, languageRead]).then(function (results) {
      var state = results[0];
      var result = showForm(state);
      if (failed && !state.loading && !state.configured) {
        i18n.text(status, "could_not_load_the_playlist_check_the_address_and_connection");
      }
      return result;
    }).catch(function () {
      submit.disabled = false;
      i18n.text(status, "could_not_read_the_state_or_catalog_press_retry_reading");
    });
  }
  function connect(connection) {
    if (port) return;
    clearTimeout(timeout);
    port = connection;
    apiClient = window.FervoApi.create(function (raw) { port.postMessage(raw); });
    port.onmessage = function (event) {
      var r;
      try { r = JSON.parse(event.data); } catch (error) { return; }
      if (!r || r.v !== 1) return;
      apiClient.receive(r);
      var finish = pending[r.id];
      if (finish) finish(r);
    };
    port.postMessage('fervo-design-ready-v1');
    platformSettings = window.FervoSettings.create(apiClient);
    readState();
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
  form.onsubmit = function (event) {
    event.preventDefault();
    if (submit.disabled) return;
    if (checking) { readState(); return; }
    var address = url.value.trim();
    if (address.length > 4096) {
      i18n.text(status, "the_playlist_address_must_not_exceed_4096_characters");
      url.focus();
      return;
    }
    submit.disabled = true;
    i18n.text(status, "loading_playlist");
    var args = retry && !address ? (pendingSourceId ? {sourceId: pendingSourceId} : {}) :
      {startup: true, connection: type.value === 'XTREAM' ?
        {type: 'XTREAM', server: address, user: user.value, pass: password.value} : {type: 'M3U', url: address}};
    call(retry && !address ? 'source.retry' : 'source.add', args).then(function () {
      url.value = user.value = password.value = '';
      return window.fervoSources.read();
    }).then(loadLive).catch(function () { readState(true); });
  };
}());
