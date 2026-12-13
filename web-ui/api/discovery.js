(function (root, factory) {
  'use strict';
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.FervoDiscovery = factory();
}(this, function () {
  'use strict';
  function create(data, api) {
    var generation = 0, version = 0, changes = Object.create(null), channels = Object.create(null);
    var notify = function () {}, collections = {}, home = {}, originalItem = data.item, setFavorite = data.setFavorite;
    var kinds = {movies: 'movie', series: 'series', programmes: 'programme'};
    function valid(page, offset) {
      if (!page || !Array.isArray(page.items) || (page.nextOffset !== null &&
          (!Number.isSafeInteger(page.nextOffset) || page.nextOffset <= offset || !page.items.length))) throw new Error('INVALID_PAGE');
      return page;
    }
    function accept(value, at) {
      var change = changes[value.favoriteGroup || value.ref];
      if (change && change.version > at) value = Object.assign({}, value, {favorite: change.enabled});
      if (value.kind !== 'live') return data.library.accept(value);
      var item = channels[value.ref] || {};
      Object.assign(item, value, {id: value.ref, programmes: [], tone: 'gold', source: {}});
      channels[value.ref] = item;
      return item;
    }
    data.item = function (kind, ref) { return originalItem.call(data, kind, ref) || (kind === 'channels' ? channels[ref] : undefined); };
    function read(name, kind, more) {
      var state = collections[name], group = state.groups[kind];
      if (group.pending || (more && group.next === null && !group.error)) return group.pending || Promise.resolve();
      var offset = more && !group.error ? group.next : 0, append = offset > 0, at = version;
      var args = {kind: kinds[kind], offset: offset, limit: 100};
      if (name === 'search') args.query = state.query;
      group.error = false;
      group.pending = api.call(name === 'search' ? 'search.list' : 'favorite.list', args).then(function (page) {
        if (collections[name] !== state) return;
        valid(page, offset);
        var rows = page.items.map(function (value) {
          if (kind === 'programmes') return {title: value.title, startMs: value.startMs, endMs: value.endMs, channel: accept(value.channel, at)};
          return accept(value, at);
        });
        group.items = append ? group.items.concat(rows) : rows;
        group.next = page.nextOffset;
      }).catch(function () { if (collections[name] === state) group.error = true; }).then(function () {
        group.pending = null;
        if (collections[name] === state) notify(name);
      });
      return group.pending;
    }
    function ensure(name, query, refresh) {
      query = name === 'search' ? (query || '').trim().slice(0, 256) : '';
      var state = collections[name];
      if (!refresh && state && state.query === query) return state.pending || Promise.resolve();
      state = collections[name] = {query: query, groups: {}};
      Object.keys(kinds).forEach(function (kind) {
        if (kind !== 'programmes' || name === 'search') state.groups[kind] = {items: [], next: null};
      });
      if (name === 'search' && !query) return Promise.resolve();
      state.pending = Promise.all(Object.keys(state.groups).map(function (kind) { return read(name, kind); })).then(function () { state.pending = null; });
      return state.pending;
    }
    function historyRow(value, at) {
      var item = accept(value, at), playback = value.playback;
      if (playback && playback.kind === 'episode') {
        var episode = data.library.accept(Object.assign({}, playback, {sourceId: value.sourceId, kind: 'episode'}));
        episode.number = playback.episode; episode.seriesRef = item.ref;
        var season = item.seasons.filter(function (s) { return s.number === playback.season; })[0];
        if (!season) { season = {number: playback.season, episodes: []}; item.seasons.push(season); }
        if (!season.episodes.some(function (e) { return e.ref === episode.ref; })) season.episodes.push(episode);
        data.library.positions['episode:' + episode.ref] = {position: playback.progress.positionMs / 1000,
          duration: playback.progress.durationMs / 1000, complete: playback.progress.watched};
      }
      return {item: item, kind: value.kind === 'live' ? 'channels' : value.kind === 'movie' ? 'movies' : 'series',
        playback: playback, watchedAt: value.watchedAt};
    }
    function history(more) {
      if (home.historyPending || (more && home.next === null && !home.historyError)) return home.historyPending || Promise.resolve();
      var state = home, offset = more && !home.historyError ? home.next : 0, at = version;
      home.historyError = false;
      home.historyPending = api.call('history.list', {offset: offset, limit: 100}).then(function (page) {
        if (home !== state) return;
        valid(page, offset);
        var rows = page.items.map(function (value) { return historyRow(value, at); });
        home.history = offset ? home.history.concat(rows) : rows; home.next = page.nextOffset;
      }).catch(function () { if (home === state) home.historyError = true; }).then(function () {
        state.historyPending = null; if (home === state) notify('home');
      });
      return home.historyPending;
    }
    function ensureHome(refresh) {
      if (!refresh && home.started) return home.pending || Promise.resolve();
      var state = home = {started: true, history: [], continue: [], picks: [], next: null}, owner = generation, at = version;
      data.home = {feature: null, picks: []};
      function fetch(op, args, apply) {
        return api.call(op, args).then(function (page) {
          if (home !== state || generation !== owner) return;
          valid(page, 0); apply(page.items);
        }).catch(function () { if (home === state) state.error = true; });
      }
      state.pending = Promise.all([history(false),
        fetch('history.list', {unfinished: true, limit: 20}, function (rows) { state.continue = rows.map(function (row) { return historyRow(row, at); }); }),
        fetch('catalog.list', {kind: 'movie', limit: 6}, function (rows) {
          rows.forEach(function (value) { var item = accept(value, at); state.picks.push({kind: 'movies', id: item.ref}); });
          data.home.feature = rows.length ? rows[0].ref : null;
        }),
        fetch('catalog.list', {kind: 'series', limit: 6}, function (rows) {
          rows.forEach(function (value) { var item = accept(value, at); state.picks.push({kind: 'series', id: item.ref}); });
        })]).then(function () {
          state.pending = null;
          if (home === state) { data.home.picks = state.picks; notify('home'); }
        });
      return state.pending;
    }
    data.setFavorite = function (ref, enabled, origin) {
      var owner = generation;
      return setFavorite.call(data, ref, enabled, origin).then(function (value) {
        if (owner !== generation) return value;
        var row = data.item('channels', ref) || data.item('movies', ref) || data.item('series', ref);
        var key = row && row.favoriteGroup || ref;
        changes[key] = {version: ++version, enabled: enabled};
        Object.keys(channels).forEach(function (id) {
          if (id === ref || channels[id].favoriteGroup === key) channels[id].favorite = enabled;
        });
        if (row) row.favorite = enabled;
        if (collections.favorites) ensure('favorites', '', true);
        notify(origin);
        return value;
      });
    };
    var invalidate = data.library.invalidate;
    data.library.invalidate = function () {
      ++generation; collections = {}; home = {}; channels = Object.create(null); changes = Object.create(null);
      data.home = {feature: null, picks: []}; data.catalogAvailable = false; invalidate(); notify('home');
    };
    var discovery = {
      collection: function (name) { return collections[name]; },
      home: function () { return home; }, ensure: ensure, ensureHome: ensureHome, more: read, history: history,
      remove: function (entry) {
        var owner = generation;
        return api.call('history.remove', {ref: entry.playback ? entry.playback.ref : entry.item.ref}).then(function () {
          if (owner !== generation) return;
          if (entry.playback) delete data.library.positions[(entry.playback.kind === 'episode' ? 'episode:' : 'movies:') + entry.playback.ref];
          return ensureHome(true);
        });
      },
      onChange: function (fn) { notify = fn; }
    };
    data.discovery = discovery;
    return discovery;
  }
  return {create: create};
}));
