(function (root, factory) {
  'use strict';
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.FervoLive = factory();
}(this, function () {
  'use strict';
  function create(data, api) {
    data.api = api;
    var epoch = 0, filter = 'all', next = null, loading = false, dirty = false, notify = function () {};
    var categoryEpoch = 0, categoryRequest = null, categoriesLoaded = false;
    var playerQueue = Promise.resolve(), intent = 0, polling = false, state = {ref: null, generation: 0};
    var collections = {search: {items: [], query: null}, favorites: {items: [], query: null}};
    var favoriteVersion = 0, favoriteChanges = Object.create(null);
    var sourceVersion = 0, categoryPages = new WeakMap(), selectedCategory = null, guideSnapshots = new Map();
    var originalItem = data.item;
    data.liveCategories = [];
    function request(offset, chosen) {
      if (chosen === 'category:missing') return Promise.resolve({items: [], nextOffset: null, categoryMissing: true});
      var args = {kind: 'live', offset: offset, limit: 100};
      if (chosen.indexOf('category:') === 0) args.categoryRef = chosen.slice(9);
      return api.call(chosen === 'favorites' ? 'favorite.list' : 'catalog.list', args);
    }
    function categoryPage(offset) {
      return api.call('catalog.categories', {kind: 'live', offset: offset, limit: 100}).then(function (page) {
        page.items.forEach(function (row) { categoryPages.set(row, offset); });
        return page;
      });
    }
    function scanCategories(current, offset, items) {
      return categoryPage(offset).then(function (page) {
        if (!current()) return null;
        items = items.concat(page.items);
        if (page.nextOffset !== null) {
          if (!Number.isSafeInteger(page.nextOffset) || page.nextOffset <= offset || !page.items.length) throw new Error('INVALID_PAGE');
          return scanCategories(current, page.nextOffset, items);
        }
        return {items: items};
      });
    }
    function categoryIdentity(row, previous, items, complete) {
      if (!row) return null;
      var matches = (items || data.liveCategories).filter(function (item) {
        return item.sourceId === row.sourceId && item.title === row.title;
      });
      if (complete === undefined) complete = categoriesLoaded && live.nextCategory === null;
      var unique = row.unique === undefined ? (previous ? previous.unique : null) : row.unique;
      if (matches.length > 1) unique = false;
      else if (complete && matches.some(function (item) { return item.ref === row.ref; })) unique = true;
      return {ref: row.ref, sourceId: row.sourceId, title: row.title, unique: unique};
    }
    function categoryFromList(identity, items, current, complete) {
      var matches = items.filter(function (row) { return identity && row.sourceId === identity.sourceId && row.title === identity.title; });
      var candidate = matches.filter(function (row) { return row.ref === identity.ref; })[0] ||
        (identity && identity.unique === true && complete && matches.length === 1 ? matches[0] : null);
      if (!candidate) return Promise.resolve(null);
      return categoryPage(categoryPages.get(candidate) || 0).then(function (page) {
        if (!current()) return null;
        var fresh = page.items.filter(function (row) { return row.sourceId === identity.sourceId && row.title === identity.title; });
        return fresh.filter(function (row) { return row.ref === candidate.ref; })[0] ||
          (identity.unique === true && complete && matches.length === 1 && fresh.length === 1 ? fresh[0] : null);
      });
    }
    function replaceCategory(items, identity, fresh) {
      var known = items.filter(function (row) { return row.sourceId === identity.sourceId && row.title === identity.title; });
      return items.map(function (row) {
        return row.ref === identity.ref || (known.length === 1 && row === known[0]) ? fresh : row;
      });
    }
    function renewCategory(identity, current) {
      if (!identity) return Promise.resolve(null);
      identity = categoryIdentity(identity);
      // Use the confirmed ref before a full scan can evict it from the native registry.
      return categoryFromList(identity, data.liveCategories, current, false).then(function (fresh) {
        if (!current()) return null;
        if (fresh) return fresh;
        return scanCategories(current, 0, []).then(function (page) {
          if (!page || !current()) return null;
          data.liveCategories = page.items;
          ++categoryEpoch; categoryRequest = null; categoriesLoaded = true; live.nextCategory = null;
          identity = categoryIdentity(identity, null, page.items, true);
          return categoryFromList(identity, page.items, current, true);
        });
      }).then(function (fresh) {
        if (!fresh || !current()) return null;
        data.liveCategories = replaceCategory(data.liveCategories, identity, fresh);
        return categoryIdentity(fresh, identity);
      });
    }
    function rows(page, version) {
      return page.items.map(function (row) {
        var item = data.item('channels', row.ref) || {};
        var change = favoriteChanges[row.favoriteGroup];
        var values = {id: row.ref, ref: row.ref, sourceId: row.sourceId, title: row.title,
          number: row.number, category: row.category, favorite: change && change.version > version ? change.enabled : row.favorite,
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
      var guideItem = null;
      if (kind === 'channels') guideSnapshots.forEach(function (view) {
        view.rows.forEach(function (row) { if (row.id === id) guideItem = row; });
      });
      return guideItem || originalItem.call(data, kind, id);
    };
    function categories(more) {
      if (categoryRequest) return categoryRequest;
      if (more ? live.nextCategory === null : categoriesLoaded) return Promise.resolve();
      var ticket = categoryEpoch;
      var pending = categoryPage(more ? live.nextCategory : 0).then(function (page) {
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
    function refreshCategories() {
      var ticket = ++categoryEpoch, wanted = Math.max(100, data.liveCategories.length);
      function read(offset, items) {
        return categoryPage(offset).then(function (page) {
          if (ticket !== categoryEpoch) return;
          items = items.concat(page.items);
          if (page.nextOffset !== null && items.length < wanted) return read(page.nextOffset, items);
          data.liveCategories = items;
          live.nextCategory = page.nextOffset;
          categoriesLoaded = true;
        });
      }
      var result = read(0, []).then(function () {
        if (categoryRequest === result) categoryRequest = null;
      }, function (error) { if (categoryRequest === result) categoryRequest = null; throw error; });
      categoryRequest = result;
      return result;
    }
    function referenceGuard() {
      var ticket = epoch, items = live.items, categoryRows = data.liveCategories;
      var search = collections.search.ticket, searchRows = collections.search.items;
      var favorites = collections.favorites.ticket, favoriteRows = collections.favorites.items;
      return function () {
        return ticket === epoch && items === live.items && categoryRows === data.liveCategories &&
          search === collections.search.ticket && searchRows === collections.search.items &&
          favorites === collections.favorites.ticket && favoriteRows === collections.favorites.items;
      };
    }
    function load(chosen, more, stale, playerIntent, refresh) {
      if (more && loading) return Promise.resolve();
      if (more && dirty) more = false;
      if (more && (loading || next === null)) return Promise.resolve();
      var ticket = more ? epoch : ++epoch;
      var wanted = chosen || filter, offset = more ? next : 0;
      var category = wanted.indexOf('category:') === 0;
      var identity = category && categoryIdentity((wanted === filter && selectedCategory) || data.liveCategories.filter(function (row) { return row.ref === wanted.slice(9); })[0]);
      var version = favoriteVersion;
      loading = true;
      var reading = category ? null : request(offset, wanted);
      var categoryRead = refresh ? refreshCategories() : categories(false);
      if (category) reading = categoryRead.then(function () {
        return renewCategory(identity, function () { return ticket === epoch; });
      }).then(function (fresh) {
        if (ticket !== epoch) return null;
        wanted = fresh ? 'category:' + fresh.ref : 'category:missing';
        if (fresh) {
          identity = categoryIdentity(fresh, identity);
          if (live.nextCategory !== null && identity.unique === true) identity.unique = null;
          if (selectedCategory && (!chosen || chosen === filter)) selectedCategory.unique = identity.unique;
        }
        return request(offset, wanted);
      });
      return Promise.all([reading, categoryRead]).then(function (values) {
        if (ticket !== epoch || (playerIntent !== undefined && playerIntent !== intent)) {
          if (ticket === epoch) { loading = false; dirty = true; }
          return;
        }
        var page = values[0];
        if (page.categoryMissing) more = false;
        live.items = more ? live.items.concat(rows(page, version)) : rows(page, version);
        if (wanted === 'all') data.catalogs.channels = live.items;
        filter = wanted;
        selectedCategory = category && !page.categoryMissing ? identity : null;
        live.currentFilter = wanted;
        next = page.nextOffset;
        dirty = false;
        loading = false;
        live.readError = false;
        data.catalogAvailable = true;
        notify({stale: stale, categoryMissing: !!page.categoryMissing});
        return page;
      }, function (error) {
        if (ticket === epoch) {
          loading = false; dirty = dirty || (!more && wanted === filter); live.readError = true; notify({readError: true, stale: stale});
        }
        throw error;
      });
    }
    // Serialize presentation with open: rapid focus changes must not present an older channel last.
    function command(run) {
      var result = playerQueue.then(run);
      playerQueue = result.catch(function () {});
      return result;
    }
    function accept(value) {
      if (value.generation >= state.generation) state = value;
      return state;
    }
    function selection(ref, name) {
      if (!collections[name] && !live.items.some(function (item) { return item.ref === ref; })) {
        name = Object.keys(collections).filter(function (key) {
          return collections[key].items.some(function (item) { return item.ref === ref; });
        })[0];
      }
      var cache = collections[name];
      return cache ? {name: name, cache: cache, ticket: cache.ticket, query: cache.query,
        offset: Math.max(0, Math.floor(cache.items.map(function (item) { return item.ref; }).indexOf(ref) / 100) * 100)} : {epoch: epoch, filter: filter};
    }
    function current(selected) {
      return selected.cache ? collections[selected.name] === selected.cache && selected.cache.ticket === selected.ticket : epoch === selected.epoch;
    }
    function reloadSelection(selected, playerIntent) {
      if (!current(selected)) return Promise.resolve();
      return selected.cache ? live.collect(selected.name, selected.query, false, true, playerIntent, selected.offset) :
        load(selected.filter, false, true, playerIntent);
    }
    function recover(error, owner, selected) {
      if (error.code !== 'UNKNOWN_REF' || owner !== intent || !current(selected)) throw error;
      var closing = live.close(), recoveryIntent = intent;
      return closing.catch(function () {}).then(function () {
        if (recoveryIntent !== intent) throw error;
        return reloadSelection(selected, recoveryIntent);
      }).then(function () { throw error; }, function () { throw error; });
    }
    var live = {
      items: [], collections: collections, currentFilter: 'all', nextCategory: null,
      load: function (chosen) { return load(chosen, false, false, undefined, categoriesLoaded && (!chosen || chosen === filter)); },
      referenceGuard: referenceGuard,
      guideSelection: function () {
        var view = {rows: live.items.slice(), filter: filter, category: selectedCategory};
        var old = guideSnapshots.get(filter);
        if (filter !== 'all' && (!old || old.rows.length <= view.rows.length)) guideSnapshots.set(filter, view);
        return view;
      },
      refreshReferences: function (guideDepth, guideCategories, guideAllDepth) {
        if (loading) return Promise.resolve();
        guideDepth = guideDepth || 0; guideCategories = guideCategories || [];
        var current = referenceGuard(), chosen = filter, version = favoriteVersion;
        var category = chosen.indexOf('category:') === 0;
        var identity = category && categoryIdentity(selectedCategory || data.liveCategories.filter(function (row) { return row.ref === chosen.slice(9); })[0]);
        var chosenNow = chosen;
        function read(chosen, wanted, offset, items) {
          return request(offset, chosen).then(function (page) {
            if (!current() || loading) return null;
            if (page.nextOffset !== null && (!Number.isSafeInteger(page.nextOffset) || page.nextOffset <= offset || !page.items.length)) throw new Error('INVALID_PAGE');
            items = items.concat(page.items);
            if (page.nextOffset !== null && items.length < wanted) return read(chosen, wanted, page.nextOffset, items);
            return {items: items, nextOffset: page.nextOffset};
          });
        }
        var freshCategories = category || guideCategories.length ? scanCategories(function () { return current() && !loading; }, 0, []) : Promise.resolve(null);
        function readCategory(identity, depth) {
          return freshCategories.then(function (page) {
            if (!page || !current() || loading) return null;
            identity = categoryIdentity(identity, null, page.items, true);
            return categoryFromList(identity, page.items, function () { return current() && !loading; }, true).then(function (fresh) {
              if (!current() || loading) return null;
              if (!fresh) return {items: [], nextOffset: null, categoryMissing: true, categoryFilter: 'category:missing'};
              page.items = replaceCategory(page.items, identity, fresh);
              return read('category:' + fresh.ref, depth, 0, []).then(function (result) {
                if (result) { result.categoryFilter = 'category:' + fresh.ref; result.categoryIdentity = categoryIdentity(fresh, identity, page.items, true); }
                return result;
              });
            });
          });
        }
        var selectedDepth = Math.max(100, live.items.length);
        guideCategories.forEach(function (guide) { if (guide.filter === chosen) selectedDepth = Math.max(selectedDepth, guide.depth); });
        var selectedRead = category ? readCategory(identity, selectedDepth) :
          chosen === 'all' ? Promise.resolve(null) : read(chosen, Math.max(selectedDepth, guideDepth), 0, []);
        var categoryGuides = Promise.all(guideCategories.map(function (guide) {
          return guide.filter === chosen ? selectedRead : readCategory(guide.category, guide.depth);
        }));
        var guideFavorites = !guideDepth ? Promise.resolve(null) : chosen === 'favorites' ? selectedRead : read('favorites', guideDepth, 0, []);
        return Promise.all([read('all', Math.max(100, data.catalogs.channels.length, guideAllDepth || 0), 0, []), selectedRead, freshCategories, guideFavorites, categoryGuides]).then(function (pages) {
          if (!current() || loading || !pages[0] || (chosen !== 'all' && !pages[1]) || pages[4].some(function (page) { return !page; })) return;
          var selected = chosen === 'all' ? pages[0] : pages[1];
          Object.keys(collections).forEach(function (name) {
            collections[name] = {items: [], query: collections[name].query, invalidated: true, dirty: true, nextOffset: 0};
          });
          guideSnapshots = new Map();
          data.catalogs.channels = rows(pages[0], version);
          live.items = chosen === 'all' ? data.catalogs.channels : rows(selected, version);
          if (pages[3]) collections.favorites = {items: rows(pages[3], version), query: '', nextOffset: pages[3].nextOffset};
          if (pages[2]) {
            data.liveCategories = pages[2].items;
            ++categoryEpoch; categoryRequest = null; categoriesLoaded = true; live.nextCategory = null;
          }
          if (category) {
            chosenNow = selected.categoryFilter;
            selectedCategory = selected.categoryIdentity || null;
          }
          pages[4].forEach(function (page, index) {
            var view = {rows: rows(page, version), filter: page.categoryFilter, category: page.categoryIdentity};
            guideSnapshots.set(guideCategories[index].filter, view);
            guideSnapshots.set(view.filter, view);
          });
          filter = live.currentFilter = chosenNow;
          next = selected.nextOffset; dirty = false; live.readError = false; data.catalogAvailable = true;
          ++epoch;
          notify({references: true});
          selected.previousFilter = chosen; selected.guides = guideSnapshots;
          return selected;
        }, function (error) { if (current() && !loading) throw error; });
      },
      more: function () { return load(filter, true); },
      hasMore: function () { return dirty || next !== null; },
      onChange: function (fn) { notify = fn; },
      moreCategories: function () { return categories(true); },
      collect: function (name, query, more, refresh, playerIntent, refreshOffset) {
        var cache = collections[name];
        query = name === 'search' ? (query || '').slice(0, 256).trim() : '';
        if (more && cache.pending) return cache.pending;
        if (more && cache.dirty) { more = false; refresh = true; }
        if (!more && !refresh && !cache.invalidated && cache.query === query) return cache.pending || Promise.resolve();
        if (more && (cache.pending || cache.nextOffset === null)) return cache.pending || Promise.resolve();
        var ticket = {}, offset = more ? cache.nextOffset : 0;
        var version = favoriteVersion;
        var through = more ? offset : (refreshOffset || 0);
        cache.ticket = ticket;
        cache.invalidated = false;
        if (cache.query !== query) cache.items = [];
        cache.query = query;
        if (name === 'search' && !query) { cache.nextOffset = null; cache.pending = null; return Promise.resolve(); }
        function latest() { return collections[name] === cache && cache.ticket === ticket; }
        function wanted() { return latest() && (playerIntent === undefined || playerIntent === intent); }
        function read(position, items) {
          if (!wanted()) return Promise.resolve(null);
          var args = {kind: 'live', offset: position, limit: 100};
          if (name === 'search') args.query = query;
          return api.call(name === 'search' ? 'search.list' : 'favorite.list', args).then(function (page) {
            if (!wanted()) return null;
            if (page.nextOffset !== null && (typeof page.nextOffset !== 'number' ||
                Math.floor(page.nextOffset) !== page.nextOffset || page.nextOffset <= position || page.nextOffset > 9007199254740991)) throw new Error('INVALID_PAGE');
            items = items.concat(page.items);
            if (page.nextOffset !== null && page.nextOffset <= through) return read(page.nextOffset, items);
            return {items: items, nextOffset: page.nextOffset};
          });
        }
        cache.pending = read(offset, []).then(function (page) {
          if (!page || !wanted()) {
            if (latest()) { cache.pending = null; cache.dirty = true; }
            return;
          }
          cache.items = more ? cache.items.concat(rows(page, version)) : rows(page, version);
          cache.nextOffset = page.nextOffset;
          cache.dirty = false;
          cache.pending = null;
          notify({collection: name});
          return page;
        }, function (error) {
          // Playback can end while this request is pending; only its data owner controls cleanup.
          if (latest()) {
            cache.pending = null; cache.dirty = true; notify({collection: name});
          }
          throw error;
        });
        return cache.pending;
      },
      invalidate: function () {
        ++sourceVersion; selectedCategory = null; guideSnapshots.clear();
        ++epoch; ++categoryEpoch;
        loading = false; next = null; dirty = false; live.readError = false; categoryRequest = null; categoriesLoaded = false;
        live.items = []; live.currentFilter = filter = 'all'; live.nextCategory = null;
        data.liveCategories = []; data.catalogs.channels = []; data.catalogAvailable = false;
        Object.keys(collections).forEach(function (name) { collections[name] = {items: [], query: null}; });
        favoriteVersion = 0; favoriteChanges = Object.create(null);
        live.close().catch(function () {});
        notify({stale: true, invalidated: true});
      },
      open: function (ref, mode, bounds, muted, origin) {
        var selected = selection(ref, origin), ticket = ++intent;
        return command(function () {
          if (ticket !== intent) return state;
          var args = {ref: ref};
          if (typeof muted === 'boolean') args.muted = muted;
          return api.call('player.open', args).then(accept).then(function () {
            if (ticket !== intent) return state;
            return api.call('player.present', {mode: mode, bounds: bounds}).then(accept);
          });
        }).catch(function (error) {
          if (origin === 'library') {
            if (error.code === 'UNKNOWN_REF' && ticket === intent) return live.close().then(function () { throw error; }, function () { throw error; });
            throw error;
          }
          return recover(error, ticket, selected);
        });
      },
      close: function () { ++intent; return command(function () { return api.call('player.close').then(accept); }); },
      state: function () { return state; },
      receive: function (value) {
        if (value.ref !== state.ref || value.generation < state.generation) return false;
        accept(value); return true;
      },
      control: function (op, args) {
        var ticket = intent, ref = state.ref, generation = state.generation;
        args = args || {};
        args.ref = ref; args.generation = generation;
        return command(function () {
          if (ticket !== intent || ref !== state.ref || generation !== state.generation) return;
          return api.call(op, args).then(function (value) {
            if (ticket === intent) return accept(value);
          }, function (error) {
            if (ticket === intent) throw error;
          });
        });
      },
      poll: function () {
        if (polling) return Promise.resolve(state);
        polling = true;
        return command(function () { return api.call('player.state').then(accept); }).then(function (value) {
          polling = false; return value;
        }, function (error) { polling = false; throw error; });
      },
      seek: function (positionMs) { return command(function () { return api.call('player.seek', {positionMs: positionMs}).then(accept); }); },
      pause: function (paused) { return command(function () { return api.call('player.setPaused', {paused: paused}).then(accept); }); }
    };
    data.setFavorite = function (ref, enabled, origin) {
      var owner = epoch, source = sourceVersion, selected = selection(ref, origin);
      var originalRow = data.item('channels', ref);
      return api.call('favorite.set', {ref: ref, enabled: enabled}).then(function () {
        if (source !== sourceVersion) return enabled;
        var row = data.item('channels', ref) || originalRow;
        if (row && row.favoriteGroup) favoriteChanges[row.favoriteGroup] = {version: ++favoriteVersion, enabled: enabled};
        [live.items, data.catalogs.channels, collections.search.items, collections.favorites.items].forEach(function (list) {
          list.forEach(function (item) {
            if (item.ref === ref || (row && row.favoriteGroup && row.favoriteGroup === item.favoriteGroup)) item.favorite = enabled;
          });
        });
        var refreshes = [];
        if (filter === 'favorites') {
          dirty = true;
          if (owner === epoch) refreshes.push(load(filter, false));
        }
        if (collections.favorites.query !== null) {
          collections.favorites.dirty = true;
          refreshes.push(live.collect('favorites', '', false, true));
        }
        notify();
        return Promise.all(refreshes).then(function () { return enabled; }, function () { return enabled; });
      }).catch(function (error) {
        if (error.code !== 'UNKNOWN_REF') throw error;
        return reloadSelection(selected).then(function () { throw error; }, function () { throw error; });
      });
    };
    data.live = live;
    return live;
  }
  return {create: create};
}));
