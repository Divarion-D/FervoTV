(function (root) {
  'use strict';
  // Test-server entry only: the packaged platforms never load this transport.
  root.addEventListener('load', function () {
    var channel = new MessageChannel(), player, failed = false;
    var fault = /[?&]fault=player(?:&|$)/.test(root.location.search);
    function call(op, args) {
      return root.fetch('/__test/api', {method: 'POST', headers: {'Content-Type': 'application/json'},
        body: JSON.stringify({v: 1, id: '1', op: op, args: args || {}})}).then(function (response) {
          if (!response.ok) throw new Error('UNAVAILABLE');
          return response.json();
        }).then(function (reply) {
          if (reply.error) { var e = new Error(reply.error); e.code = reply.error; throw e; }
          return reply.value;
        });
    }
    player = root.FervoWebOSPlayer.createApi({call: call, media: function (ref) {
      return call('catalog.list', {kind: ref.indexOf('ch-') === 0 ? 'live' : 'movie'}).then(function () {
        if (!/^(ch-[123]|film|ep-[12])$/.test(ref)) throw new Error('UNKNOWN_REF');
        return {key: ref.indexOf('ch-') === 0 ? null : ref, live: ref.indexOf('ch-') === 0,
          source: {src: '/__test/clip.mp4', mimeType: 'video/mp4'}};
      });
    }}, function (raw) { channel.port1.postMessage(raw); });
    channel.port1.onmessage = function (event) {
      if (event.data === 'fervo-design-ready-v1') return;
      var request;
      try { request = JSON.parse(event.data); } catch (e) { return; }
      var pending = request.op.indexOf('player.') === 0 ? player.call(request.op, request.args) : call(request.op, request.args);
      pending.then(function (value) {
        channel.port1.postMessage(JSON.stringify({v: 1, id: request.id, value: value}));
        if (fault && !failed && request.op === 'player.present') {
          failed = true;
          var video = root.document.querySelector('video[aria-hidden="true"]');
          // Reproducible one-shot media error; Retry reloads the same local MP4.
          video.src = '/__test/missing.mp4'; video.load();
        }
      }, function (error) { channel.port1.postMessage(JSON.stringify({v: 1, id: request.id, error: error.code || 'UNAVAILABLE'})); });
    };
    root.postMessage('fervo-design-v1', root.location.origin, [channel.port2]);
    root.addEventListener('pagehide', function () { player.dispose().then(function () { channel.port1.close(); }); });
  });
}(window));
