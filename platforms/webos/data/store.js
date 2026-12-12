(function (root) {
  'use strict';
  var data = root.FervoWebOSData = root.FervoWebOSData || {};
  data.error = function (code) { var e = new Error(code); e.code = code; return e; };
  data.id = function () {
    var bytes = new Uint8Array(16);
    root.crypto.getRandomValues(bytes);
    bytes[6] = (bytes[6] & 15) | 64; bytes[8] = (bytes[8] & 63) | 128;
    var hex = Array.prototype.map.call(bytes, function (n) { return ('0' + n.toString(16)).slice(-2); }).join('');
    return [hex.slice(0, 8), hex.slice(8, 12), hex.slice(12, 16), hex.slice(16, 20), hex.slice(20)].join('-');
  };
  data.open = function (name) {
    return new Promise(function (resolve, reject) {
      if (!root.indexedDB) { reject(data.error('UNSUPPORTED')); return; }
      var request = root.indexedDB.open(name || 'fervo-webos-data', 1), abandoned = false;
      request.onblocked = function () { abandoned = true; reject(data.error('UNAVAILABLE')); };
      request.onerror = function () { reject(data.error('UNAVAILABLE')); };
      request.onupgradeneeded = function () {
        var db = request.result;
        db.createObjectStore('sources', {keyPath: 'id'});
        db.createObjectStore('meta');
        var users = db.createObjectStore('users', {keyPath: 'key'});
        users.createIndex('favorites', 'favoriteIndex');
        users.createIndex('history', 'atMs');
        var rows = db.createObjectStore('rows', {keyPath: 'key'});
        rows.createIndex('catalog', ['sourceId', 'generation', 'kind', 'order']);
        rows.createIndex('identity', ['sourceId', 'generation', 'kind', 'identity', 'order']);
        rows.createIndex('title', ['sourceId', 'generation', 'kind', 'search', 'order']);
        rows.createIndex('category', ['sourceId', 'generation', 'kind', 'category', 'order']);
        rows.createIndex('parent', ['sourceId', 'generation', 'parentId', 'order']);
        rows.createIndex('epg', ['sourceId', 'generation', 'epgId', 'fromMs']);
      };
      request.onsuccess = function () {
        var db = request.result, closed = false;
        if (abandoned) { db.close(); return; }
        db.onversionchange = function () { closed = true; db.close(); };
        function transaction(names, mode, action) {
          return new Promise(function (done, fail) {
            if (closed) { fail(data.error('UNAVAILABLE')); return; }
            var tx, value;
            try {
              tx = db.transaction(names, mode);
              tx.oncomplete = function () { done(value); };
              tx.onabort = function () { fail(data.error(tx.error && tx.error.name === 'QuotaExceededError' ? 'QUOTA' : 'UNAVAILABLE')); };
              action(tx, function (next) { value = next; });
            } catch (e) {
              if (tx) tx.abort();
              fail(data.error(e.name === 'QuotaExceededError' ? 'QUOTA' : typeof e.code === 'string' ? e.code : 'UNAVAILABLE'));
            }
          });
        }
        var store = {
          transaction: transaction,
          get: function (name, key) {
            return transaction([name], 'readonly', function (tx, done) {
              tx.objectStore(name).get(key).onsuccess = function (e) { done(e.target.result); };
            });
          },
          put: function (name, value, key) {
            return transaction([name], 'readwrite', function (tx) {
              if (key === undefined) tx.objectStore(name).put(value); else tx.objectStore(name).put(value, key);
            });
          },
          sources: function () {
            return transaction(['sources'], 'readonly', function (tx, done) {
              var items = [];
              tx.objectStore('sources').openCursor().onsuccess = function (e) {
                var cursor = e.target.result;
                if (!cursor) { done(items); return; }
                items.push(cursor.value); cursor.continue();
              };
            });
          },
          batch: function (rows) {
            return transaction(['rows'], 'readwrite', function (tx) {
              rows.forEach(function (row) { tx.objectStore('rows').put(row); });
            });
          },
          prune: function (sourceId, catalog, epg) {
            return transaction(['rows', 'meta'], 'readwrite', function (tx) {
              var range = root.IDBKeyRange.bound([sourceId], [sourceId, []]);
              tx.objectStore('rows').index('catalog').openCursor(range).onsuccess = function (e) {
                var cursor = e.target.result;
                if (!cursor) return;
                var row = cursor.value;
                if (row.generation !== (row.kind === 'epg' ? epg : catalog)) cursor.delete();
                cursor.continue();
              };
              tx.objectStore('meta').openCursor(root.IDBKeyRange.bound(['episodes', sourceId], ['episodes', sourceId, []])).onsuccess = function (e) {
                var cursor = e.target.result;
                if (!cursor) return;
                if (cursor.key[2] !== catalog) cursor.delete();
                cursor.continue();
              };
            });
          },
          close: function () { closed = true; db.close(); }
        };
        // Staging from a killed import is never visible; reclaim it before a new writer starts.
        store.sources().then(function (sources) {
          return sources.reduce(function (p, source) {
            return p.then(function () { return store.prune(source.id, source.generation, source.epgGeneration); });
          }, Promise.resolve());
        }).then(function () { resolve(store); }, function (e) { store.close(); reject(e); });
      };
    });
  };
}(window));
