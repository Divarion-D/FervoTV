(function (root, factory) {
  'use strict';
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.FervoLibrary = factory();
}(this, function () {
  'use strict';
  function create(data, api) {
    var cache = Object.create(null), positions = {}, notify = function () {}, generation = 0, opening = 0;
    var originalItem = data.item, originalFavorite = data.setFavorite;
    data.api = api;
    function section() { return {started: false, items: [], categories: [], filter: 'all', next: null, nextCategory: null}; }
    var sections = {movies: section(), series: section()};
    function kind(name) { return name === 'movies' ? 'movie' : 'series'; }
    function saved(value) {
      value = value || {};
      return {position: (value.positionMs || 0) / 1000, duration: (value.durationMs || 0) / 1000, complete: !!value.watched};
    }
    function row(value) {
      var item = cache[value.ref] || {id: value.ref, ref: value.ref, seasons: [], source: {}, tone: 'gold'};
      Object.keys(value).forEach(function (key) { item[key] = value[key]; });
      item.genre = value.genre || value.category || '';
      item.year = value.year || '';
      item.description = value.description || '';
      item.minutes = value.durationMs ? Math.round(value.durationMs / 60000) : 0;
      cache[item.ref] = item;
      if (value.kind === 'movie') positions['movies:' + item.ref] = saved(value.progress);
      return item;
    }
    function valid(page, offset) {
      if (!page || !Array.isArray(page.items) || (page.nextOffset !== null &&
          (typeof page.nextOffset !== 'number' || Math.floor(page.nextOffset) !== page.nextOffset ||
            page.nextOffset <= offset || page.nextOffset > 9007199254740991))) throw new Error('INVALID_PAGE');
      return page;
    }
    function categories(name, more) {
      var state = sections[name], owner = generation;
      if (state.categoryPending) return state.categoryPending;
      if (more && state.nextCategory === null) return Promise.resolve();
      var offset = more ? state.nextCategory : 0;
      state.categoryPending = api.call('catalog.categories', {kind: kind(name), offset: offset, limit: 100}).then(function (page) {
        if (owner !== generation) return;
        valid(page, offset);
        state.categories = more ? state.categories.concat(page.items) : page.items;
        state.nextCategory = page.nextOffset;
        state.categoryPending = null;
        notify(name);
      }).catch(function (error) {
        state.categoryPending = null;
        if (owner === generation) { state.error = true; notify(name); }
        throw error;
      });
      return state.categoryPending;
    }
    function load(name, filter, more) {
      var state = sections[name];
      if (more && (state.pending || state.next === null)) return state.pending || Promise.resolve();
      var ticket = {}, owner = generation, offset = more ? state.next : 0;
      var chosen = filter || 'all', args = {kind: kind(name), offset: offset, limit: 100};
      if (chosen.indexOf('category:') === 0) args.categoryRef = chosen.slice(9);
      state.ticket = ticket; state.started = true; state.error = false;
      state.pending = api.call('catalog.list', args).then(function (page) {
        if (owner !== generation || ticket !== state.ticket) return;
        valid(page, offset);
        var rows = page.items.map(function (value) {
          var item = row(value);
          item.location = {filter: chosen, offset: offset};
          return item;
        });
        state.items = more ? state.items.concat(rows) : rows;
        state.filter = chosen; state.next = page.nextOffset; state.pending = null;
        data.catalogs[name] = state.items;
        notify(name);
        return page;
      }).catch(function (error) {
        if (owner === generation && ticket === state.ticket) { state.pending = null; state.error = true; notify(name); }
        throw error;
      });
      return state.pending;
    }
    function episodes(ref, more) {
      var item = cache[ref];
      if (!item) return Promise.reject(new Error('UNKNOWN_REF'));
      if (item.pending) return item.pending;
      if (more ? item.nextEpisode === null : item.episodesLoaded) return Promise.resolve(item);
      var owner = generation, offset = more ? item.nextEpisode : 0;
      var state = sections.series, ticket = state.ticket, location = item.location;
      item.episodeError = false;
      item.pending = api.call('catalog.episodes', {ref: ref, offset: offset, limit: 100}).then(function (page) {
        if (owner !== generation) return;
        valid(page, offset);
        if (!more) item.seasons = [];
        page.items.forEach(function (value) {
          var season = item.seasons.filter(function (s) { return s.number === value.season; })[0];
          if (!season) { season = {number: value.season, episodes: []}; item.seasons.push(season); }
          var episode = row(value);
          episode.number = value.episode;
          episode.seriesRef = ref;
          episode.offset = offset;
          season.episodes.push(episode);
          positions['episode:' + value.ref] = saved(value.progress);
        });
        item.nextEpisode = page.nextOffset; item.episodesLoaded = true; item.pending = null;
        notify('series');
        return item;
      }).catch(function (error) {
        item.pending = null;
        if (owner === generation && cache[ref] === item) { item.episodeError = true; notify('series'); }
        if (error.code === 'UNKNOWN_REF' && owner === generation && cache[ref] === item &&
            ticket === state.ticket && !state.pending && location && location.filter === state.filter) {
          var recover = function (more) {
            var reading = load('series', location.filter, more);
            ticket = state.ticket;
            return reading.then(function (page) {
              if (!page || owner !== generation || cache[ref] !== item || ticket !== state.ticket) return;
              if (state.next !== null && state.next <= location.offset) return recover(true);
              if (!state.items.some(function (row) { return row.ref === ref; })) {
                delete cache[ref]; notify('series');
              }
            });
          };
          return recover(false).then(function () { throw error; }, function () { throw error; });
        }
        throw error;
      });
      return item.pending;
    }
    data.item = function (name, ref) { return (name === 'movies' || name === 'series') ? cache[ref] : originalItem.call(data, name, ref); };
    data.setFavorite = function (ref, enabled, origin) {
      if (!cache[ref]) return originalFavorite.call(data, ref, enabled, origin);
      var owner = generation;
      return api.call('favorite.set', {ref: ref, enabled: enabled}).then(function () {
        if (owner === generation && cache[ref]) cache[ref].favorite = enabled;
        return enabled;
      });
    };
    var library = {
      sections: sections, positions: positions, accept: row,
      onChange: function (fn) { notify = fn; },
      ensure: function (name) {
        var state = sections[name];
        if (state.started) return state.pending || Promise.resolve();
        return Promise.all([load(name, 'all'), categories(name, false)]);
      },
      load: load, categories: categories, episodes: episodes,
      prepareEpisode: function (ref, episodeRef) {
        var owner = generation, selected = cache[ref];
        function read(more) {
          return episodes(ref, more).then(function (item) {
            if (owner !== generation || cache[ref] !== selected || !item) return;
            var rows = item.seasons.reduce(function (all, season) { return all.concat(season.episodes); }, []);
            var index = rows.map(function (row) { return row.ref; }).indexOf(episodeRef);
            if (item.nextEpisode !== null && (index < 0 || index === rows.length - 1)) return read(true);
            if (index < 0) throw new Error('UNKNOWN_REF');
            return item;
          });
        }
        return read(false).catch(function (error) {
          if (owner !== generation || !selected || cache[ref] !== selected || error.code === 'UNKNOWN_REF' || error.code === 'CANCELLED') throw error;
          var found = selected.seasons.some(function (season) {
            return season.episodes.some(function (row) { return row.ref === episodeRef; });
          });
          if (!found) throw error;
          return selected;
        });
      },
      more: function (name) { return load(name, sections[name].filter, true); },
      readPosition: function (ref) {
        var item = cache[ref], owner = generation;
        if (!item || (item.kind !== 'movie' && item.kind !== 'episode')) return Promise.resolve();
        var key = item.kind === 'movie' ? 'movies:' + ref : 'episode:' + ref;
        return api.call('position.get', {ref: ref}).then(function (value) {
          if (owner === generation) positions[key] = saved(value);
        });
      },
      open: function (ref, bounds, muted) {
        var item = cache[ref], name = item && item.kind === 'movie' ? 'movies' : 'series';
        var state = sections[name], ticket = state.ticket, owner = generation, intent = ++opening;
        var parent = item && item.kind === 'episode' ? cache[item.seriesRef] : item;
        var location = parent && parent.location, pending = !!state.pending;
        function current() { return owner === generation && intent === opening && ticket === state.ticket; }
        return data.live.open(ref, 'full', bounds, muted, 'library').catch(function (error) {
          if (error.code !== 'UNKNOWN_REF' || !item || !current() || pending || !location || location.filter !== state.filter) throw error;
          var refresh;
          if (item.kind === 'episode' && parent) {
            parent.episodesLoaded = false;
            var readEpisodes = function (more) {
              return episodes(item.seriesRef, more).then(function (value) {
                if (!value || !current() || cache[item.seriesRef] !== parent) return;
                if (parent.nextEpisode !== null && parent.nextEpisode <= item.offset && !parent.pending) return readEpisodes(true);
                return value;
              });
            };
            refresh = readEpisodes(false);
          } else {
            var readPage = function (more) {
              var reading = load(name, location.filter, more);
              ticket = state.ticket;
              return reading.then(function (page) {
                if (!page || !current()) return;
                if (state.next !== null && state.next <= location.offset) return readPage(true);
                return page;
              });
            };
            refresh = readPage(false);
          }
          return refresh.then(function (value) {
            if (value && current()) {
              var rows = item.kind === 'episode' && cache[item.seriesRef] ? cache[item.seriesRef].seasons.reduce(function (all, season) { return all.concat(season.episodes); }, []) : state.items;
              if (!rows.some(function (row) { return row.ref === ref; })) delete cache[ref];
            }
            throw error;
          }, function () { throw error; });
        });
      },
      invalidate: function () {
        ++generation; ++opening; cache = Object.create(null);
        Object.keys(positions).forEach(function (key) { delete positions[key]; });
        Object.keys(sections).forEach(function (name) { sections[name] = section(); data.catalogs[name] = []; });
        notify({invalidated: true});
      }
    };
    if (data.live) {
      var invalidateLive = data.live.invalidate;
      data.live.invalidate = function () { library.invalidate(); invalidateLive(); };
    }
    data.library = library;
    return library;
  }
  return {create: create};
}));
