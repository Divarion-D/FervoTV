(function (root) {
  'use strict';
  var data = root.FervoWebOSData;
  data.streamingSupported = function () {
    return !!(root.fetch && root.ReadableStream && root.TextDecoder && root.AbortController && root.URL && root.URLSearchParams);
  };
  data.address = function (value) {
    if (!root.URL) throw data.error('UNSUPPORTED_STREAMING');
    if (typeof value !== 'string' || value.length > 4096 || /[\s\x00-\x1f\x7f]/.test(value)) throw data.error('INVALID');
    var url;
    try { url = new root.URL(value); } catch (e) { throw data.error('INVALID'); }
    if (!/^https?:$/.test(url.protocol) || !url.hostname || url.username || url.password) throw data.error('INVALID');
    return url;
  };
  data.transport = function (connection, url, consume, task) {
    task = task || {};
    // DOM video cannot honour provider UA/Referer either: never silently ignore them on import.
    if (connection.userAgent || connection.referer || connection.headers && Object.keys(connection.headers).length) {
      return Promise.reject(data.error('UNSUPPORTED_HEADERS'));
    }
    try { data.address(url); } catch (e) { return Promise.reject(e); }
    if (!data.streamingSupported()) {
      return Promise.reject(data.error('UNSUPPORTED_STREAMING'));
    }
    var controller = new root.AbortController(), reader, total = 0;
    task.timeout = false;
    var decoder = new root.TextDecoder('utf-8', {fatal: true});
    var timer = setTimeout(function () { task.timeout = true; controller.abort(); }, 120000);
    task.abort = function () { task.cancelled = true; controller.abort(); if (reader) reader.cancel().catch(function () {}); };
    function check() {
      if (task.cancelled) throw data.error('CANCELLED');
      if (task.timeout) throw data.error('TIMEOUT');
    }
    return root.fetch(url, {mode: 'cors', credentials: 'omit', redirect: 'error', cache: 'no-store',
      signal: controller.signal, referrerPolicy: 'no-referrer'}).then(function (response) {
      check();
      if (!response.ok || response.type === 'opaque') throw data.error('UNSUPPORTED_SOURCE');
      if (!response.body || !response.body.getReader) throw data.error('UNSUPPORTED_STREAMING');
      reader = response.body.getReader();
      function read() {
        check();
        return reader.read().then(function (part) {
          check();
          total += part.value ? part.value.byteLength : 0;
          if (total > 256 * 1024 * 1024) throw data.error('TOO_LARGE');
          var bytes = part.value || new Uint8Array(0), offset = 0;
          function consumePart() {
            check();
            var stop = Math.min(offset + 16384, bytes.length), final = part.done && stop === bytes.length;
            var text = decoder.decode(bytes.subarray(offset, stop), {stream: !final});
            offset = stop;
            // Backpressure includes committed IDB batches; no response.text()/json() fallback.
            return Promise.resolve(consume(text, final)).then(function () {
              if (offset < bytes.length) return consumePart();
              if (!part.done) return read();
            });
          }
          return consumePart();
        });
      }
      return read();
    }).catch(function (e) {
      if (reader) reader.cancel().catch(function () {});
      check();
      // Fetch deliberately cannot distinguish CORS, TLS and connection failure. No raw exception/URL leaves this layer.
      throw data.error(e.code && typeof e.code === 'string' ? e.code : 'NETWORK_CORS_TLS');
    }).then(function (value) { clearTimeout(timer); return value; }, function (e) { clearTimeout(timer); throw e; });
  };
}(window));
