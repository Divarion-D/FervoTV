(function (root) {
  'use strict';

  function create(video, positions, onChange) {
    var media = null;
    var state = 'idle';
    var audioIndex = 0;
    var subtitleIndex = -1;
    var cueTracks = [];
    var pendingPosition = 0;
    var lastWrite = 0;
    var generation = 0;
    var ready = false;
    var blocked = false;

    function duration() {
      return isFinite(video.duration) ? video.duration : 0;
    }

    function snapshot() {
      return {
        state: state,
        position: video.currentTime || 0,
        duration: duration(),
        paused: video.paused,
        muted: video.muted,
        blocked: blocked,
        audio: audioIndex,
        subtitle: subtitleIndex
      };
    }

    function notify(nextState) {
      if (nextState) state = nextState;
      onChange(snapshot());
    }

    function save(force) {
      if (!media || !media.key || !ready || !duration()) return;
      var now = Date.now();
      if (!force && now - lastWrite < 2000) return;
      lastWrite = now;
      positions.set(media.key, {
        position: video.currentTime,
        duration: duration(),
        complete: video.ended
      });
    }

    function seek(position) {
      if (!ready || !duration() || !isFinite(position)) return false;
      video.currentTime = Math.min(duration(), Math.max(0, position));
      notify();
      return true;
    }

    function play() {
      if (!media) return;
      blocked = false;
      if (video.ended) seek(0);
      var issued = generation;
      var result = video.play();
      if (result && typeof result.catch === 'function') {
        result.catch(function (error) {
          if (issued !== generation || error.name === 'AbortError') return;
          blocked = error.name === 'NotAllowedError';
          notify(blocked ? 'paused' : 'error');
        });
      }
    }

    function load(position, autoplay) {
      generation += 1;
      ready = false;
      lastWrite = 0;
      blocked = false;
      video.pause();
      pendingPosition = position || 0;
      var variant = (media.source.audio || [])[audioIndex];
      var source = variant ? variant.src : media.source.src;
      video.src = source;
      notify('loading');
      video.load();
      if (autoplay) play();
    }

    function setSubtitle(index) {
      subtitleIndex = index;
      cueTracks.forEach(function (element, i) {
        if (element.track) element.track.mode = index === i ? 'showing' : 'disabled';
      });
      notify();
    }

    function open(next) {
      save(true);
      var resume = next.key && positions.get(next.key);
      media = next;
      audioIndex = 0;
      subtitleIndex = -1;
      video.loop = !next.key;
      if (next.poster) video.poster = next.poster;
      else video.removeAttribute('poster');

      cueTracks.forEach(function (track) { video.removeChild(track); });
      cueTracks = (next.source.subtitles || []).map(function (subtitle) {
        var track = document.createElement('track');
        track.kind = 'subtitles';
        track.label = subtitle.label;
        track.srclang = subtitle.language;
        track.src = subtitle.src;
        video.appendChild(track);
        return track;
      });

      load(resume && !resume.complete ? resume.position : 0, true);
    }

    function stop() {
      save(true);
      generation += 1;
      media = null;
      ready = false;
      video.pause();
      video.removeAttribute('src');
      video.load();
      state = 'idle';
    }

    function retry() {
      if (!media) return;
      load(video.ended ? 0 : ready ? video.currentTime : pendingPosition, true);
    }

    function setAudio(index) {
      if (!media || !media.source.audio || !media.source.audio[index] || index === audioIndex) return;
      var resume = ready ? video.currentTime : pendingPosition;
      var autoplay = !video.paused;
      save(true);
      audioIndex = index;
      load(resume, autoplay);
    }

    video.addEventListener('loadedmetadata', function () {
      if (!media) return;
      var resume = pendingPosition;
      pendingPosition = 0;
      ready = true;
      if (resume > 0) seek(Math.min(resume, Math.max(0, duration() - 0.25)));
      setSubtitle(subtitleIndex);
    });
    video.addEventListener('canplay', function () {
      if (media) notify(video.paused ? 'paused' : 'playing');
    });
    video.addEventListener('waiting', function () {
      if (media && !video.paused) notify('loading');
    });
    video.addEventListener('playing', function () {
      if (media) notify('playing');
    });
    video.addEventListener('pause', function () {
      if (!media || !ready || video.ended || !video.paused) return;
      save(true);
      notify('paused');
    });
    video.addEventListener('ended', function () {
      if (!media) return;
      save(true);
      notify('ended');
    });
    video.addEventListener('timeupdate', function () {
      if (!media || !ready) return;
      save(false);
      notify();
    });
    video.addEventListener('seeked', function () { save(true); });
    video.addEventListener('error', function () {
      if (media && video.error) notify('error');
    });
    video.addEventListener('volumechange', function () { if (media) notify(); });

    return {
      open: open,
      stop: stop,
      retry: retry,
      seek: seek,
      snapshot: snapshot,
      setAudio: setAudio,
      setSubtitle: setSubtitle,
      flush: function () { save(true); },
      toggle: function () {
        if (state === 'error') retry();
        else if (video.paused || video.ended) play();
        else video.pause();
      },
      mute: function () { video.muted = !video.muted; }
    };
  }

  function createPlatform(live, api, onChange) {
    var subscription = null, subscribing = false, sequence = -1, disposed = false;
    function snapshot() {
      var state = live.state(), audio = state.audioTracks || [], subtitles = state.subtitleTracks || [];
      function selected(tracks) {
        for (var i = 0; i < tracks.length; i++) if (tracks[i].selected) return i;
        return -1;
      }
      return {state: state.error ? 'error' : state.ended ? 'ended' : state.buffering ? 'loading' : state.paused ? 'paused' : 'playing',
        position: (state.positionMs || 0) / 1000, duration: (state.durationMs || 0) / 1000,
        paused: state.paused, muted: state.muted, error: state.error, seekable: state.seekable === true,
        audio: selected(audio), subtitle: selected(subtitles), audioTracks: audio, subtitleTracks: subtitles};
    }
    function receive(state) {
      if (!state || disposed || !live.receive(state)) return;
      onChange(snapshot());
      if (!subscription && !subscribing) {
        subscribing = true;
        api.call('player.subscribe').then(function (reply) {
          subscribing = false;
          if (disposed) { api.call('player.unsubscribe', {subscription: reply.subscription}).catch(function () {}); return; }
          subscription = reply.subscription; sequence = -1;
          receive(reply.state);
        }, function () { subscribing = false; });
      }
    }
    var removeListener = api.onEvent(function (event) {
      if (event.subscription !== subscription || event.sequence <= sequence || !/^player\.(state|tracks|error)$/.test(event.event)) return;
      sequence = event.sequence;
      receive(event.value);
    });
    function command(op, args) {
      var ref = live.state().ref, generation = live.state().generation;
      return live.control(op, args).then(receive, function (error) {
        if (disposed || live.state().ref !== ref || live.state().generation !== generation) return;
        var state = snapshot(); state.state = 'error'; state.error = error.code || 'UNAVAILABLE'; onChange(state);
      });
    }
    return {
      receive: receive,
      snapshot: snapshot,
      toggle: function () { return live.state().error || live.state().ended ? command('player.retry') : command('player.setPaused', {paused: !live.state().paused}); },
      retry: function () { return command('player.retry'); },
      seek: function (seconds) {
        if (live.state().seekable && isFinite(seconds)) return command('player.seek', {positionMs: Math.max(0, Math.round(seconds * 1000))});
      },
      mute: function () { return command('player.setMuted', {muted: !live.state().muted}); },
      setAudio: function (index) { return command('player.selectTrack', {kind: 'audio', index: index}); },
      setSubtitle: function (index) { return command('player.selectTrack', {kind: 'subtitle', index: index}); },
      flush: function () { return live.poll().then(receive, function () {}); },
      dispose: function () {
        disposed = true; removeListener();
        if (subscription) api.call('player.unsubscribe', {subscription: subscription}).catch(function () {});
        subscription = null;
      }
    };
  }

  root.FervoPlayback = { create: create, createPlatform: createPlatform };
}(window));
