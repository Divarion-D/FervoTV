(function () {
  'use strict';
  var host = /[?&]host=android(?:&|$)/.test(location.search);
  var shell = document.getElementById('shell');
  var setup = document.getElementById('setup');
  var form = document.getElementById('playlist-form');
  var url = document.getElementById('playlist-url');
  var status = document.getElementById('setup-status');
  var submit = document.getElementById('import-playlist');
  var retry = false, started = false, port, sequence = 0, pending = {};
  function call(op, args) {
    return new Promise(function (resolve, reject) {
      if (!port) { reject(new Error('NO_HOST')); return; }
      var id = String(++sequence);
      pending[id] = function (r) {
        if (r.error) reject(new Error(r.error)); else resolve(r.value);
      };
      port.postMessage(JSON.stringify({v: 1, id: id, op: op, args: args || {}}));
    });
  }
  function launch(rows) {
    if (started) return;
    started = true;
    if (rows) {
      var data = window.FervoData;
      rows.forEach(function (row) { row.programmes = []; row.tone = 'gold'; });
      data.catalogs.channels = rows;
      data.catalogs.movies = [];
      data.catalogs.series = [];
      data.home = {feature: null, picks: []};
      data.connected = true;
      data.setFavorite = function (id, enabled) { return call('favorite.set', {id: id, enabled: enabled}); };
    }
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
  function showForm(state) {
    if (started) return;
    if (sessionStorage.getItem('fervo.openDemo') === '1') {
      sessionStorage.removeItem('fervo.openDemo');
      launch();
      return;
    }
    retry = state.pending;
    if (state.configured && !retry) return call('catalog.channels').then(launch);
    url.required = !retry;
    submit.disabled = false;
    submit.textContent = retry ? 'Повторить загрузку' : 'Загрузить плейлист';
    status.textContent = retry ? 'Импорт не завершён. Оставьте адрес пустым для повтора. Для замены адреса M3U введите новый.' : '';
    (retry ? submit : url).focus();
  }
  window.addEventListener('message', function (event) {
    if (port || event.data !== 'fervo-design-v1' || event.ports.length !== 1) return;
    clearTimeout(timeout);
    port = event.ports[0];
    port.onmessage = function (event) {
      var r = JSON.parse(event.data), finish = pending[r.id];
      if (r.v === 1 && finish) { delete pending[r.id]; finish(r); }
    };
    call('source.state').then(showForm).catch(function () { status.textContent = 'Не удалось прочитать каталог.'; });
  });
  form.onsubmit = function (event) {
    event.preventDefault();
    if (submit.disabled) return;
    submit.disabled = true;
    status.textContent = 'Загрузка плейлиста…';
    var address = url.value.trim();
    call(retry && !address ? 'source.retry' : 'source.add', {url: address}).then(function () {
      url.value = '';
      return call('catalog.channels');
    }).then(launch).catch(function () {
      call('source.state').then(showForm).then(function () {
        status.textContent = 'Не удалось загрузить плейлист. Проверьте адрес и соединение.';
      });
    });
  };
}());
