'use strict';
// Browser fixture transport for the same UI. Android packages the MessagePort implementation instead.
window.Pilot = (function () {
    var base = 'http://127.0.0.1:8765';
    var rows = [{ref:'hls', kind:'live', title:'Test HLS'}, {ref:'ts', kind:'live', title:'Test MPEG-TS AVC AAC'},
        {ref:'vod', kind:'movie', title:'Test multi audio subtitles'}];
    var paths = {hls:'/live/hls.m3u8', ts:'/live/avc.ts', vod:'/multi.mp4'};
    var video = document.createElement('video'), ref = null, generation = 0;
    video.setAttribute('playsinline', '');
    document.body.insertBefore(video, document.body.firstChild);
    function save() {
        if (ref === 'vod' && video.readyState && video.currentTime > 0) {
            localStorage.setItem('fervo.pilot.vodMs', String(Math.round(video.currentTime * 1000)));
        }
    }
    function state() {
        return {ref:ref, generation:generation, positionMs:Math.round(video.currentTime * 1000),
            durationMs:isFinite(video.duration) ? Math.round(video.duration * 1000) : 0,
            buffering:!!ref && video.readyState < 3, paused:video.paused, error:video.error && 'FORMAT'};
    }
    video.addEventListener('timeupdate', save);
    window.addEventListener('pagehide', save);
    function call(op, args) {
        return Promise.resolve().then(function () {
            switch (op) {
            case 'hello': return {version:1, engine:'html-video', livePreview:true};
            case 'catalog.list': return rows;
            case 'player.open':
                if (!Object.prototype.hasOwnProperty.call(paths, args.ref)) throw new Error('INVALID');
                if (ref !== args.ref || video.error) {
                    save();
                    ref = args.ref;
                    generation++;
                    var pos = ref === 'vod' ? Number(localStorage.getItem('fervo.pilot.vodMs')) : 0;
                    video.onloadedmetadata = function () { if (pos > 0) video.currentTime = pos / 1000; };
                    video.src = base + paths[ref];
                    var openedGeneration = generation;
                    var playing;
                    try { playing = video.play(); }
                    catch (error) { ref = null; throw error; }
                    if (playing) return playing.then(state, function (error) {
                        if (generation === openedGeneration) ref = null;
                        throw error;
                    });
                }
                break;
            case 'player.present':
                video.className = args.mode === 'full' ? 'full' : '';
                break;
            case 'player.setPaused':
                if (ref !== 'vod' || typeof args.paused !== 'boolean') throw new Error('INVALID');
                if (args.paused) video.pause();
                else { var resumed = video.play(); if (resumed) return resumed.then(state); }
                break;
            case 'player.seek':
                if (ref !== 'vod' || !isFinite(args.positionMs)) throw new Error('INVALID');
                video.currentTime = args.positionMs / 1000;
                break;
            case 'player.close':
                save();
                ref = null;
                video.onloadedmetadata = null;
                video.pause();
                video.removeAttribute('src');
                video.load();
                video.className = '';
                break;
            case 'player.state': break;
            default: throw new Error('UNSUPPORTED');
            }
            return state();
        });
    }
    return {call:call};
}());
