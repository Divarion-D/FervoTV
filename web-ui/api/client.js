(function (root, factory) {
  'use strict';
  if (typeof module === 'object' && module.exports) module.exports = factory(require('./contract.js'));
  else root.FervoApi = factory(root.FervoApiContract);
}(this, function (contract) {
  'use strict';
  function failure(code) { var error = new Error(code); error.code = code; return error; }
  function create(send, options) {
    options = options || {};
    var pending = Object.create(null), sequence = 0, closed = false, listeners = [];
    function finish(id, reply) {
      var entry = pending[id];
      if (!entry) return;
      delete pending[id];
      clearTimeout(entry.timer);
      if (reply.error) entry.reject(failure(reply.error)); else entry.resolve(reply.value);
    }
    function call(op, args) {
      var id = String(++sequence), promise;
      promise = new Promise(function (resolve, reject) {
        if (closed) { reject(failure('UNAVAILABLE')); return; }
        if (contract.operations.indexOf(op) < 0) { reject(failure('UNSUPPORTED')); return; }
        if (sequence > 9999999999 || (args !== undefined && (args === null || typeof args !== 'object' || Array.isArray(args)))) {
          reject(failure('INVALID')); return;
        }
        var raw;
        try { raw = JSON.stringify({v: contract.version, id: id, op: op, args: args || {}}); }
        catch (error) { reject(failure('INVALID')); return; }
        if (raw.length > contract.maxRequest) { reject(failure('TOO_LARGE')); return; }
        pending[id] = {resolve: resolve, reject: reject, timer: setTimeout(function () {
          finish(id, {error: 'TIMEOUT'});
        }, options.timeoutMs || 15000)};
        try { send(raw); } catch (error) { finish(id, {error: 'UNAVAILABLE'}); }
      });
      promise.id = id;
      promise.cancel = function () {
        if (!pending[id]) return Promise.resolve({cancelled: false});
        // Keep the original pending until the host confirms completion or cancellation.
        return call('request.cancel', {id: id});
      };
      return promise;
    }
    return {
      call: call,
      receive: function (raw) {
        var reply;
        try { reply = typeof raw === 'string' ? JSON.parse(raw) : raw; } catch (error) { return; }
        if (!reply || reply.v !== contract.version) return;
        if (reply.event && contract.events.indexOf(reply.event) >= 0 && typeof reply.subscription === 'string' &&
            typeof reply.sequence === 'number' && reply.sequence >= 0 && reply.sequence <= 9007199254740991 &&
            Math.floor(reply.sequence) === reply.sequence && reply.value && typeof reply.value === 'object') {
          listeners.slice().forEach(function (listener) { listener(reply); });
          return;
        }
        if (typeof reply.id !== 'string' || !Object.prototype.hasOwnProperty.call(pending, reply.id)) return;
        if (typeof reply.error !== 'string' && !Object.prototype.hasOwnProperty.call(reply, 'value')) return;
        finish(reply.id, reply);
      },
      onEvent: function (listener) {
        listeners.push(listener);
        return function () { var i = listeners.indexOf(listener); if (i >= 0) listeners.splice(i, 1); };
      },
      dispose: function () {
        closed = true;
        Object.keys(pending).forEach(function (id) { finish(id, {error: 'UNAVAILABLE'}); });
        listeners = [];
      }
    };
  }
  // Bind to the existing data object; render functions keep consuming its catalogues.
  function connect(data, client) {
    var locations = Object.create(null), selections = Object.create(null), displayed = Object.create(null);
    data.connected = true;
    data.catalogs.channels = [];
    data.catalogs.movies = [];
    data.catalogs.series = [];
    data.home = {feature: null, picks: []};
    data.api = client;
    function loadPage(args, owner) {
      if (args !== undefined && (args === null || typeof args !== 'object' || Array.isArray(args))) {
        return Promise.reject(failure('INVALID'));
      }
      var request = {};
      Object.keys(args || {}).forEach(function (key) { request[key] = args[key]; });
      var kind = request.kind === undefined ? 'live' : request.kind;
      if (typeof kind !== 'string') return Promise.reject(failure('INVALID'));
      var name = {live: 'channels', movie: 'movies', series: 'series'}[kind];
      if (typeof name !== 'string') return Promise.reject(failure('UNSUPPORTED'));
      var key;
      try { key = JSON.stringify([kind, request.sourceId, request.query === undefined ? '' : request.query]); }
      catch (error) { return Promise.reject(failure('INVALID')); }
      var offset = request.offset || 0;
      var selection = selections[name];
      if (owner) {
        if (selection !== owner) return Promise.reject(failure('CANCELLED'));
      } else if (!selection || selection.key !== key || !offset) {
        selection = selections[name] = {key: key};
      }
      return client.call('catalog.list', request).then(function (page) {
        if (selections[name] !== selection) throw failure('CANCELLED');
        var rows = page.items.map(function (row) {
          return {id: row.ref, ref: row.ref, sourceId: row.sourceId, title: row.title,
            number: row.number, category: row.category, favorite: row.favorite, programmes: [], tone: 'gold'};
        });
        var cache = displayed[name];
        var replacing = !cache || cache.key !== key;
        if (replacing) {
          data.catalogs[name].forEach(function (row) { delete locations[row.ref]; });
          cache = {key: key, rows: Object.create(null), catalog: [], end: 0};
        }
        var firstPage = !offset && !owner;
        var append = !firstPage && !replacing && offset === cache.end;
        if (firstPage && !replacing) {
          Object.keys(cache.rows).forEach(function (position) {
            var location = locations[cache.rows[position].ref];
            if (!location || location.selection !== selection || location.position !== Number(position)) {
              if (location && location.position === Number(position)) delete locations[cache.rows[position].ref];
              delete cache.rows[position];
            }
          });
        }
        rows.forEach(function (row, index) {
          var previous = cache.rows[offset + index];
          var location = previous && locations[previous.ref];
          if (location && location.position === offset + index) delete locations[previous.ref];
          cache.rows[offset + index] = row;
          locations[row.ref] = {request: request, selection: selection, name: name, position: offset + index};
        });
        if (append) {
          cache.catalog.push.apply(cache.catalog, rows);
          cache.end = offset + rows.length;
        } else {
          if (page.nextOffset === null) {
            Object.keys(cache.rows).forEach(function (position) {
              if (Number(position) >= offset + rows.length) {
                var location = locations[cache.rows[position].ref];
                if (location && location.position === Number(position)) delete locations[cache.rows[position].ref];
                delete cache.rows[position];
              }
            });
          }
          var positions = Object.keys(cache.rows).sort(function (a, b) { return Number(a) - Number(b); });
          cache.catalog = positions.map(function (position) { return cache.rows[position]; });
          cache.end = positions.length ? Number(positions[positions.length - 1]) + 1 : 0;
        }
        displayed[name] = cache;
        data.catalogs[name] = cache.catalog;
        return page;
      });
    }
    function action(op, args) {
      var location = locations[args.ref];
      var owner = location && selections[location.name];
      var pending = client.call(op, args);
      var result = pending.catch(function (error) {
        if (error.code !== 'UNKNOWN_REF' || !owner || owner.key !== location.selection.key || selections[location.name] !== owner) throw error;
        // A changed catalogue may put another channel at this offset: refresh, then require a new user action.
        return loadPage(location.request, owner).then(function () { throw error; }, function () { throw error; });
      });
      result.id = pending.id;
      result.cancel = pending.cancel;
      return result;
    }
    data.loadPage = function (args) { return loadPage(args); };
    data.setFavorite = function (ref, enabled) { return action('favorite.set', {ref: ref, enabled: enabled}); };
    data.openPlayer = function (ref) { return action('player.open', {ref: ref}); };
    return data;
  }
  return {create: create, connect: connect};
}));
