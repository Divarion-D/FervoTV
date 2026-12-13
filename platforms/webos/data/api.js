(function (root) {
  'use strict';
  var data = root.FervoWebOSData, kinds = ['live', 'movie', 'series', 'episode'];
  function own(object, key) { return Object.prototype.hasOwnProperty.call(object, key); }
  function object(value) { return value && typeof value === 'object' && !Array.isArray(value); }
  function string(value, max) {
    if (typeof value !== 'string' || value.length > (max || 512)) throw data.error('INVALID');
    return value;
  }
  function integer(value, fallback, min, max) {
    if (value === undefined) value = fallback;
    if (typeof value !== 'number' || !isFinite(value) || Math.floor(value) !== value || value < min || value > max) throw data.error('INVALID');
    return value;
  }
  function display(value, connection, epgUrl) {
    value = String(value || '').replace(/[a-z][a-z0-9+.-]*:\/\/\S+/gi, '[address]');
    var secrets = [connection && connection.user, connection && connection.pass];
    [connection && connection.url, connection && connection.server, connection && connection.epgUrl, epgUrl].forEach(function (address) {
      if (!address) return;
      var url = data.address(address);
      url.searchParams.forEach(function (secret) { secrets.push(secret); });
      url.search.slice(1).split('&').forEach(function (pair) {
        var equals = pair.indexOf('=');
        if (equals >= 0) secrets.push(pair.slice(equals + 1));
      });
    });
    function mask(secret) {
      var pattern = secret.replace(/[.*+?^${}()|[\]\\]/g, '\\$&').replace(/%[0-9a-f]{2}/gi, function (escape) {
        return escape.replace(/[a-f]/gi, function (letter) { return '[' + letter.toLowerCase() + letter.toUpperCase() + ']'; });
      });
      value = value.replace(new RegExp(pattern, 'g'), '[private]');
    }
    secrets.forEach(function (secret) {
      if (secret) { mask(secret); mask(encodeURIComponent(secret)); }
    });
    return value.slice(0, 512);
  }
  function connectionKey(c) { return JSON.stringify([c.type, c.url || c.server, c.user || '', c.pass || '']); }
  // FIPS 180-4 SHA-256 for URL identities; synchronous to keep IDB cursor transactions active on older runtimes.
  function sha256(value) {
    var constants = [
      0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
      0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
      0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
      0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
      0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
      0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
      0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
      0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2
    ];
    var hash = [0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a, 0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19];
    var encoded = encodeURIComponent(value), bytes = [], words = [], i, j;
    for (i = 0; i < encoded.length; i++) {
      if (encoded[i] === '%') { bytes.push(parseInt(encoded.slice(i + 1, i + 3), 16)); i += 2; }
      else bytes.push(encoded.charCodeAt(i));
    }
    var bits = bytes.length * 8, high = Math.floor(bits / 4294967296);
    bytes.push(128);
    while (bytes.length % 64 !== 56) bytes.push(0);
    for (i = 3; i >= 0; i--) bytes.push((high >>> (i * 8)) & 255);
    for (i = 3; i >= 0; i--) bytes.push((bits >>> (i * 8)) & 255);
    function rotate(x, n) { return (x >>> n) | (x << (32 - n)); }
    for (i = 0; i < bytes.length; i += 64) {
      for (j = 0; j < 16; j++) words[j] = (bytes[i + 4 * j] << 24) | (bytes[i + 4 * j + 1] << 16) | (bytes[i + 4 * j + 2] << 8) | bytes[i + 4 * j + 3];
      for (j = 16; j < 64; j++) {
        var x = words[j - 15], y = words[j - 2];
        words[j] = (words[j - 16] + (rotate(x, 7) ^ rotate(x, 18) ^ (x >>> 3)) + words[j - 7] + (rotate(y, 17) ^ rotate(y, 19) ^ (y >>> 10))) | 0;
      }
      var a = hash[0], b = hash[1], c = hash[2], d = hash[3], e = hash[4], f = hash[5], g = hash[6], h = hash[7];
      for (j = 0; j < 64; j++) {
        var t1 = (h + (rotate(e, 6) ^ rotate(e, 11) ^ rotate(e, 25)) + ((e & f) ^ (~e & g)) + constants[j] + words[j]) | 0;
        var t2 = ((rotate(a, 2) ^ rotate(a, 13) ^ rotate(a, 22)) + ((a & b) ^ (a & c) ^ (b & c))) | 0;
        h = g; g = f; f = e; e = (d + t1) | 0; d = c; c = b; b = a; a = (t1 + t2) | 0;
      }
      var block = [a, b, c, d, e, f, g, h];
      for (j = 0; j < 8; j++) hash[j] = (hash[j] + block[j]) | 0;
    }
    return hash.map(function (word) { return ('00000000' + (word >>> 0).toString(16)).slice(-8); }).join('');
  }
  function accountKey(c) {
    if (c.type === 'M3U') return JSON.stringify([c.type, 'sha256:' + (c.urlHash || (c.urlHash = sha256(c.url)))]);
    var url = data.address(c.server);
    return JSON.stringify([c.type, url.origin + url.pathname.replace(/\/$/, ''), c.user]);
  }
  function snapshot(row) {
    var id = row.providerId || row.identity.slice(8);
    var suffix = typeof row.url === 'string' && /\.([a-z0-9]{1,10})$/i.exec(row.url.split(/[?#]/)[0]);
    var extension = String(row.extension || suffix && suffix[1] || '');
    if (!/^[0-9]{1,20}$/.test(id) || !/^[a-z0-9]{1,10}$/i.test(extension)) throw data.error('INVALID');
    return {kind: 'episode', identity: row.identity, providerId: id, extension: extension, title: row.title,
      category: row.category || '', parentId: row.parentId, order: row.order, season: row.season, episode: row.episode};
  }
  function episodeUrl(c, row) {
    var url = new root.URL(c.server);
    url.pathname = url.pathname.replace(/\/$/, '') + '/series/' + encodeURIComponent(c.user) + '/' +
      encodeURIComponent(c.pass) + '/' + row.providerId + '.' + row.extension;
    url.search = ''; url.hash = '';
    return url.href;
  }
  function progress(user) { return user && user.position || {positionMs: 0, durationMs: 0, watched: false}; }
  function connection(input, previous) {
    if (!data.streamingSupported()) throw data.error('UNSUPPORTED_STREAMING');
    if (!object(input) || ['M3U', 'XTREAM'].indexOf(input.type) < 0) throw data.error('UNSUPPORTED_SOURCE');
    var result = {type: input.type};
    var url = data.address(input.type === 'M3U' ? input.url : input.server);
    result[input.type === 'M3U' ? 'url' : 'server'] = url.href;
    ['userAgent', 'referer'].forEach(function (key) {
      result[key] = own(input, key) ? string(input[key], 4096) : previous && previous[key] || '';
      if (/[\x00-\x1f\x7f]/.test(result[key])) throw data.error('INVALID');
    });
    if (input.headers && (!object(input.headers) || Object.keys(input.headers).length)) throw data.error('UNSUPPORTED_HEADERS');
    if (result.userAgent || result.referer) throw data.error('UNSUPPORTED_HEADERS');
    if (own(input, 'epgUrl')) result.epgUrl = input.epgUrl === '' ? '' : data.address(input.epgUrl).href;
    else if (previous && previous.epgUrl) result.epgUrl = previous.epgUrl;
    if (input.type === 'XTREAM') {
      var same = previous && previous.type === 'XTREAM' && data.address(previous.server).origin === url.origin;
      if (!same && (!own(input, 'user') || !own(input, 'pass'))) throw data.error('INVALID');
      result.user = own(input, 'user') ? string(input.user) : previous.user;
      result.pass = own(input, 'pass') ? string(input.pass) : previous.pass;
      if (!result.user) throw data.error('INVALID');
      result.hls = input.hls !== false;
    }
    return result;
  }
  function endpoint(c, action, seriesId) {
    if (!data.streamingSupported()) throw data.error('UNSUPPORTED_STREAMING');
    var url = new root.URL(c.server);
    url.pathname = url.pathname.replace(/\/$/, '') + '/player_api.php'; url.search = ''; url.hash = '';
    url.searchParams.set('username', c.user); url.searchParams.set('password', c.pass);
    if (action) url.searchParams.set('action', action);
    if (seriesId !== undefined) url.searchParams.set('series_id', seriesId);
    return url.href;
  }
  function epgAddress(c, discovered) {
    return c ? c.epgUrl || (c.type === 'XTREAM' ? endpoint(c).replace('/player_api.php?', '/xmltv.php?') : discovered || '') : '';
  }
  data.create = function (store) {
    var busy = false, tasks = Object.create(null), refs = Object.create(null), refKeys = Object.create(null), refOrder = [];
    var ready = migrateUsers(), queue = ready;
    function migrateUsers() {
      return store.transaction(['sources', 'users', 'meta'], 'readwrite', function (tx) {
        var sources = Object.create(null), users = tx.objectStore('users');
        tx.objectStore('meta').get('user-account-v3').onsuccess = function (version) {
          if (version.target.result) return;
          tx.objectStore('sources').openCursor().onsuccess = function (e) {
            var cursor = e.target.result;
            if (cursor) { sources[cursor.key] = cursor.value; cursor.continue(); return; }
            users.openCursor().onsuccess = function (event) {
              var entry = event.target.result;
              if (!entry) { tx.objectStore('meta').put(true, 'user-account-v3'); return; }
              var user = entry.value, s = sources[user.sourceId];
              if (s) {
                var previous = user.snapshotConnection && JSON.parse(user.snapshotConnection);
                var c = previous && {type: previous[0], user: previous[2]};
                if (c) c[previous[0] === 'M3U' ? 'url' : 'server'] = previous[1];
                if (user.snapshot) {
                  // snapshotConnection never included EPG credentials, so no legacy label is proven safe.
                  user.snapshot.title = 'Без названия'; user.snapshot.category = '';
                }
                if (user.snapshot && (user.position || user.favorite)) user.snapshot = snapshot(user.snapshot);
                else delete user.snapshot;
                if (!user.account && c) user.account = accountKey(c);
                if (user.account) {
                  var account = JSON.parse(user.account);
                  if (account[0] === 'M3U' && account[1].indexOf('sha256:') !== 0) user.account = accountKey({type: 'M3U', url: account[1]});
                  user.key = [user.sourceId, user.account, user.identity];
                }
                delete user.snapshotConnection;
                if (JSON.stringify(user.key) !== JSON.stringify(entry.key)) {
                  entry.delete(); users.put(user);
                } else {
                  // No ownership evidence: retain the legacy record without exposing it through an active account.
                  entry.update(user);
                }
              }
              entry.continue();
            };
          };
        };
      });
    }
    var supported = ['source.state', 'source.list', 'source.select', 'source.add', 'source.update', 'source.remove',
      'source.refresh', 'source.retry', 'source.primary', 'source.check', 'catalog.list', 'catalog.categories', 'catalog.episodes',
      'search.list', 'favorite.list', 'favorite.set', 'position.get', 'position.set', 'history.list', 'history.remove',
      'settings.get', 'settings.set', 'epg.window', 'epg.refresh'];
    function source(id) {
      string(id);
      return store.get('sources', id).then(function (value) { if (!value) throw data.error('INVALID'); return value; });
    }
    function currentSource(row) {
      return store.get('sources', row.sourceId).then(function (s) {
        if (!s || s.generation !== row.generation) throw data.error('UNKNOWN_REF');
        return s;
      });
    }
    function publicText(value, s) { return display(display(value, s.connection, s.epgUrl), s.pendingConnection); }
    function publicSource(s) {
      return {sourceId: s.id, title: publicText(s.title, s), label: publicText(s.label, s), type: (s.pendingConnection || s.connection).type,
        channels: s.counts ? s.counts.live : null, movies: s.counts ? s.counts.movie : null,
        series: s.counts ? s.counts.series : null, savedAt: s.savedAt || null, pending: !!s.pending};
    }
    function state() {
      return Promise.all([store.sources(), store.get('meta', 'scope')]).then(function (values) {
        var sources = values[0], scope = values[1] || {};
        var pending = sources.filter(function (s) { return s.pending; });
        return {items: sources.map(publicSource), loading: busy, configured: !!sources.length,
          cached: sources.some(function (s) { return !!s.generation; }), pending: !!pending.length,
          pendingSourceId: pending.length ? pending[0].id : null, primaryId: scope.primaryId || null,
          selected: scope.selected || null};
      });
    }
    function scopeSources(args) {
      return Promise.all([store.sources(), store.get('meta', 'scope')]).then(function (values) {
        var chosen = own(args, 'sourceId') ? string(args.sourceId) : (values[1] || {}).selected;
        var sources = values[0].filter(function (s) { return !chosen || s.id === chosen; });
        if (chosen && !sources.length) throw data.error('INVALID');
        return sources;
      });
    }
    function reference(row) {
      var key = JSON.stringify(row.key), ref = refKeys[key];
      if (!ref) {
        ref = data.id(); refs[ref] = row.key; refKeys[key] = ref; refOrder.push(ref);
        if (refOrder.length > 2048) {
          var old = refOrder.shift(); delete refKeys[JSON.stringify(refs[old])]; delete refs[old];
        }
      }
      return ref;
    }
    function resolve(ref) {
      string(ref);
      if (!refs[ref]) return Promise.reject(data.error('UNKNOWN_REF'));
      var key = refs[ref], history = key[2] === 'history-episode';
      return store.get('sources', key[0]).then(function (s) {
        if (!s || s.generation !== key[1]) throw data.error('UNKNOWN_REF');
        return store.get(history ? 'users' : 'rows', history ? userKey({sourceId: s.id, identity: key[3]}, s.connection) : key).then(function (value) {
          var row = history ? episodeSnapshot(value, s) : value;
          if (!row) throw data.error('UNKNOWN_REF');
          return row;
        });
      });
    }
    function episodeSnapshot(user, s) {
      if (!user || !s || !s.generation || !user.snapshot || user.account !== accountKey(s.connection)) return null;
      var row = {};
      Object.keys(user.snapshot).forEach(function (key) { row[key] = user.snapshot[key]; });
      row.sourceId = s.id; row.generation = s.generation; row.key = [s.id, s.generation, 'history-episode', user.identity];
      row.url = episodeUrl(s.connection, row); row.search = row.title.toLowerCase();
      return row;
    }
    function dto(row, user, s) {
      return {ref: reference(row), sourceId: row.sourceId, kind: row.kind, title: publicText(row.title, s),
        category: publicText(row.category || '', s), number: row.order + 1, favorite: !!(user && user.favorite),
        favoriteGroup: reference({key: [row.sourceId, row.generation, 'favorite', row.identity]}),
        season: row.season, episode: row.episode, progress: progress(user)};
    }
    function userKey(row, c) { return [row.sourceId, accountKey(c), row.identity]; }
    function settings(args) {
      var types = {theme: 'string', shadows: 'boolean', muted: 'boolean', cover: 'boolean', language: 'string'};
      var values = args.values;
      if (values !== undefined) {
        if (!object(values) || Object.keys(values).some(function (key) {
          return !own(types, key) || typeof values[key] !== types[key] ||
            key === 'theme' && ['graphite', 'fjord', 'pine', 'plum'].indexOf(values[key]) < 0 ||
            key === 'language' && ['', 'ru', 'en'].indexOf(values[key]) < 0;
        })) throw data.error('INVALID');
      }
      return store.get('meta', 'settings').then(function (saved) {
        saved = saved || {theme: 'graphite', shadows: true, muted: false, cover: false};
        Object.keys(values || {}).forEach(function (key) { saved[key] = values[key]; });
        return (values ? store.put('meta', saved, 'settings') : Promise.resolve()).then(function () {
          if (['', 'ru', 'en'].indexOf(saved.language) < 0) saved.language = '';
          return {values: saved, writable: Object.keys(types)};
        });
      });
    }
    function importSource(s, task, epgOnly) {
      task.committing = false;
      var generation = data.id(), rows = [], counts = {live: 0, movie: 0, series: 0}, categories = Object.create(null), categoryCount = 0;
      var c = !epgOnly && s.pendingConnection || s.connection, parser;
      if (!c) return Promise.reject(data.error('UNSUPPORTED_SOURCE'));
      var sourceTitle = publicText(s.title, s), sourceLabel = publicText(s.label, s);
      var previousEpg = epgAddress(s.connection, s.epgUrl);
      function flush() { var batch = rows; rows = []; return store.batch(batch); }
      function emit(row) {
        if (task.cancelled) throw data.error('CANCELLED');
        row.sourceId = s.id; row.generation = generation;
        row.key = [s.id, generation, row.kind, row.order];
        if (row.url && row.title === row.url.split('?')[0].split('/').pop()) row.title = 'Без названия';
        var discovered = parser && parser.epgUrl ? parser.epgUrl() : s.epgUrl;
        row.title = display(publicText(row.title, s), c, discovered) || 'Без названия';
        row.category = display(publicText(row.category, s), c, discovered);
        row.search = row.title.toLowerCase();
        rows.push(row);
        if (own(counts, row.kind)) {
          counts[row.kind]++;
          var key = JSON.stringify([row.kind, row.category]);
          if (!categories[key]) {
            if (categoryCount >= 4096) throw data.error('TOO_LARGE');
            categories[key] = {kind: 'category-' + row.kind, title: row.category, count: 0, order: categoryCount++,
              category: row.category, identity: key};
          }
          categories[key].count++;
        }
        if (rows.length >= 100) return flush();
      }
      function stream(url, makeParser) {
        parser = makeParser(emit);
        return data.transport(c, url, parser.feed, task);
      }
      function xtream(kind, action, field) {
        var order = 0;
        return stream(endpoint(c, action), function (write) {
          return data.jsonArray(function (item) {
            var id = item[field];
            if (id === undefined || !/^[0-9]{1,20}$/.test(String(id))) throw data.error('INVALID_SOURCE');
            var extension = kind === 'live' ? (c.hls ? 'm3u8' : 'ts') : item.container_extension || 'mp4';
            if (!/^[a-z0-9]{1,10}$/i.test(extension)) throw data.error('UNSUPPORTED_SOURCE');
            var url = new root.URL(c.server);
            url.pathname = url.pathname.replace(/\/$/, '') + '/' + (kind === 'movie' ? 'movie' : 'live') + '/' +
              encodeURIComponent(c.user) + '/' + encodeURIComponent(c.pass) + '/' + id + '.' + extension;
            url.search = ''; url.hash = '';
            return write({kind: kind, identity: kind + ':' + id, providerId: String(id), title: item.name,
              category: String(item.category_id || ''), epgId: String(item.epg_channel_id || ''), order: order++,
              url: kind === 'series' ? null : url.href});
          });
        });
      }
      var work;
      if (epgOnly) {
        var epgUrl = epgAddress(c, s.epgUrl);
        if (!epgUrl) return Promise.reject(data.error('UNSUPPORTED_SOURCE'));
        work = stream(epgUrl, data.xmltv);
      } else if (c.type === 'M3U') work = stream(c.url, data.m3u);
      else work = xtream('live', 'get_live_streams', 'stream_id').then(function () {
        return xtream('movie', 'get_vod_streams', 'stream_id');
      }).then(function () { return xtream('series', 'get_series', 'series_id'); });
      return work.then(function () {
        if (!epgOnly) s.epgUrl = c.type === 'M3U' && parser.epgUrl() ? data.address(parser.epgUrl()).href : '';
        return Object.keys(categories).reduce(function (p, key) {
          return p.then(function () { return emit(categories[key]); });
        }, Promise.resolve());
      }).then(flush).then(function () {
        if (task.cancelled) throw data.error('CANCELLED');
        task.committing = true;
        // Only this final transaction publishes the complete generation. User edits live in another store.
        s.title = display(sourceTitle, c, s.epgUrl); s.label = display(sourceLabel, c, s.epgUrl);
        if (epgOnly) s.epgGeneration = generation;
        else {
          if (previousEpg !== epgAddress(c, s.epgUrl) || s.connection && connectionKey(s.connection) !== connectionKey(c)) delete s.epgGeneration;
          s.connection = c; delete s.pendingConnection;
          s.generation = generation; s.counts = counts; s.savedAt = Date.now(); s.pending = false;
        }
        return store.put('sources', s);
      }).then(function () {
        return store.prune(s.id, s.generation, s.epgGeneration).catch(function () {});
      }).then(function () { return {savedAtMs: epgOnly ? Date.now() : s.savedAt}; });
    }
    function page(args, mode) {
      if (mode === 'favorites' || mode === 'history') return userPage(args, mode);
      var kind = args.kind === undefined ? 'live' : string(args.kind), offset = integer(args.offset, 0, 0, 9007199254740991);
      var limit = integer(args.limit, 50, 1, 100), query = args.query === undefined ? '' : string(args.query, 256).trim().toLowerCase();
      if (kinds.indexOf(kind) < 0) throw data.error('UNSUPPORTED');
      if (mode === 'search' && !query) throw data.error('INVALID');
      var category, parent;
      return Promise.all([scopeSources(args), args.categoryRef ? resolve(args.categoryRef) : null,
        args.ref ? resolve(args.ref) : null]).then(function (values) {
        category = values[1]; parent = values[2];
        if (category && category.kind !== 'category-' + kind) throw data.error('UNKNOWN_REF');
        if (parent && parent.kind !== 'series') throw data.error('UNKNOWN_REF');
        var sources = values[0], items = [], remaining = offset;
        return store.transaction(['rows', 'users'], 'readonly', function (tx, done) {
          var index = 0;
          function nextSource() {
            if (index >= sources.length || items.length > limit) { done({items: items.slice(0, limit), nextOffset: items.length > limit ? offset + limit : null}); return; }
            var s = sources[index++];
            if (!s.generation || category && s.id !== category.sourceId || parent && s.id !== parent.sourceId) { nextSource(); return; }
            var prefix = [s.id, s.generation, mode === 'categories' ? 'category-' + kind : kind];
            var indexName = 'catalog', lower = prefix, upper = prefix.concat([[]]);
            if (query && mode !== 'categories') {
              indexName = 'title'; lower = prefix.concat([query]); upper = prefix.concat([query + '\uffff', []]);
            } else if (parent) {
              indexName = 'parent'; lower = [s.id, s.generation, parent.providerId]; upper = lower.concat([[]]);
            } else if (category && mode !== 'categories') {
              indexName = 'category'; lower = prefix.concat([category.category]); upper = prefix.concat([category.category, []]);
            }
            var rowIndex = tx.objectStore('rows').index(indexName), range = root.IDBKeyRange.bound(lower, upper);
            function read(skip) {
              rowIndex.openCursor(range).onsuccess = function (e) {
                var cursor = e.target.result;
                if (!cursor) { nextSource(); return; }
                if (skip) { var advance = skip; skip = 0; cursor.advance(advance); return; }
                var row = cursor.value;
                if (category && row.category !== category.category || parent && row.parentId !== parent.providerId) { cursor.continue(); return; }
                if (remaining > 0) { remaining--; cursor.continue(); return; }
                tx.objectStore('users').get(userKey(row, s.connection)).onsuccess = function (event) {
                  var user = event.target.result;
                  var item = mode === 'categories' ? {ref: reference(row), sourceId: s.id, title: publicText(row.title, s), count: row.count} : dto(row, user, s);
                  items.push(item);
                  if (items.length > limit) { done({items: items.slice(0, limit), nextOffset: offset + limit}); return; }
                  cursor.continue();
                };
              };
            }
            if (remaining > 0 && !(query && (category || parent))) {
              rowIndex.count(range).onsuccess = function (event) {
                var count = event.target.result;
                if (remaining >= count) { remaining -= count; nextSource(); }
                else { var skip = remaining; remaining = 0; read(skip); }
              };
            } else read(0);
          }
          nextSource();
        });
      });
    }
    function userPage(args, mode) {
      var offset = integer(args.offset, 0, 0, 9007199254740991), limit = integer(args.limit, 50, 1, 100);
      var kind = args.kind === undefined ? (mode === 'favorites' ? 'live' : null) : string(args.kind);
      var query = args.query === undefined ? '' : string(args.query, 256).trim().toLowerCase();
      if (kind !== null && kinds.indexOf(kind) < 0) throw data.error('UNSUPPORTED');
      if (mode === 'history' && own(args, 'unfinished') && typeof args.unfinished !== 'boolean') throw data.error('INVALID');
      return scopeSources(args).then(function (sources) {
        var active = Object.create(null);
        sources.forEach(function (s) { active[s.id] = s; });
        return store.transaction(['rows', 'users'], 'readonly', function (tx, done) {
          var items = [], skipped = 0;
          var range = mode === 'favorites' ? root.IDBKeyRange.only(1) : null;
          tx.objectStore('users').index(mode).openCursor(range, mode === 'history' ? 'prev' : 'next').onsuccess = function (e) {
            var cursor = e.target.result;
            if (!cursor) { done({items: items, nextOffset: null}); return; }
            var user = cursor.value, s = active[user.sourceId];
            if (!s || !s.generation || user.account !== accountKey(s.connection) || kind && user.kind !== kind) { cursor.continue(); return; }
            if (mode === 'history' && (!user.position || args.unfinished === true &&
                (user.position.watched || user.position.positionMs <= 0))) { cursor.continue(); return; }
            var prefix = [s.id, s.generation, user.kind, user.identity];
            // Resolve one occurrence through the identity index, never scan the whole provider for favorites/history.
            tx.objectStore('rows').index('identity').openCursor(root.IDBKeyRange.bound(prefix, prefix.concat([[]]))).onsuccess = function (event) {
              var found = event.target.result, row = found ? found.value : episodeSnapshot(user, s);
              if (!row || query && row.search.indexOf(query) !== 0) { cursor.continue(); return; }
              function append(item) {
                if (skipped++ < offset) { cursor.continue(); return; }
                if (mode === 'history') {
                  Object.keys(user.position).forEach(function (key) { item[key] = user.position[key]; });
                  item.progress = progress(user); item.watchedAt = user.atMs;
                  if (row.kind !== 'live') item.playback = {ref: reference(row), kind: row.kind, title: publicText(row.title, s),
                    season: row.season, episode: row.episode, progress: progress(user)};
                }
                items.push(item);
                if (items.length > limit) { done({items: items.slice(0, limit), nextOffset: offset + limit}); return; }
                cursor.continue();
              }
              if (mode !== 'history' || row.kind !== 'episode') { append(dto(row, user, s)); return; }
              var parentKey = [s.id, s.generation, 'series', 'series:' + row.parentId];
              tx.objectStore('rows').index('identity').openCursor(root.IDBKeyRange.bound(parentKey, parentKey.concat([[]]))).onsuccess = function (parentEvent) {
                var parent = parentEvent.target.result;
                if (!parent) { cursor.continue(); return; }
                var series = parent.value;
                tx.objectStore('users').get(userKey(series, s.connection)).onsuccess = function (seriesUser) {
                  append(dto(series, seriesUser.target.result, s));
                };
              };
            };
          };
        });
      });
    }
    function editUser(args, edit) {
      return resolve(args.ref).then(function (row) {
        return currentSource(row).then(function (s) {
          return store.transaction(['users'], 'readwrite', function (tx, done) {
            var users = tx.objectStore('users');
            users.get(userKey(row, s.connection)).onsuccess = function (event) {
              var user = event.target.result || {key: userKey(row, s.connection), account: accountKey(s.connection)};
              user.sourceId = row.sourceId; user.kind = row.kind; user.identity = row.identity;
              if (row.kind === 'episode') {
                user.snapshot = snapshot(row);
              }
              if (own(args, 'enabled')) user.favoriteIndex = args.enabled ? 1 : 0;
              done(edit(user));
              if (!user.position && !user.favorite) delete user.snapshot;
              users.put(user);
            };
          });
        });
      });
    }
    function epg(args) {
      var from = integer(args.fromMs, undefined, 0, 8640000000000000), to = integer(args.toMs, undefined, from + 1, from + 86400000);
      return resolve(args.ref).then(function (row) {
        return currentSource(row).then(function (s) {
          if (!s.epgGeneration || !row.epgId) return [];
          return store.transaction(['rows'], 'readonly', function (tx, done) {
            var items = [], prefix = [s.id, s.epgGeneration, row.epgId];
            tx.objectStore('rows').index('epg').openCursor(root.IDBKeyRange.bound(prefix.concat([from - 86400000]), prefix.concat([to]), false, true)).onsuccess = function (e) {
              var cursor = e.target.result;
              if (!cursor) { done(items); return; }
              var p = cursor.value;
              if (p.toMs > from) items.push({fromMs: p.fromMs, toMs: p.toMs, title: publicText(p.title, s)});
              if (items.length > 1000) { tx.abort(); return; }
              cursor.continue();
            };
          });
        });
      });
    }
    function jsonObject(c, url, task) {
      // shortcut: account/series detail is capped at 256 KiB; add object streaming if a supported provider exceeds it.
      var body = '';
      return data.transport(c, url, function (text) {
        body += text;
        if (body.length > 256 * 1024) throw data.error('TOO_LARGE');
      }, task).then(function () {
        var result;
        try { result = JSON.parse(body); } catch (e) { throw data.error('INVALID_SOURCE'); }
        if (!object(result)) throw data.error('INVALID_SOURCE');
        return result;
      });
    }
    function episodes(args, task) {
      return resolve(args.ref).then(function (parent) {
        if (parent.kind !== 'series') throw data.error('INVALID');
        return currentSource(parent).then(function (s) {
          if (s.connection.type !== 'XTREAM') throw data.error('UNSUPPORTED');
          var key = ['episodes', s.id, s.generation, parent.providerId];
          return store.get('meta', key).then(function (ready) {
            if (ready) return;
            return jsonObject(s.connection, endpoint(s.connection, 'get_series_info', parent.providerId), task).then(function (result) {
              if (!object(result.episodes)) throw data.error('INVALID_SOURCE');
              var rows = [], c = s.connection;
              Object.keys(result.episodes).forEach(function (season) {
                if (!Array.isArray(result.episodes[season])) throw data.error('INVALID_SOURCE');
                result.episodes[season].forEach(function (item) {
                  var id = String(item.id), ext = String(item.container_extension || 'mp4');
                  if (!/^[0-9]{1,20}$/.test(id) || !/^[a-z0-9]{1,10}$/i.test(ext) || rows.length >= 1000) throw data.error('INVALID_SOURCE');
                  var title = display(item.title, c) || 'Без названия', order = rows.length;
                  rows.push({key: [s.id, s.generation, 'episode', parent.providerId, order], sourceId: s.id, generation: s.generation,
                    kind: 'episode', order: order, parentId: parent.providerId, identity: 'episode:' + id, title: title,
                    providerId: id, extension: ext, search: title.toLowerCase(), url: episodeUrl(c, {providerId: id, extension: ext}), season: integer(Number(season), 0, 0, 100000),
                    episode: integer(Number(item.episode_num), 0, 0, 100000)});
                });
              });
              if (task.cancelled) throw data.error('CANCELLED');
              return store.transaction(['rows', 'meta'], 'readwrite', function (tx) {
                rows.forEach(function (row) { tx.objectStore('rows').put(row); });
                tx.objectStore('meta').put(true, key);
              });
            });
          }).then(function () {
            return page({kind: 'episode', sourceId: s.id, ref: args.ref, offset: args.offset, limit: args.limit});
          });
        });
      });
    }
    function operate(op, args, task) {
      if (op === 'source.state' || op === 'source.list') return state();
      if (op === 'catalog.list') return page(args);
      if (op === 'catalog.categories') return page(args, 'categories');
      if (op === 'catalog.episodes') return episodes(args, task);
      if (op === 'search.list') return page(args, 'search');
      if (op === 'favorite.list') return page(args, 'favorites');
      if (op === 'history.list') return page(args, 'history');
      if (op === 'epg.window') return epg(args);
      if (op === 'favorite.set') {
        if (typeof args.enabled !== 'boolean') throw data.error('INVALID');
        return editUser(args, function (user) { user.favorite = args.enabled; return user.favorite; });
      }
      if (op === 'position.get') return resolve(args.ref).then(function (row) {
        return currentSource(row).then(function (s) { return store.get('users', userKey(row, s.connection)).then(progress); });
      });
      if (op === 'position.set') {
        var duration = integer(args.durationMs, undefined, 0, 9007199254740991);
        var position = integer(args.positionMs, undefined, 0, 9007199254740991);
        return editUser(args, function (user) {
          var watched = duration > 0 && (position >= duration * 0.95 || duration - position <= 10000);
          user.position = {positionMs: watched ? 0 : position, durationMs: duration, watched: watched};
          user.atMs = Date.now(); return user.position;
        });
      }
      if (op === 'history.remove') return editUser(args, function (user) { delete user.position; delete user.atMs; return {removed: true}; });
      if (op === 'settings.get') return settings({});
      if (op === 'settings.set') { if (!object(args.values)) throw data.error('INVALID'); return settings(args); }
      if (op === 'source.check') return source(args.sourceId).then(function (s) {
        var c = s.pendingConnection || s.connection;
        if (c.type !== 'XTREAM') throw data.error('UNSUPPORTED');
        return jsonObject(c, endpoint(c), task).then(function (result) {
          var info = result.user_info;
          if (!object(info) || String(info.auth) !== '1') throw data.error('UNSUPPORTED_SOURCE');
          function number(value) { var n = Number(value); return value != null && isFinite(n) && n >= 0 && Math.floor(n) === n ? n : null; }
          return {active: info.status == null ? null : info.status === 'Active', trial: info.is_trial == null ? null : String(info.is_trial) === '1',
            expiresAtEpochSeconds: number(info.exp_date), activeConnections: number(info.active_cons), maxConnections: number(info.max_connections)};
        });
      });
      if (op === 'source.select' || op === 'source.primary') {
        return (args.sourceId === null && op === 'source.select' ? Promise.resolve() : source(args.sourceId)).then(function () {
          return store.get('meta', 'scope');
        }).then(function (scope) {
          scope = scope || {}; scope[op === 'source.select' ? 'selected' : 'primaryId'] = args.sourceId;
          return store.put('meta', scope, 'scope');
        }).then(state);
      }
      if (op === 'source.add' || op === 'source.update') {
        return (op === 'source.update' ? source(args.sourceId) : store.sources().then(function (sources) {
          if (args.startup === true && sources.length === 1 && !sources[0].generation) return sources[0];
          if (sources.length >= 32) throw data.error('TOO_LARGE');
          return {id: data.id(), title: 'Источник', label: '', pending: true};
        })).then(function (s) {
          var oldConnection = s.pendingConnection || s.connection;
          if (own(args, 'title')) s.title = string(args.title).trim();
          if (own(args, 'label')) s.label = string(args.label);
          if (!s.title) throw data.error('INVALID');
          if (args.connection || args.url) {
            s.pendingConnection = connection(args.connection || {type: 'M3U', url: args.url}, oldConnection);
            s.pending = true;
          } else if (!oldConnection) throw data.error('INVALID');
          s.title = publicText(display(s.title, oldConnection), s);
          s.label = publicText(display(s.label, oldConnection), s);
          return store.put('sources', s).then(function () {
            if (!oldConnection) return store.get('meta', 'scope').then(function (scope) {
              if (!scope || !scope.primaryId) return store.put('meta', {primaryId: s.id, selected: s.id}, 'scope');
            });
          }).then(function () {
            if (!args.connection && !args.url) return;
            return importSource(s, task);
          }).then(function () { return publicSource(s); });
        });
      }
      if (op === 'source.refresh' || op === 'source.retry' || op === 'epg.refresh') {
        var selected = op === 'source.retry' && !own(args, 'sourceId') ? store.get('meta', 'scope').then(function (scope) {
          return source(scope && scope.primaryId).then(function (s) { return [s]; });
        }) : scopeSources(args.sourceId === null ? {} : args);
        return selected.then(function (sources) {
          // Explicit refresh-all ignores the current One selection.
          return args.sourceId === null ? store.sources() : sources;
        }).then(function (sources) {
          var failed;
          return sources.reduce(function (p, s) {
            return p.then(function () { return importSource(s, task, op === 'epg.refresh').catch(function (e) { failed = e; }); });
          }, Promise.resolve()).then(function () { if (failed) throw failed; return {savedAtMs: Date.now()}; });
        });
      }
      if (op === 'source.remove') {
        if (args.confirmed !== true) throw data.error('INVALID');
        return source(args.sourceId).then(function (s) {
          return store.transaction(['sources', 'meta', 'users', 'rows'], 'readwrite', function (tx) {
            tx.objectStore('sources').delete(s.id);
            tx.objectStore('meta').get('scope').onsuccess = function (e) {
              var scope = e.target.result || {};
              if (scope.selected === s.id) scope.selected = null;
              if (scope.primaryId === s.id) {
                tx.objectStore('sources').openCursor().onsuccess = function (event) {
                  var remaining = event.target.result;
                  scope.primaryId = remaining ? remaining.value.id : null;
                  tx.objectStore('meta').put(scope, 'scope');
                };
              } else tx.objectStore('meta').put(scope, 'scope');
            };
            ['rows', 'users'].forEach(function (name) {
              tx.objectStore(name).openCursor(root.IDBKeyRange.bound([s.id], [s.id, []])).onsuccess = function (e) {
                var cursor = e.target.result;
                if (cursor) { cursor.delete(); cursor.continue(); }
              };
            });
            tx.objectStore('meta').openCursor(root.IDBKeyRange.bound(['episodes', s.id], ['episodes', s.id, []])).onsuccess = function (e) {
              var cursor = e.target.result;
              if (cursor) { cursor.delete(); cursor.continue(); }
            };
          });
        }).then(function () { return {removed: true}; });
      }
      throw data.error('UNSUPPORTED');
    }
    function call(op, args, task) {
      if (args === undefined) args = {};
      if (!object(args)) return Promise.reject(data.error('INVALID'));
      if (op === 'hello' || op === 'capabilities') {
        var operations = {};
        root.FervoApiContract.operations.concat(supported).forEach(function (name) {
          operations[name] = !!(result.player && result.player.operations.indexOf(name) >= 0) || supported.indexOf(name) >= 0 || ['hello', 'capabilities', 'request.cancel'].indexOf(name) >= 0;
        });
        return Promise.resolve({version: 1, maxPage: 100, catalogKinds: ['live', 'movie', 'series'], operations: operations,
          network: {direct: true, corsRequired: true, requestHeaders: false, streamingRequired: true,
            streamingSupported: data.streamingSupported(), hardwareVerified: false}, searchMode: 'title-prefix'});
      }
      if (result.player && result.player.operations.indexOf(op) >= 0) return result.player.call(op, args, task);
      if (supported.indexOf(op) < 0) return Promise.reject(data.error('UNSUPPORTED'));
      task = task || {};
      var mutation = /^source\.(add|update|remove|refresh|retry|select|primary)$|^epg\.refresh$|^settings\.set$|^favorite\.set$|^position\.set$|^history\.remove$|^catalog\.episodes$/.test(op);
      function run() { if (task.cancelled) throw data.error('CANCELLED'); return operate(op, args, task); }
      if (!mutation) return ready.then(run);
      var importing = /^source\.(add|update|refresh|retry)$|^epg\.refresh$/.test(op);
      if (importing && busy) return Promise.reject(data.error('BUSY'));
      if (importing) busy = true;
      var pending = queue.then(run);
      queue = pending.then(function () {}, function () {});
      return pending.then(function (value) { if (importing) busy = false; return value; }, function (e) { if (importing) busy = false; throw e; });
    }
    var result = {
      call: call,
      // Only a trusted playback adapter may resolve a URL. Never return this object through reply().
      media: function (ref) { return ready.then(function () { return resolve(ref); }).then(function (row) { return {key: row.kind === 'live' ? null : ref, live: row.kind === 'live', source: {src: row.url}}; }); },
      reply: function (raw) {
        var request;
        try { if (typeof raw !== 'string' || raw.length > 8192) return Promise.resolve(null); request = JSON.parse(raw); } catch (e) { return Promise.resolve(null); }
        if (!object(request) || typeof request.id !== 'string' || !/^[0-9]{1,10}$/.test(request.id)) return Promise.resolve(null);
        var response = {v: 1, id: request.id}, task = {};
        var pending;
        if (request.v !== 1) pending = Promise.reject(data.error('VERSION'));
        else if (!object(request.args) || typeof request.op !== 'string' || tasks[request.id]) pending = Promise.reject(data.error('INVALID'));
        else if (request.op === 'request.cancel') {
          if (typeof request.args.id !== 'string' || !/^[0-9]{1,10}$/.test(request.args.id) || request.args.id === request.id) {
            pending = Promise.reject(data.error('INVALID'));
          } else {
            var target = tasks[request.args.id];
            if (target && !target.committing) { target.cancelled = true; if (target.abort) target.abort(); }
            pending = Promise.resolve({cancelled: !!target && !target.committing});
          }
        } else { tasks[request.id] = task; pending = call(request.op, request.args, task); }
        return pending.then(function (value) { response.value = value; }, function (e) {
          var code = e.code || 'UNAVAILABLE';
          response.error = /^(VERSION|UNSUPPORTED|INVALID|UNKNOWN_REF|CANCELLED|UNAVAILABLE)$/.test(code) ? code :
            /^UNSUPPORTED/.test(code) || code === 'NETWORK_CORS_TLS' ? 'UNSUPPORTED' : 'UNAVAILABLE';
          if (response.error !== code) response.reason = code;
        }).then(function () {
          if (tasks[request.id] === task) delete tasks[request.id];
          return JSON.stringify(response);
        });
      }
    };
    return result;
  };
}(window));
