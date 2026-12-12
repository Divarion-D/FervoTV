(function (root, factory) {
  'use strict';
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.FervoLive = factory();
}(this, function () {
  'use strict';
  function create(data, api) {
    var epoch = 0, filter = 'all', next = null, loading = false, notify = function () {};
    var playerQueue = Promise.resolve(), intent = 0, polling = false, state = {ref: null, generation: 0};
    data.liveCategories = [];
    function request(offset, chosen) {
      var args = {kind: 'live', offset: offset, limit: 100};
      if (chosen.indexOf('category:') === 0) args.categoryRef = chosen.slice(9);
      return api.call(chosen === 'favorites' ? 'favorite.list' : 'catalog.list', args);
    }
    function rows(page) {
      return page.items.map(function (row) {
        return {id: row.ref, ref: row.ref, sourceId: row.sourceId, title: row.title,
          number: row.number, category: row.category, favorite: row.favorite,
          favoriteGroup: row.favoriteGroup, logo: row.logo, programmes: [], tone: 'gold', source: {}};
      });
    }
    function load(chosen, more, stale) {
      if (more && (loading || next === null)) return Promise.resolve();
      var ticket = more ? epoch : ++epoch;
      var wanted = chosen || filter, offset = more ? next : 0;
      loading = true;
      return Promise.all([request(offset, wanted), more ? Promise.resolve({items: data.liveCategories, nextOffset: live.nextCategory}) : api.call('catalog.categories', {kind: 'live', offset: 0, limit: 100})]).then(function (values) {
        if (ticket !== epoch) return;
        var page = values[0];
        data.catalogs.channels = more ? data.catalogs.channels.concat(rows(page)) : rows(page);
        data.liveCategories = values[1].items;
        live.nextCategory = values[1].nextOffset;
        filter = wanted;
        live.currentFilter = wanted;
        next = page.nextOffset;
        loading = false;
        notify({stale: stale});
        return page;
      }, function (error) { if (ticket === epoch) loading = false; throw error; });
    }
    // Serialize presentation with open: rapid focus changes must not present an older channel last.
    function command(run) {
      var result = playerQueue.then(run);
      playerQueue = result.catch(function () {});
      return result;
    }
    function accept(value) { state = value; return value; }
    function recover(error) {
      if (error.code !== 'UNKNOWN_REF') throw error;
      return live.close().catch(function () {}).then(function () { return load(filter, false, true); })
        .then(function () { throw error; }, function () { throw error; });
    }
    var live = {
      currentFilter: 'all',
      load: function (chosen) { return load(chosen, false); },
      more: function () { return load(filter, true); },
      hasMore: function () { return next !== null; },
      onChange: function (fn) { notify = fn; },
      moreCategories: function () {
        var ticket = epoch;
        return api.call('catalog.categories', {kind: 'live', offset: live.nextCategory, limit: 100}).then(function (page) {
          if (ticket !== epoch) return;
          data.liveCategories = data.liveCategories.concat(page.items);
          live.nextCategory = page.nextOffset;
          notify();
        });
      },
      open: function (ref, mode, bounds) {
        var ticket = ++intent;
        return command(function () {
          if (ticket !== intent) return state;
          return api.call('player.open', {ref: ref}).then(accept).then(function () {
            if (ticket !== intent) return state;
            return api.call('player.present', {mode: mode, bounds: bounds}).then(accept);
          });
        }).catch(recover);
      },
      close: function () { ++intent; return command(function () { return api.call('player.close').then(accept); }); },
      state: function () { return state; },
      poll: function () {
        if (polling) return Promise.resolve(state);
        polling = true;
        return command(function () { return api.call('player.state').then(accept); }).then(function (value) {
          polling = false; return value;
        }, function (error) { polling = false; throw error; });
      },
      pause: function (paused) { return command(function () { return api.call('player.setPaused', {paused: paused}).then(accept); }); }
    };
    data.setFavorite = function (ref, enabled) {
      return api.call('favorite.set', {ref: ref, enabled: enabled}).then(function () {
        var row = data.item('channels', ref);
        data.catalogs.channels.forEach(function (item) {
          if (item.ref === ref || (row && row.favoriteGroup && row.favoriteGroup === item.favoriteGroup)) item.favorite = enabled;
        });
        notify();
        return enabled;
      }).catch(recover);
    };
    data.live = live;
    return live;
  }
  return {create: create};
}));
