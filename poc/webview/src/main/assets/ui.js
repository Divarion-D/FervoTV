'use strict';
(function () {
    function el(id) { return document.getElementById(id); }
    var catalog = el('catalog'), controls = el('controls'), status = el('status');
    var items = [], active, origin, offset = 0, full = false, busy = false;
    var timer, retry, polling = false;

    function action(work) {
        clearTimeout(timer);
        if (busy) return;
        busy = true;
        el('retry').hidden = true;
        work().then(function () { busy = false; }, function (error) {
            busy = false;
            retry = work;
            status.textContent = 'Ошибка: ' + error.message;
            el('retry').hidden = false;
        });
    }

    function display(state) {
        if (!active || state.ref !== active.ref) return;
        var phase = 'Воспроизведение';
        el('pause').textContent = state.paused ? 'Продолжить' : 'Пауза';
        if (state.error) phase = 'Ошибка: ' + state.error;
        else if (state.buffering) phase = 'Загрузка';
        else if (state.paused) phase = 'Пауза';
        status.textContent = phase + ' · ' + active.title + ' · ' + Math.floor(state.positionMs / 1000) + ' с';
        if (state.error) {
            retry = function () { return show(active, full); };
            el('retry').hidden = false;
        }
    }

    function show(item, fullscreen) {
        if (fullscreen && !full) {
            origin = item;
            offset = catalog.scrollTop;
        }
        return Pilot.call('player.open', {ref: item.ref}).then(function () {
            return Pilot.call('player.present', {mode: fullscreen ? 'full' : 'preview'});
        }).then(function (state) {
            active = item;
            full = fullscreen;
            catalog.hidden = full;
            controls.hidden = !full;
            el('switch').hidden = item.kind !== 'live' || items.filter(function (row) { return row.kind === 'live'; }).length < 2;
            el('seek').hidden = item.kind === 'live';
            el('pause').hidden = item.kind === 'live';
            items.forEach(function (row) { el(row.ref).setAttribute('aria-pressed', String(row === active)); });
            if (full) el(item.kind === 'live' ? 'switch' : 'seek').focus();
            display(state);
        });
    }

    function back() {
        clearTimeout(timer);
        if (busy) return true;
        if (!active) return false;
        var previous = full ? origin : active;
        action(function () {
            var restore;
            if (full && previous.kind === 'live') {
                restore = show(previous, false);
            } else {
                restore = Pilot.call('player.close').then(function () {
                    active = null;
                    full = false;
                    controls.hidden = true;
                    catalog.hidden = false;
                    status.textContent = 'Выберите канал или фильм';
                    items.forEach(function (row) { el(row.ref).setAttribute('aria-pressed', 'false'); });
                });
            }
            return restore.then(function () {
                el(previous.ref).focus();
                if (origin) catalog.scrollTop = offset;
                origin = null;
            });
        });
        return true;
    }

    function list() {
        return Pilot.call('hello').then(function (info) {
            if (info.version !== 1) throw new Error('VERSION');
            return Pilot.call('catalog.list');
        }).then(function (result) {
            items = result;
            el('rows').textContent = '';
            items.forEach(function (item) {
                var button = document.createElement('button');
                button.id = item.ref;
                button.setAttribute('data-kind', item.kind);
                button.textContent = item.title;
                button.setAttribute('aria-pressed', 'false');
                button.onclick = function () {
                    action(function () { return show(item, item.kind !== 'live' || active === item); });
                };
                el('rows').appendChild(button);
            });
            if (items.length) el(items[0].ref).focus();
            status.textContent = 'Выберите канал или фильм';
        });
    }

    window.pilotBack = back;
    el('back').onclick = back;
    el('retry').onclick = function () { action(retry); };
    el('switch').onclick = function () {
        action(function () {
            var live = items.filter(function (row) { return row.kind === 'live'; });
            var next = live[(live.indexOf(active) + 1) % live.length];
            return show(next, true);
        });
    };
    el('pause').onclick = function () {
        action(function () {
            return Pilot.call('player.state').then(function (s) {
                return Pilot.call('player.setPaused', {paused: !s.paused});
            }).then(display);
        });
    };
    el('seek').onclick = function () {
        action(function () {
            return Pilot.call('player.state').then(function (s) {
                return Pilot.call('player.seek', {positionMs: Math.min(s.durationMs, s.positionMs + 5000)});
            });
        });
    };
    document.addEventListener('keydown', function (event) {
        if ([27,461,10009].indexOf(event.keyCode) >= 0 && back()) { event.preventDefault(); return; }
        if (event.keyCode < 37 || event.keyCode > 40) return;
        event.preventDefault();
        if (busy) return;
        var buttons = Array.prototype.slice.call((full ? controls : catalog).querySelectorAll('button:not([hidden])'));
        if (!el('retry').hidden) buttons.push(el('retry'));
        var delta = event.keyCode === 37 || event.keyCode === 38 ? -1 : 1;
        var index = Math.min(buttons.length - 1, Math.max(0, buttons.indexOf(document.activeElement) + delta));
        if (index < 0) return;
        var button = buttons[index];
        button.focus();
        clearTimeout(timer);
        var item = items.filter(function (row) { return row.ref === button.id; })[0];
        if (!full && item && item.kind === 'live' && item !== active) {
            timer = setTimeout(function () { action(function () { return show(item, false); }); }, 600);
        }
    });
    setInterval(function () {
        if (!active || busy || polling || document.hidden) return;
        polling = true;
        Pilot.call('player.state').then(function (state) {
            polling = false;
            if (!busy) display(state);
        }, function (error) {
            polling = false;
            status.textContent = 'Ошибка: ' + error.message;
        });
    }, 500);
    action(list);
}());
