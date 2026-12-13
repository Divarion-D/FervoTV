(function (root) {
  'use strict';
  var sharedCreate = root.FervoPlayback.create;
  var createPlatform = root.FervoPlayback.createPlatform;
  var hls = 'application/vnd.apple.mpegurl';
  var mp4 = 'video/mp4';

  function capabilities(video) {
    return {
      engine: 'webos-dom-video',
      hls: !!(video.canPlayType(hls) || video.canPlayType('application/x-mpegURL')),
      mp4: !!video.canPlayType(mp4),
      seek: 'finite-vod-seekable-range',
      audio: 'source-alternatives',
      subtitles: 'external-webvtt',
      drm: false,
      requestHeaders: false,
      subtitleOffset: false,
      pip: false,
      multistream: false,
      hardwareVerified: false
    };
  }

  function validAddress(value) {
    return typeof value === 'string' && value.trim().length > 0 &&
      !/^(?!https?:)[a-z][a-z0-9+.-]*:/i.test(value.trim());
  }

  function create(video, positions, onChange) {
    var failure = null;
    var current = null;
    var caps = capabilities(video);
    function snapshot(state) {
      state = state || base.snapshot();
      if (!failure && state.state === 'error') {
        state.error = { code: video.error && video.error.code === 4 ? 'UNSUPPORTED' : 'PLAYBACK_ERROR' };
      } else state.error = failure;
      if (failure) { state.state = 'error'; state.paused = true; }
      state.capabilities = caps;
      return state;
    }
    function notify(state) {
      state = snapshot(state);
      onChange(state);
      if (state.error && state.error.code === 'UNSUPPORTED') {
        var status = root.document.getElementById('player-status');
        if (status) {
          status.hidden = false;
          var message = status.querySelector('strong') || status.appendChild(root.document.createElement('strong'));
          message.textContent = 'Не поддерживается на этом устройстве: ' + (state.error.reason || 'формат или кодек видео');
        }
      }
    }
    var base = sharedCreate(video, positions, notify);
    function reject(reason) {
      base.stop();
      failure = { code: 'UNSUPPORTED', reason: reason };
      notify();
    }
    function open(media) {
      failure = null;
      current = media;
      var source = media && media.source;
      if (!source || !validAddress(source.src) ||
          (source.audio && !Array.isArray(source.audio)) ||
          (source.subtitles && !Array.isArray(source.subtitles)) ||
          !(source.audio || []).concat(source.subtitles || []).every(function (track) {
            return track && validAddress(track.src);
          })) {
        reject('адрес видео'); return;
      }
      if (source.drm) { reject('DRM'); return; }
      if (source.headers && Object.keys(source.headers).length) { reject('HTTP-заголовки'); return; }
      var type = source.mimeType || (/\.m3u8(?:[?#]|$)/i.test(source.src) ? hls :
        (/\.mp4(?:[?#]|$)/i.test(source.src) ? mp4 : ''));
      if (type && !(type === hls ? caps.hls : video.canPlayType(type))) {
        reject('формат ' + type); return;
      }
      base.open(media);
    }
    function seek(position) {
      if (failure || !current || !current.key || !isFinite(position) || !isFinite(video.duration)) return false;
      position = Math.min(video.duration, Math.max(0, position));
      for (var i = 0; i < video.seekable.length; i += 1) {
        if (position >= video.seekable.start(i) && position <= video.seekable.end(i)) {
          return base.seek(position);
        }
      }
      return false;
    }
    var background = false, resume = false;
    root.document.addEventListener('visibilitychange', function () {
      if (root.document.hidden && !background && current) {
        background = true; resume = !video.paused;
        if (current.key) { base.flush(); video.pause(); } else base.stop();
      } else if (!root.document.hidden && background) {
        background = false;
        if (current && !current.key) base.open(current);
        else if (current && resume && video.paused) base.toggle();
      }
    });
    return {
      open: open,
      stop: function () { failure = null; current = null; base.stop(); },
      retry: function () { if (failure) open(current); else base.retry(); },
      toggle: function () { if (failure) open(current); else base.toggle(); },
      seek: seek,
      mute: base.mute,
      setAudio: function (index) {
        if (!failure) base.setAudio(index);
      },
      setSubtitle: function (index) { if (!failure) base.setSubtitle(index); },
      flush: base.flush,
      snapshot: function () { return snapshot(); },
      capabilities: function () { return capabilities(video); }
    };
  }
  root.FervoPlayback = { create: create, createPlatform: createPlatform };

  function createApi(data, emit) {
    var video, base, ref = null, generation = 0, subscription = null, serial = 0, sequence = 0;
    var queue = Promise.resolve(), writes = Promise.resolve(), positions = Object.create(null), persisted = Object.create(null);
    function flushWrites() {
      var pending = writes;
      writes = pending.catch(function () {});
      return pending;
    }
    function error(code) { var e = new Error(code); e.code = code; return e; }
    function tracks(list, audio) {
      var result = [];
      for (var i = 0; list && i < list.length; i++) result.push({index: i,
        label: String(list[i].language || (audio ? 'Audio ' : 'Subtitle ') + (i + 1)).slice(0, 80),
        selected: audio ? list[i].enabled === true : list[i].mode === 'showing'});
      return result;
    }
    function state() {
      var value = base ? base.snapshot() : {};
      return {ref: ref, generation: generation, positionMs: Math.round((value.position || 0) * 1000),
        durationMs: Math.round((value.duration || 0) * 1000), paused: value.paused !== false, muted: value.muted === true,
        ended: value.state === 'ended', buffering: value.state === 'loading', error: value.error ? value.error.code : null,
        seekable: !!ref && !!video && !video.loop && isFinite(video.duration) && video.duration > 0 && video.seekable.length > 0,
        audioTracks: tracks(video && video.audioTracks, true), subtitleTracks: tracks(video && video.textTracks, false)};
    }
    function publish(event) {
      if (!subscription) return;
      var value = state();
      emit(JSON.stringify({v: 1, subscription: subscription, sequence: ++sequence,
        event: value.error ? 'player.error' : typeof event === 'string' ? event : 'player.state', value: value}));
    }
    function ensure() {
      if (base) return;
      video = root.document.createElement('video');
      video.setAttribute('playsinline', '');
      video.setAttribute('aria-hidden', 'true');
      video.style.cssText = 'position:fixed;object-fit:contain;pointer-events:none;z-index:0;display:none';
      root.document.body.insertBefore(video, root.document.body.firstChild);
      base = create(video, {get: function (key) { return positions[key]; }, set: function (key, value) {
        positions[key] = value;
        var args = {ref: key, positionMs: Math.round(value.position * 1000), durationMs: Math.round(value.duration * 1000)};
        var signature = JSON.stringify([args.positionMs, args.durationMs]);
        writes = writes.catch(function () {}).then(function () {
          if (persisted[key] === signature) return;
          return data.call('position.set', args).then(function () { persisted[key] = signature; });
        });
        writes.catch(function () {});
      }}, publish);
      ['audioTracks', 'textTracks'].forEach(function (name) {
        if (video[name] && video[name].addEventListener) ['change', 'addtrack', 'removetrack'].forEach(function (event) {
          video[name].addEventListener(event, function () { publish('player.tracks'); });
        });
      });
    }
    function guard(args) {
      if (args.ref !== undefined && args.ref !== ref || args.generation !== undefined && args.generation !== generation) throw error('UNKNOWN_REF');
    }
    function operate(op, args, task) {
      if (op === 'player.subscribe') {
        subscription = 'player-' + (++serial); sequence = 0;
        return {subscription: subscription, state: state()};
      }
      if (op === 'player.unsubscribe') {
        if (args.subscription === subscription) subscription = null;
        return {unsubscribed: true};
      }
      if (op === 'player.open') {
        if (typeof args.ref !== 'string' || args.muted !== undefined && typeof args.muted !== 'boolean') throw error('INVALID');
        if (args.ref === ref && !state().error) return state();
        if (base) base.flush();
        return flushWrites().then(function () {
          if (task.cancelled) throw error('CANCELLED');
          return data.media(args.ref);
        }).then(function (media) {
          return (media.live ? Promise.resolve(null) : data.call('position.get', {ref: args.ref})).then(function (saved) {
            if (task.cancelled) throw error('CANCELLED');
            task.committing = true;
            ensure(); ref = args.ref; generation++;
            delete persisted[ref];
            if (saved) positions[ref] = {position: saved.positionMs / 1000, duration: saved.durationMs / 1000, complete: saved.watched};
            if (typeof args.muted === 'boolean') video.muted = args.muted;
            base.open(media); return state();
          });
        }).catch(function (cause) {
          if (task.cancelled) throw error('CANCELLED');
          throw cause;
        });
      }
      if (op === 'player.state' || op === 'player.tracks') {
        if (base) base.flush();
        return flushWrites().then(state);
      }
      if (op === 'player.close') {
        if (base) { base.stop(); video.style.display = 'none'; }
        ref = null; generation++;
        return flushWrites().then(state);
      }
      guard(args);
      if (!ref) throw error('UNAVAILABLE');
      if (op === 'player.present') {
        if (args.mode !== 'full' && args.mode !== 'preview') throw error('INVALID');
        var b = args.bounds || {x: 0, y: 0, width: 1, height: args.mode === 'full' ? 1 : 0.4};
        ['x', 'y', 'width', 'height'].forEach(function (key) {
          if (typeof b[key] !== 'number' || !isFinite(b[key]) || b[key] < 0 || b[key] > 1) throw error('INVALID');
        });
        if (!b.width || !b.height || b.x + b.width > 1.001 || b.y + b.height > 1.001) throw error('INVALID');
        video.style.left = (b.x * 100) + '%'; video.style.top = (b.y * 100) + '%';
        video.style.width = (b.width * 100) + '%'; video.style.height = (b.height * 100) + '%'; video.style.display = '';
      } else if (op === 'player.seek') {
        if (typeof args.positionMs !== 'number' || !isFinite(args.positionMs) || args.positionMs < 0 || Math.floor(args.positionMs) !== args.positionMs) throw error('INVALID');
        if (!state().seekable) throw error('UNSUPPORTED');
        if (!base.seek(args.positionMs / 1000)) throw error('UNSUPPORTED');
      } else if (op === 'player.setPaused') {
        if (typeof args.paused !== 'boolean') throw error('INVALID');
        if (video.paused !== args.paused) base.toggle();
      } else if (op === 'player.retry') { generation++; base.retry(); }
      else if (op === 'player.setMuted') {
        if (typeof args.muted !== 'boolean') throw error('INVALID');
        if (video.muted !== args.muted) base.mute();
      } else if (op === 'player.selectTrack') {
        var list = args.kind === 'audio' ? video.audioTracks : args.kind === 'subtitle' ? video.textTracks : null;
        if (!list) throw error('UNSUPPORTED');
        if (typeof args.index !== 'number' || !isFinite(args.index) || Math.floor(args.index) !== args.index || args.index < (args.kind === 'audio' ? 0 : -1) || args.index >= list.length) throw error('INVALID');
        for (var i = 0; i < list.length; i++) {
          if (args.kind === 'audio') list[i].enabled = i === args.index;
          else list[i].mode = i === args.index ? 'showing' : 'disabled';
        }
      } else throw error('UNSUPPORTED');
      publish(); return state();
    }
    return {
      operations: ['player.open', 'player.close', 'player.state', 'player.present', 'player.seek', 'player.setPaused',
        'player.retry', 'player.setMuted', 'player.tracks', 'player.selectTrack', 'player.subscribe', 'player.unsubscribe'],
      call: function (op, args, task) {
        task = task || {};
        var pending = queue.then(function () {
          if (task.cancelled) throw error('CANCELLED');
          if (op !== 'player.open') task.committing = true;
          return operate(op, args, task);
        });
        queue = pending.catch(function () {}); return pending;
      },
      dispose: function () { subscription = null; return this.call('player.close', {}); }
    };
  }
  root.FervoWebOSPlayer = {createApi: createApi};
}(window));
