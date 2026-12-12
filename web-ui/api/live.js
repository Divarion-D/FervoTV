(function (root, factory) {
  'use strict';
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.FervoLive = factory();
}(this, function () {
  'use strict';
  function create(data, api) {
    var epoch = 0, filter = 'all', next = null, loading = false, dirty = false, notify = function () {};
    var categoryEpoch = 0, categoryRequest = null, categoriesLoaded = false;
    var playerQueue = Promise.resolve(), intent = 0, polling = false, state = {ref: null, generation: 0};
    var collections = {search: {items: [], query: null}, favorites: {items: [], query: null}};
    var originalItem = data.item;
    data.liveCategories = [];
    function request(offset, chosen) {
      var args = {kind: 'live', offset: offset, limit: 100};
      if (chosen.indexOf('category:') === 0) args.categoryRef = chosen.slice(9);
      return api.call(chosen === 'favorites' ? 'favorite.list' : 'catalog.list', args);
    }
    function rows(page) {
      return page.items.map(function (row) {
        var item = data.item('channels', row.ref) || {};
        var values = {id: row.ref, ref: row.ref, sourceId: row.sourceId, title: row.title,
          number: row.number, category: row.category, favorite: row.favorite,
          favoriteGroup: row.favoriteGroup, logo: row.logo, programmes: [], tone: 'gold', source: {}};
        Object.keys(values).forEach(function (key) { item[key] = values[key]; });
        return item;
      });
    }
    data.item = function (kind, id) {
      if (kind === 'channels') {
        var lists = [live.items, collections.search.items, collections.favorites.items, data.catalogs.channels];
        for (var i = 0; i < lists.length; i++) {
          for (var j = 0; j < lists[i].length; j++) if (lists[i][j].id === id) return lists[i][j];
        }
      }
      return originalItem.call(data, kind, id);
    };
    function categories(more) {
      if (categoryRequest) return categoryRequest;
      if (more ? live.nextCategory === null : categoriesLoaded) return Promise.resolve();
      var ticket = categoryEpoch;
      var pending = api.call('catalog.categories', {kind: 'live', offset: more ? live.nextCategory : 0, limit: 100}).then(function (page) {
        if (ticket !== categoryEpoch) return;
        data.liveCategories = more ? data.liveCategories.concat(page.items) : page.items;
        live.nextCategory = page.nextOffset;
        categoriesLoaded = true;
        if (more) notify({categories: true});
      });
      categoryRequest = pending.then(function (value) {
        if (categoryRequest === result) categoryRequest = null;
        return value;
      }, function (error) { if (categoryRequest === result) categoryRequest = null; throw error; });
      var result = categoryRequest;
      return result;
    }
    function load(chosen, more, stale, playerIntent) {
      if (more && loading) return Promise.resolve();
      if (more && dirty) more = false;
      if (more && (loading || next === null)) return Promise.resolve();
      var ticket = more ? epoch : ++epoch;
      var wanted = chosen || filter, offset = more ? next : 0;
      loading = true;
      return Promise.all([request(offset, wanted), categories(false)]).then(function (values) {
        if (ticket !== epoch || (playerIntent !== undefined && playerIntent !== intent)) {
          if (ticket === epoch) loading = false;
          return;
        }
        var page = values[0];
        live.items = more ? live.items.concat(rows(page)) : rows(page);
        if (wanted === 'all') data.catalogs.channels = live.items;
        filter = wanted;
        live.currentFilter = wanted;
        next = page.nextOffset;
        dirty = false;
        loading = false;
        data.catalogAvailable = true;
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
    function recover(error, owner) {
      if (error.code !== 'UNKNOWN_REF' || owner !== intent) throw error;
      var closing = live.close(), recoveryIntent = intent;
      return closing.catch(function () {}).then(function () {
        if (recoveryIntent !== intent) throw error;
        return load(filter, false, true, recoveryIntent);
      }).then(function () { throw error; }, function () { throw error; });
    }
    var live = {
      items: [], collections: collections, currentFilter: 'all', nextCategory: null,
      load: function (chosen) { return load(chosen, false); },
      more: function () { return load(filter, true); },
      hasMore: function () { return dirty || next !== null; },
      onChange: function (fn) { notify = fn; },
      moreCategories: function () { return categories(true); },
      collect: function (name, query, more, refresh) {
        var cache = collections[name];
        query = name === 'search' ? (query || '').trim() : '';
        if (more && cache.pending) return cache.pending;
        if (more && cache.dirty) { more = false; refresh = true; }
        if (!more && !refresh && cache.query === query) return cache.pending || Promise.resolve();
        if (more && (cache.pending || cache.nextOffset === null)) return cache.pending || Promise.resolve();
        var ticket = {}, offset = more ? cache.nextOffset : 0;
        cache.ticket = ticket;
        if (cache.query !== query) cache.items = [];
        cache.query = query;
        if (name === 'search' && !query) { cache.nextOffset = null; cache.pending = null; return Promise.resolve(); }
        var args = {kind: 'live', offset: offset, limit: 100};
        if (name === 'search') args.query = query;
        cache.pending = api.call(name === 'search' ? 'search.list' : 'favorite.list', args).then(function (page) {
          if (collections[name] !== cache || cache.ticket !== ticket) return;
          cache.items = more ? cache.items.concat(rows(page)) : rows(page);
          cache.nextOffset = page.nextOffset;
          cache.dirty = false;
          cache.pending = null;
          notify({collection: name});
          return page;
        }, function (error) {
          if (collections[name] === cache && cache.ticket === ticket) {
            cache.pending = null; cache.dirty = true; notify({collection: name});
          }
          throw error;
        });
        return cache.pending;
      },
      invalidate: function () {
        ++epoch; ++categoryEpoch;
        loading = false; next = null; dirty = false; categoryRequest = null; categoriesLoaded = false;
        live.items = []; live.currentFilter = filter = 'all'; live.nextCategory = null;
        data.liveCategories = []; data.catalogs.channels = []; data.catalogAvailable = false;
        Object.keys(collections).forEach(function (name) { collections[name] = {items: [], query: null}; });
        live.close().catch(function () {});
        notify({stale: true});
      },
      open: function (ref, mode, bounds, muted) {
        var ticket = ++intent;
        return command(function () {
          if (ticket !== intent) return state;
          var args = {ref: ref};
          if (typeof muted === 'boolean') args.muted = muted;
          return api.call('player.open', args).then(accept).then(function () {
            if (ticket !== intent) return state;
            return api.call('player.present', {mode: mode, bounds: bounds}).then(accept);
          });
        }).catch(function (error) { return recover(error, ticket); });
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
      var owner = epoch;
      return api.call('favorite.set', {ref: ref, enabled: enabled}).then(function () {
        var row = data.item('channels', ref);
        [live.items, data.catalogs.channels, collections.search.items, collections.favorites.items].forEach(function (list) {
          list.forEach(function (item) {
            if (item.ref === ref || (row && row.favoriteGroup && row.favoriteGroup === item.favoriteGroup)) item.favorite = enabled;
          });
        });
        var refreshes = [];
        if (filter === 'favorites') { dirty = true; refreshes.push(load(filter, false)); }
        if (collections.favorites.query !== null) {
          collections.favorites.dirty = true;
          refreshes.push(live.collect('favorites', '', false, true));
        }
        notify();
        return Promise.all(refreshes).then(function () { return enabled; });
      }).catch(function (error) {
        if (error.code !== 'UNKNOWN_REF' || owner !== epoch) throw error;
        return load(filter, false, true).then(function () { throw error; }, function () { throw error; });
      });
    };
    data.live = live;
    return live;
  }
  return {create: create};
}));
