(function () {
  'use strict';
  var host = /[?&]host=android(?:&|$)/.test(location.search);
  var shell = document.getElementById('shell');
  var setup = document.getElementById('setup');
  var form = document.getElementById('playlist-form');
  var url = document.getElementById('playlist-url');
  var status = document.getElementById('setup-status');
  var submit = document.getElementById('import-playlist');
  var retry = false, checking = false, started = false, port, apiClient, realData, sequence = 5000000000, pending = {};
  function call(op, args) {
    return new Promise(function (resolve, reject) {
      if (!port) { reject(new Error('NO_HOST')); return; }
      var id = String(++sequence);
      var message = JSON.stringify({v: 1, id: id, op: op, args: args || {}});
      if (message.length > 8192) { reject(new Error('TOO_LARGE')); return; }
      var timer = setTimeout(function () {
        pending[id]({error: 'TIMEOUT'});
      }, op === 'source.add' || op === 'source.retry' ? 120000 : 15000);
      pending[id] = function (r) {
        clearTimeout(timer);
        delete pending[id];
        if (r.error) reject(new Error(r.error)); else resolve(r.value);
      };
      try { port.postMessage(message); }
      catch (error) { pending[id]({error: 'UNAVAILABLE'}); }
    });
  }
  function invalidateCatalog() {
    if (realData) realData.live.invalidate();
  }
  function reloadCatalog() {
    invalidateCatalog();
    return loadLive();
  }
  if (window.FervoSources) window.fervoSources = window.FervoSources.create(call, reloadCatalog, invalidateCatalog);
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
  if (!host) { launch(); return; }
  shell.hidden = true;
  setup.hidden = false;
  submit.disabled = true;
  status.textContent = 'Подключение к приложению…';
  window.fervoClassic = function () { return call('app.classic'); };
  document.getElementById('demo-mode').onclick = function () { launch(); };
  document.getElementById('classic-mode').onclick = window.fervoClassic;
  var timeout = setTimeout(function () { status.textContent = 'Нет связи с приложением. Доступен просмотр демо.'; }, 8000);
  function loadLive() {
    if (!realData) {
      realData = {};
      Object.keys(window.FervoData).forEach(function (key) { realData[key] = window.FervoData[key]; });
      realData.connected = true;
      realData.catalogs = {channels: [], movies: [], series: []};
      realData.home = {feature: null, picks: []};
      realData.item = function (kind, id) { return realData.catalogs[kind].filter(function (row) { return row.id === id; })[0]; };
      window.FervoLive.create(realData, apiClient);
    }
    return realData.live.load('all').then(function () { launch(realData); });
  }

  function showForm(state) {
    if (started) return;
    if (sessionStorage.getItem('fervo.openDemo') === '1') {
      sessionStorage.removeItem('fervo.openDemo');
      launch();
      return;
    }
    if (state.loading) {
      status.textContent = 'Загрузка плейлиста продолжается…';
      setTimeout(readState, 1000);
      return;
    }
    retry = state.pending;
    if (state.configured && !retry) return loadLive();
    checking = false;
    url.required = !retry;
    submit.formNoValidate = false;
    submit.disabled = false;
    submit.textContent = retry ? 'Повторить загрузку' : 'Загрузить плейлист';
    status.textContent = retry ? 'Импорт не завершён. Оставьте адрес пустым для повтора. Для замены адреса M3U введите новый.' : '';
    (retry ? submit : url).focus();
  }
  function readState(failed) {
    if (started) return;
    checking = true;
    url.required = false;
    submit.formNoValidate = true;
    submit.disabled = true;
    submit.textContent = 'Повторить чтение';
    return call('source.state').then(function (state) {
      var result = showForm(state);
      if (failed && !state.loading && !state.configured) {
        status.textContent = 'Не удалось загрузить плейлист. Проверьте адрес и соединение.';
      }
      return result;
    }).catch(function () {
      submit.disabled = false;
      status.textContent = 'Не удалось прочитать состояние или каталог. Нажмите «Повторить чтение».';
    });
  }
  window.addEventListener('message', function (event) {
    if (port || event.data !== 'fervo-design-v1' || event.ports.length !== 1) return;
    clearTimeout(timeout);
    port = event.ports[0];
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
    readState();
  });
  form.onsubmit = function (event) {
    event.preventDefault();
    if (submit.disabled) return;
    if (checking) { readState(); return; }
    var address = url.value.trim();
    if (address.length > 4096) {
      status.textContent = 'Адрес плейлиста не должен превышать 4096 символов.';
      url.focus();
      return;
    }
    submit.disabled = true;
    status.textContent = 'Загрузка плейлиста…';
    call(retry && !address ? 'source.retry' : 'source.add', {url: address}).then(function () {
      url.value = '';
      return loadLive();
    }).catch(function () { readState(true); });
  };
}());
