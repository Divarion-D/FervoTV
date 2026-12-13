(function (root) {
  'use strict';
  // Loaded by the webOS packager before the unchanged shared startup.js.
  if (!/[?&]host=android(?:&|$)/.test(root.location.search) || !/[?&]mode=tv(?:&|$)/.test(root.location.search)) {
    root.location.replace('index.html?mode=tv&host=android');
    return;
  }
  root.addEventListener('load', function () {
    var status = root.document.getElementById('setup-status');
    var classic = root.document.getElementById('classic-mode');
    if (classic) classic.hidden = true;
    root.FervoWebOSData.open().then(function (store) {
      var api = root.FervoWebOSData.create(store), channel = new root.MessageChannel();
      if (root.FervoWebOSPlayer) api.player = root.FervoWebOSPlayer.createApi(api, function (event) { channel.port1.postMessage(event); });
      channel.port1.onmessage = function (event) {
        if (event.data === 'fervo-design-ready-v1') return;
        api.reply(event.data).then(function (reply) { if (reply) channel.port1.postMessage(reply); });
      };
      root.postMessage('fervo-design-v1', '*', [channel.port2]);
      root.addEventListener('pagehide', function () { Promise.resolve(api.player && api.player.dispose()).then(function () { channel.port1.close(); store.close(); }); });
    }).catch(function () {
      if (status) status.textContent = 'Хранилище недоступно на этом устройстве. Доступен просмотр демо.';
    });
  });
}(window));
