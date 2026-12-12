(function (root) {
  'use strict';
  var sharedCreate = root.FervoPlayback.create;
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
      if (failure || !current || !current.key || !isFinite(position) || !isFinite(video.duration)) return;
      position = Math.min(video.duration, Math.max(0, position));
      for (var i = 0; i < video.seekable.length; i += 1) {
        if (position >= video.seekable.start(i) && position <= video.seekable.end(i)) {
          base.seek(position); return;
        }
      }
    }
    root.document.addEventListener('visibilitychange', function () {
      if (root.document.hidden) { base.flush(); video.pause(); }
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
  root.FervoPlayback = { create: create };
}(window));
