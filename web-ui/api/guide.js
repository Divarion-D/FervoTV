(function (root, factory) {
  'use strict';
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.FervoGuide = factory();
}(this, function () {
  'use strict';
  var minute = 60000, step = 30 * minute, maxWindow = 24 * 60 * minute;
  function day(offset, time) {
    var date = new Date(time === undefined ? Date.now() : time);
    return {start: +new Date(date.getFullYear(), date.getMonth(), date.getDate() + offset),
      end: +new Date(date.getFullYear(), date.getMonth(), date.getDate() + offset + 1)};
  }
  function create(data, api) {
    var windows = new Map(), days = [], revision = 0, notify = function () {};
    function key(channel, from, to) { return JSON.stringify([channel.sourceId, channel.ref || channel.id, from, to]); }
    function read(channel, from, to) {
      var parts = [];
      // A local day can be 25 hours; the transport accepts at most 24 hours per window.
      for (var start = from; start < to; start += maxWindow) {
        parts.push(api.call('epg.window', {ref: channel.ref || channel.id, fromMs: start, toMs: Math.min(to, start + maxWindow)}));
      }
      return Promise.all(parts).then(function (pages) {
        var rows = [], seen = Object.create(null), end = -Infinity;
        pages.forEach(function (page) {
          page.forEach(function (row) {
            if (!Number.isSafeInteger(row.fromMs) || !Number.isSafeInteger(row.toMs) || row.toMs <= row.fromMs ||
                typeof row.title !== 'string' || (row.description !== undefined && typeof row.description !== 'string')) throw new Error('INVALID_EPG');
            if (row.fromMs < to && row.toMs > from && !seen[row.fromMs]) { seen[row.fromMs] = true; rows.push(row); }
          });
        });
        return rows.sort(function (a, b) { return a.fromMs - b.fromMs; }).reduce(function (result, row) {
          if (row.toMs <= end) return result;
          result.push({id: (channel.ref || channel.id) + '_' + row.fromMs, channelId: channel.id, sourceId: channel.sourceId,
            start: Math.max(row.fromMs, end), end: row.toMs, title: row.title, description: row.description || ''});
          end = row.toMs;
          return result;
        }, []);
      });
    }
    function load(channel, from, to, force) {
      if (!channel) return Promise.resolve();
      var id = key(channel, from, to), cached = windows.get(id);
      if (cached && cached.pending) return cached.pending;
      if (cached && cached.unknown) {
        if (force) notify({channelId: channel.id, sourceId: channel.sourceId, from: from, to: to, unknown: true});
        return Promise.reject(cached.unknown);
      }
      if (cached && !force && Date.now() - cached.at < 60000) return Promise.resolve();
      if (!cached) {
        var date = JSON.stringify([from, to]);
        if (days.indexOf(date) < 0) {
          days.push(date);
          // Keep the selected day plus today's and tomorrow's now/next data.
          if (days.length > 3) {
            var oldest = days.shift();
            windows.forEach(function (value, key) { if (value.date === oldest) windows.delete(key); });
          }
        }
        cached = {rows: [], at: 0, date: date}; windows.set(id, cached);
      }
      cached.at = Date.now();
      var current = data.live ? data.live.referenceGuard() : function () { return true; };
      cached.pending = read(channel, from, to).then(function (rows) {
        if (windows.get(id) !== cached) return;
        cached.rows = rows; cached.pending = null; cached.error = false; cached.revision = ++revision;
        notify({channelId: channel.id, sourceId: channel.sourceId, from: from, to: to});
      }, function (error) {
        if (windows.get(id) === cached) {
          cached.pending = null; cached.error = true;
          if (error.code === 'UNKNOWN_REF') cached.unknown = error;
          if (current()) notify({channelId: channel.id, sourceId: channel.sourceId, from: from, to: to, unknown: !!cached.unknown});
        }
        throw error;
      });
      return cached.pending;
    }
    function entries(channel, from, to) {
      if (!channel) return [];
      load(channel, from, to).catch(function () {});
      return windows.get(key(channel, from, to)).rows;
    }
    function gaps(channel, rows, from, to) {
      var cells = [], at = from;
      function fill(until) {
        while (at < until) {
          var offset = new Date(at).getTimezoneOffset() * minute;
          var end = Math.min(until, at + step - ((at - offset) % step + step) % step);
          cells.push({id: (channel.ref || channel.id) + '_gap_' + at, channelId: channel.id,
            sourceId: channel.sourceId, start: at, end: end, title: 'Нет данных', description: '', gap: true});
          at = end;
        }
      }
      rows.forEach(function (row) {
        fill(Math.min(to, row.start));
        cells.push(row); at = Math.min(to, row.end);
      });
      fill(to);
      return cells;
    }
    data.day = day;
    data.schedule = function (channel, from, to) {
      return channel ? gaps(channel, entries(channel, from, to), from, to) : [];
    };
    data.onAir = function (channel, time) {
      var date = day(0, time), rows = entries(channel, date.start, date.end);
      var next = rows.filter(function (row) { return row.start > time; })[0];
      if (channel && !next) {
        var tomorrow = day(1, time);
        next = entries(channel, tomorrow.start, tomorrow.end).filter(function (row) { return row.start > time; })[0];
      }
      return {current: rows.filter(function (row) { return row.start <= time && time < row.end; })[0] || null,
        next: next || null};
    };
    data.programme = function (id, channel, from, to) {
      if (arguments.length > 1) {
        if (!channel) return null;
        var cached = windows.get(key(channel, from, to));
        return cached ? gaps(channel, cached.rows, from, to).filter(function (row) { return row.id === id; })[0] || null : null;
      }
      var found = null, version = 0;
      windows.forEach(function (cached) {
        cached.rows.forEach(function (row) {
          if (row.id === id && cached.revision > version) { found = row; version = cached.revision; }
        });
      });
      return found;
    };
    data.guide = {
      onChange: function (fn) { notify = fn; },
      load: function (channels, from, to, force) {
        return Promise.all(channels.map(function (channel) { return load(channel, from, to, force); }));
      },
      error: function (channel, from, to) { var cached = channel && windows.get(key(channel, from, to)); return !!(cached && cached.error); },
      loading: function (channel, from, to) { var cached = channel && windows.get(key(channel, from, to)); return !!(cached && cached.pending); },
      invalidate: function () { windows.clear(); days = []; }
    };
    return data.guide;
  }
  return {create: create, day: day};
}));
