(function (root) {
  'use strict';
  var data = root.FervoWebOSData, maxRecord = 256 * 1024;
  function invalid() { throw data.error('INVALID_SOURCE'); }
  function attr(text, name) {
    var match = new RegExp('(?:^|\\s)' + name + '="([^"]*)"', 'i').exec(text);
    return match ? match[1] : '';
  }
  function sequential(items, emit) {
    return items.reduce(function (p, item) { return p.then(function () { return emit(item); }); }, Promise.resolve());
  }
  data.m3u = function (emit) {
    var buffer = '', header = false, info = null, number = 0, epgUrl = '';
    function line(text) {
      text = text.replace(/^\ufeff/, '').trim();
      if (!text) return;
      if (!header) {
        if (!/^#EXTM3U(?:\s|$)/i.test(text)) invalid();
        header = true; epgUrl = attr(text, 'x-tvg-url') || attr(text, 'url-tvg'); return;
      }
      if (/^#EXTINF:/i.test(text)) {
        if (info) invalid();
        var quoted = false, comma = -1;
        for (var i = 0; i < text.length; i++) {
          if (text[i] === '"') quoted = !quoted;
          if (text[i] === ',' && !quoted) { comma = i; break; }
        }
        if (comma < 0) invalid();
        info = {title: text.slice(comma + 1).trim() || 'Без названия', category: attr(text, 'group-title'), epgId: attr(text, 'tvg-id')};
      } else if (/^#(?:EXTVLCOPT|KODIPROP|EXTHTTP)/i.test(text)) {
        throw data.error('UNSUPPORTED_HEADERS');
      } else if (text[0] !== '#') {
        if (!info || /\|/.test(text)) invalid();
        var url = data.address(text).href;
        var row = info; info = null;
        row.kind = 'live'; row.identity = 'm3u:' + url; row.url = url; row.order = number++;
        return emit(row);
      }
    }
    return {feed: function (text, end) {
      buffer += text;
      var lines = buffer.split('\n'); buffer = end ? '' : lines.pop();
      if (buffer.length > maxRecord || lines.some(function (s) { return s.length > maxRecord; })) throw data.error('TOO_LARGE');
      return sequential(lines, line).then(function () { if (end && (!header || info || !number)) invalid(); });
    }, epgUrl: function () { return epgUrl; }};
  };
  // A JSON array is framed one object at a time; quoted braces/escapes never delimit records.
  data.jsonArray = function (emit) {
    var state = 'start', buffer = '', depth = 0, quote = false, escape = false;
    return {feed: function (text, end) {
      var records = [];
      for (var i = 0; i < text.length; i++) {
        var ch = text[i];
        if (state === 'record') {
          buffer += ch;
          if (buffer.length > maxRecord) throw data.error('TOO_LARGE');
          if (quote) {
            if (escape) escape = false; else if (ch === '\\') escape = true; else if (ch === '"') quote = false;
          } else if (ch === '"') quote = true;
          else if (ch === '{' || ch === '[') depth++;
          else if (ch === '}' || ch === ']') {
            depth--;
            if (!depth) {
              try { records.push(JSON.parse(buffer)); } catch (e) { invalid(); }
              buffer = ''; state = 'comma';
            }
          }
        } else if (!/\s/.test(ch)) {
          if (state === 'start' && ch === '[') state = 'first';
          else if ((state === 'first' || state === 'next') && ch === '{') { buffer = ch; depth = 1; state = 'record'; }
          else if ((state === 'first' || state === 'comma') && ch === ']') state = 'end';
          else if (state === 'comma' && ch === ',') state = 'next';
          else invalid();
        }
      }
      if (end && state !== 'end') invalid();
      return sequential(records, emit);
    }};
  };
  function xmlDate(value) {
    var m = /^(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})\s*(Z|[+-]\d{4})?$/.exec(value || '');
    if (!m) invalid();
    var time = Date.UTC(+m[1], +m[2] - 1, +m[3], +m[4], +m[5], +m[6]);
    if (m[7] && m[7] !== 'Z') time -= (m[7][0] === '+' ? 1 : -1) * (+m[7].slice(1, 3) * 60 + +m[7].slice(3)) * 60000;
    if (!isFinite(time)) invalid();
    return time;
  }
  data.xmltv = function (emit) {
    var buffer = '', started = false, ended = false, count = 0;
    return {feed: function (text, end) {
      buffer += text;
      var records = [];
      while (buffer) {
        buffer = buffer.replace(/^\s+/, '');
        if (!buffer) break;
        if (/^<(?:!DOCTYPE|!ENTITY)/i.test(buffer)) throw data.error('UNSUPPORTED_XML');
        var stop;
        if (buffer.indexOf('<?xml') === 0 || buffer.indexOf('<!--') === 0) {
          var marker = buffer.indexOf('<?xml') === 0 ? '?>' : '-->';
          stop = buffer.indexOf(marker);
          if (stop < 0) break;
          buffer = buffer.slice(stop + marker.length); continue;
        }
        if (!started && /^<tv(?:\s|>)/.test(buffer)) {
          stop = buffer.indexOf('>'); if (stop < 0) break;
          started = true; buffer = buffer.slice(stop + 1); continue;
        }
        if (started && !ended && buffer.indexOf('</tv>') === 0) { ended = true; buffer = buffer.slice(5); continue; }
        var tag = /^<(channel|programme)(?:\s|>)/.exec(buffer);
        if (!tag) {
          if (buffer.length < 16 && !end) break;
          invalid();
        }
        if (!started || ended) invalid();
        var closing = '</' + tag[1] + '>';
        stop = buffer.indexOf(closing);
        if (stop < 0) break;
        var raw = buffer.slice(0, stop + closing.length);
        if (raw.length > maxRecord) throw data.error('TOO_LARGE');
        if (/<!DOCTYPE|<!ENTITY/i.test(raw)) throw data.error('UNSUPPORTED_XML');
        var doc = new root.DOMParser().parseFromString(raw, 'text/xml');
        if (doc.getElementsByTagName('parsererror').length) invalid();
        if (tag[1] === 'programme') {
          var node = doc.documentElement, title = node.getElementsByTagName('title')[0];
          var from = xmlDate(node.getAttribute('start')), to = xmlDate(node.getAttribute('stop'));
          if (to <= from || to - from > 86400000 || !node.getAttribute('channel')) invalid();
          records.push({kind: 'epg', identity: String(count), order: count++, epgId: node.getAttribute('channel'),
            fromMs: from, toMs: to, title: title ? title.textContent : ''});
        }
        buffer = buffer.slice(stop + closing.length);
      }
      if (buffer.length > maxRecord) throw data.error('TOO_LARGE');
      if (end && (!started || !ended || buffer.trim())) invalid();
      return sequential(records, emit);
    }};
  };
}(window));
