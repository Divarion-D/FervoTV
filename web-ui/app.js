(function () {
  'use strict';
  var i18n = window.FervoI18n, t = i18n.t;

  var data = window.FervoData;
  var sources = data.connected && window.fervoSources;
  if (sources) sources.bind({esc: esc, attr: attr, control: control, settingText: settingText,
    header: header, openPage: openPage, openLayer: openLayer, updatePage: updatePage, back: back,
    isEditing: function (draft) { return frame().page.playlist === draft; }});
  var library = data.library;
  var discovery = data.discovery;
  var settingsApi = data.connected && data.settings;
  var catalogs = data.catalogs;
  var minute = data.minute;
  var shell = document.getElementById('shell');
  var main = document.getElementById('main');
  var player = document.getElementById('player');
  var overlay = document.getElementById('overlay');
  var navigation = document.getElementById('navigation');
  var notice = document.getElementById('notice');
  var modeQuery = /(?:\?|&)mode=(mobile|tv)(?:&|$)/.exec(location.search);
  var tv = isTV();
  var railExpanded = false;
  var railReturnFocus = null;
  var guide = null;
  var previewId = null;
  var suppressPreview = false;
  var lastLive = null;
  var recallLive = null, channelDigits = '', channelDigitTimer;
  var playback = null;
  var video = null;
  var playerLayer = null;
  var playerMedia = null;
  var cancelledNext = null, endingRef = null;
  var episodeRequest = 0;
  var transportFocus = 'player-toggle';
  var noticeTimer;
  var fileFocus = null;
  window.fervoFileChoiceDone = function () {
    var id = fileFocus; fileFocus = null;
    if (id) requestAnimationFrame(function () { focusById(id, true); });
  };
  var now = Date.now();

  var sections, themes, settingSections, labels;
  function localizeLabels() {
    sections = [
    { id: 'home', label: t("home"), icon: 'home' },
    { id: 'channels', label: t("channels"), icon: 'screen' },
    { id: 'guide', label: t("guide"), icon: 'calendar' },
    { id: 'movies', label: t("movies"), icon: 'film' },
    { id: 'series', label: t("series"), icon: 'layers' },
    { id: 'search', label: t("search"), icon: 'search' },
    { id: 'favorites', label: t("favorites"), icon: 'heart' },
    { id: 'settings', label: t("settings"), icon: 'gear' }
  ];
    themes = {
    graphite: { name: t("warm_graphite"), background: '#1f1b18' },
    fjord: { name: t("northern_fjord"), background: '#131e2b' },
    pine: { name: t("pine_forest"), background: '#15221f' },
    plum: { name: t("wild_plum"), background: '#251b2c' }
  };
    settingSections = [
    { id: 'quick', label: t("quick_settings"), icon: 'spark', meta: t("3_settings"),
      description: t("essentials_before_watching"), keywords: t("shadows_sound_mute_scale_fill_screen") },
    { id: 'interface', label: t("appearance"), icon: 'picture', meta: t("4_settings"),
      description: t("depth_theme_and_interface_layout"), keywords: t("shadows_depth_phone_tv_palette_graphite_fjord_pine_forest_wild_plum") },
    { id: 'playback', label: t("player"), icon: 'play', meta: t("2_settings"),
      description: t("sound_at_startup_and_frame_size"), keywords: t("player_mute_scale_fill_screen_picture") },
    { id: 'guide', label: t("tv_guide"), icon: 'calendar', meta: t("3_settings"),
      description: t("schedule_time_and_available_days"), keywords: t("epg_xmltv_time_zone_now") },
    { id: 'sources', label: t("sources"), icon: 'layers', meta: t("4_items"),
      description: t("library_playlists_and_connections"), keywords: t("add_playlist_m3u_m3u8_link_file_xtream_xmltv_catalog_channels_movies_series") },
    { id: 'about', label: t("about"), icon: 'info', meta: 'Fervo TV',
      description: t("demo_and_data_on_this_device"), keywords: t("version_favorites_watching_storage") }
  ];
    labels = { channels: t("channels"), movies: t("movies"), series: t("series") };
    if (settingsApi) {
      settingSections.forEach(function (section) { section.meta = ''; });
      settingSections[5].description = t('app_version_changelog_and_licenses');
    }
  }
  localizeLabels();
  var icons = {
    plus: '<path d="M12 5v14M5 12h14"/>',
    link: '<path d="m9 15 6-6m-5.5-.5 3.8-3.8a4.2 4.2 0 0 1 6 6l-3.8 3.8m-7-5-3.8 3.8a4.2 4.2 0 0 0 6 6l3.8-3.8"/>',
    file: '<path d="M5 4a2 2 0 0 1 2-2h7l5 5v13a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2ZM14 2v6h5M9 12h6m-6 4h4"/>',
    playlist: '<path d="M4 5h16M4 11h8M4 17h5"/><path fill="currentColor" d="m15 12 6 4-6 4Z"/>',
    home: '<path d="m3 10 9-7 9 7v9a2 2 0 0 1-2 2h-4v-7H9v7H5a2 2 0 0 1-2-2Z"/>',
    screen: '<rect x="3" y="5" width="18" height="13" rx="3"/><path d="M8 22h8m-4-4v4"/>',
    calendar: '<rect x="3" y="5" width="18" height="16" rx="3"/><path d="M7 3v4m10-4v4M3 10h18m-13 5h2m4 0h2"/>',
    film: '<rect x="3" y="3" width="18" height="18" rx="3"/><path d="M8 3v18m8-18v18M3 9h5m8 0h5M3 15h5m8 0h5M8 12h8"/>',
    layers: '<rect x="3" y="3" width="18" height="13" rx="3"/><path d="M6 20h12m-7-13 4 2.5-4 2.5Z" />',
    search: '<circle cx="10.8" cy="10.8" r="6.1"/><path d="m15.4 15.4 4.1 4.1"/>',
    heart: '<path d="M20.5 9.1c0 3.8-8.5 8.8-8.5 8.8s-8.5-5-8.5-8.8A4.4 4.4 0 0 1 12 7.5a4.4 4.4 0 0 1 8.5 1.6Z"/>',
    play: '<path fill="currentColor" stroke="none" d="M8 4.5a1 1 0 0 0-1.6.8v13.4a1 1 0 0 0 1.6.8l10.3-6.7a1 1 0 0 0 0-1.6Z"/>',
    pause: '<path stroke-width="3.1" d="M9 5.5v13m6-13v13"/>',
    left: '<path d="m14 6-6 6 6 6"/>',
    right: '<path d="m10 6 6 6-6 6"/>',
    back: '<path d="m11 5-7 7 7 7m-6-7h15"/>',
    down: '<path d="m6 10 6 6 6-6"/>',
    close: '<path d="m6 6 12 12M18 6 6 18"/>',
    clock: '<circle cx="12" cy="12" r="8.5"/><path d="M12 7v5l3 2"/>',
    mountain: '<path d="m2.8 18 6.1-9 3.2 4.7 3.2-6 5.9 10.3Zm5.3-7.5 1.2 1.2 1.1-.6m3.7-.5 1.4 1.1 1.4-1.1"/>',
    orbit: '<circle cx="12" cy="12" r="6"/><ellipse cx="12" cy="12" rx="10" ry="3.6" transform="rotate(-35 12 12)"/>',
    music: '<path d="M10 17V6l9-2v11M10 16.7a2.8 2.2 0 1 1-2.8-2.2c1.5 0 2.8 1 2.8 2.2Zm9-2a2.8 2.2 0 1 1-2.8-2.2c1.5 0 2.8 1 2.8 2.2Z"/>',
    compass: '<circle cx="12" cy="12" r="8.5"/><path d="m9 15 1.9-4.1L15 9l-1.9 4.1Z"/>',
    spark: '<path d="M12 2.5 14.2 9l7.3 3-7.3 3-2.2 6.5L9.8 15 2.5 12l7.3-3Z"/>',
    picture: '<rect x="3" y="4" width="18" height="16" rx="3"/><path d="m3.5 16 4.7-4.6 3.4 3.4 3.1-2.2 5.8 5"/><circle cx="15.7" cy="8.3" r="1"/>',
    volume: '<path d="M4 10h4l4-4v12l-4-4H4Zm11-1a4 4 0 0 1 0 6m2-8a7 7 0 0 1 0 10"/>',
    mute: '<path d="M4 10h4l4-4v12l-4-4H4Zm11 0 5 5m0-5-5 5"/>',
    captions: '<rect x="3" y="5" width="18" height="14" rx="3"/><path d="M6.5 11h4m3 0h4m-11 4h11"/>',
    audio: '<path d="M4 13v-2a8 8 0 1 1 16 0v2m-13 5H5a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2h2Zm10 0h2a2 2 0 0 0 2-2v-3a2 2 0 0 0-2-2h-2Z"/>',
    full: '<path d="M4 9V4h5m6 0h5v5m0 6v5h-5m-6 0H4v-5"/>',
    retry: '<path d="M4 9a8 8 0 1 1 .8 7m-.8-7V4m0 5h5"/>',
    next: '<path fill="currentColor" stroke="none" d="M5 5v14l11-7z"/><path d="M19 6v12"/>',
    check: '<path d="m5 12 4 4 10-10"/>',
    info: '<circle cx="12" cy="12" r="8.5"/><path d="M12 11v6m0-10v.2"/>',
    grid: '<rect x="3" y="3" width="18" height="18" rx="3"/><path d="M8 3v18m-5-12h18M3 15h18"/>',
    gear: '<circle cx="12" cy="12" r="3"/><path d="M9.8 3h4.4l.6 2.8 1.5.9 2.8-.9 2.2 3.8-2.1 1.9v1.8l2.1 1.9-2.2 3.8-2.8-.9-1.5.9-.6 2.8H9.8l-.6-2.8-1.5-.9-2.8.9-2.2-3.8 2.1-1.9v-1.8L2.7 9.6l2.2-3.8 2.8.9 1.5-.9Z"/>'
  };

  function isTV() {
    if (modeQuery) return modeQuery[1] === 'tv';
    return /webos|web0s|smart-tv|android tv/i.test(navigator.userAgent) || window.innerWidth >= 1000;
  }

  function el(id) { return document.getElementById(id); }

  function esc(value) {
    return String(value == null ? '' : value).replace(/&/g, '&amp;').replace(/</g, '&lt;')
      .replace(/>/g, '&gt;').replace(/"/g, '&quot;').replace(/'/g, '&#39;');
  }

  function icon(name, extra) {
    return '<svg class="icon ' + (extra || '') + '" viewBox="0 0 24 24" fill="none" stroke="currentColor" ' +
      'stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false">' +
      (icons[name] || icons.picture) + '</svg>';
  }

  function attr(name, value) { return ' ' + name + '="' + esc(value) + '"'; }

  function control(id, action, body, classes, attrs) {
    return '<button type="button"' + attr('id', id) + attr('class', classes || 'button') +
      attr('data-action', action) + (attrs || '') + '>' + body + '</button>';
  }

  function iconButton(id, action, glyph, label, extra) {
    return control(id, action, icon(glyph), 'button icon-button',
      attr('aria-label', label) + attr('title', label) + (extra || ''));
  }

  function two(n) { return n < 10 ? '0' + n : String(n); }

  function time(ms) {
    return i18n.date(ms, {hour: '2-digit', minute: '2-digit'});
  }

  function dateLabel(ms) {
    return i18n.date(ms, {day: 'numeric', month: 'long'});
  }

  function dateHeading(offset) {
    var day = data.day(offset, now).start;
    var labelsByDay = { '-1': t("yesterday"), '0': t("today"), '1': t("tomorrow") };
    return (labelsByDay[String(offset)] || i18n.date(day, {weekday: 'short'})) + ', ' + dateLabel(day);
  }

  function mediaTime(seconds) {
    seconds = Math.max(0, Math.floor(seconds || 0));
    var hours = Math.floor(seconds / 3600);
    var minutes = Math.floor(seconds / 60) % 60;
    return (hours ? hours + ':' + two(minutes) : minutes) + ':' + two(seconds % 60);
  }

  function durationLabel(minutes) {
    if (!minutes) return t("duration_unknown");
    var hours = Math.floor(minutes / 60);
    return (hours ? hours + t("h") : '') + (minutes % 60) + t("min");
  }

  function clockLabel() { return i18n.date(now, {weekday: 'short', day: 'numeric', month: 'long'}); }

  function clamp(x, min, max) { return Math.min(max, Math.max(min, x)); }

  function programmeProgress(show) {
    return show ? clamp(Math.round(100 * (now - show.start) / (show.end - show.start)), 0, 100) : 0;
  }

  function isCurrent(show) { return show && !show.gap && show.start <= now && now < show.end; }

  function loadStore(key) {
    try {
      var value = JSON.parse(localStorage.getItem((data.connected ? 'fervo-tv.playlist.' : 'fervo-tv.') + key));
      return value && typeof value === 'object' && !Array.isArray(value) ? value : {};
    } catch (error) {
      return {};
    }
  }

  function writeStore(key, value) {
    try { localStorage.setItem((data.connected ? 'fervo-tv.playlist.' : 'fervo-tv.') + key, JSON.stringify(value)); }
    catch (error) { return false; }
    return true;
  }

  var favorites = data.connected ? (data.favorites || (data.favorites = {})) : loadStore('favorites');
  if (data.connected) catalogs.channels.forEach(function (row) {
    if (row.favorite) favorites[contentKey('channels', row.id)] = true;
  });
  var positions = library ? library.positions : loadStore('positions');
  var settings = settingsApi ? settingsApi.values : data.connected ? {} : loadStore('settings');
  if (settingsApi) {
    settingsApi.bind({esc: esc, attr: attr, control: control, settingText: settingText,
      settingToggle: settingToggle, settingValue: settingValue, dialogOption: dialogOption,
      openLayer: openLayer, topLayer: topLayer, back: back, updatePage: updatePage,
      restoreFocus: focusById, stateChanged: syncSettingsControls,
      tell: tell, changed: function (key) {
        if (data.guide && (key === 'epgShift' || key === 'epgDays')) data.guide.invalidate();
        setMode(); refreshOnBack = true;
      }, page: function () { return frame().page; }});
    settingSections.forEach(function (section) { section.meta = ''; });
    settingSections[5].description = t("app_version_changelog_and_licenses");
  }
  var positionStore = {
    get: function (key) { return positions[key]; },
    set: function (key, value) {
      positions[key] = value;
      writeStore('positions', positions);
    }
  };

  function contentKey(kind, id, season, number) {
    if (library && kind === 'episode') return kind + ':' + id;
    return kind + ':' + id + (kind === 'episode' ? ':' + season + ':' + number : '');
  }

  function positionPercent(key) {
    var saved = positionStore.get(key);
    if (saved && saved.complete) return 100;
    return saved && saved.duration > 0 ? clamp(Math.round(100 * saved.position / saved.duration), 0, 100) : 0;
  }

  function hasResume(key) {
    var saved = positionStore.get(key);
    return !!(saved && !saved.complete && saved.position >= 0.5);
  }

  function isFavorite(kind, id) {
    if ((data.live && kind === 'channels') || (library && kind !== 'channels')) { var row = data.item(kind, id); return !!(row && row.favorite); }
    return !!favorites[contentKey(kind, id)];
  }

  function favoriteButton(kind, item, id, extra) {
    var selected = isFavorite(kind, item.id);
    var label = selected ? t("remove_from_favorites") : t("add_to_favorites");
    return control(id, 'favorite', icon('heart'), 'button icon-button favorite-button' +
      (selected ? ' is-selected' : '') + (extra ? ' ' + extra : ''), attr('aria-label', label) +
      attr('title', label) + attr('aria-pressed', selected) + attr('data-kind', kind) + attr('data-id', item.id));
  }

  function progress(value, label, extra) {
    return '<span class="meter"' + (label ? ' role="progressbar" aria-valuemin="0" aria-valuemax="100"' +
      attr('aria-valuenow', value) + attr('aria-label', label) : ' aria-hidden="true"') + (extra || '') +
      '><span class="meter-fill" style="width:' + value + '%"></span></span>';
  }

  function logo(channel) {
    return '<span class="channel-logo tone-' + esc(channel.tone) + '" aria-hidden="true">' +
      (channel.logo ? '<img alt="" style="width:100%;height:100%;object-fit:contain"' + attr('src', channel.logo) + attr('data-logo-title', channel.title.slice(0, 2).toUpperCase()) + '>' :
        (channel.glyph ? icon(channel.glyph) : esc(channel.initials || channel.title.slice(0, 2).toUpperCase()))) + '</span>';
  }

  function art(item, src, type, placeholder) {
    return '<span class="art art-' + type + ' tone-' + esc(item.tone) + (src ? ' has-art' : '') + '">' +
      '<span class="art-fallback" aria-hidden="true">' + icon(type === 'poster' ? 'film' : 'picture') +
      '<span>' + esc(src ? '' : placeholder) + '</span></span>' +
      (src ? '<img draggable="false" alt=""' + attr('src', src) + attr('data-fallback-title', placeholder) + '>' : '') +
      '</span>';
  }

  function dateClock() {
    return '<div class="clock" aria-label="' + t("local_time") + '">' + icon('clock') +
      '<div><strong id="clock-time">' + time(now) + '</strong><span id="clock-date">' + clockLabel() + '</span></div></div>';
  }

  function header(title, tools, className) {
    return '<header class="page-header ' + (className || '') + '"><h1>' + esc(title) + '</h1>' +
      (tools || '') + '</header>';
  }

  function empty(title, body, glyph) {
    return '<div class="empty-state">' + icon(glyph || 'grid') + '<strong>' + esc(title) + '</strong>' +
      '<p>' + esc(body) + '</p></div>';
  }

  function chip(id, action, value, text, selected, glyph) {
    return control(id, action, (glyph ? icon(glyph) : '') + '<span>' + esc(text) + '</span>',
      'button chip' + (selected ? ' is-selected' : ''), attr('data-value', value) + attr('aria-pressed', selected));
  }

  function renderNavigation() {
    el('brand').innerHTML = '<div class="brand-mark" aria-hidden="true"><svg viewBox="0 0 38 38" focusable="false">' +
      '<path fill="currentColor" d="M21.5 5c.3 5.6 6.8 8.8 7.3 15.4.4 6.6-4.2 11.2-10.2 11.2-5.7 0-9.5-3.8-9.5-9 0-4.6 2.9-7.9 5.7-11.1-.1 2.9.4 4.2 1.5 5.3C16.1 11.4 18.6 7.2 21.5 5Z"/>' +
      '<path class="brand-cutout" d="M17 18.4c0-.7.7-1 1.2-.7l5.5 3.6c.5.4.5 1.1 0 1.4l-5.5 3.6c-.5.3-1.2 0-1.2-.7Z"/>' +
      '</svg></div><span class="brand-name">Fervo<span> TV</span></span>';
    var links = sections.map(function (item) {
      return control('nav-' + item.id, 'navigate', icon(item.icon) + '<span>' + item.label + '</span>',
        'nav-item', attr('data-value', item.id) + attr('aria-label', item.label) + attr('title', item.label));
    });
    navigation.innerHTML = '<div class="nav-primary">' + links.slice(0, 5).join('') +
      '</div><div class="nav-tools">' + links.slice(5).join('') + '</div>';
  }

  function activeSection() {
    var screen = frame().page.screen;
    return screen === 'movie' ? 'movies' : (screen === 'show' ? 'series' : screen);
  }

  function setRailExpanded(expanded) {
    railExpanded = tv && expanded;
    document.documentElement.classList.toggle('rail-expanded', railExpanded);
  }

  function closeRail(reveal) {
    setRailExpanded(false);
    var previous = el(railReturnFocus);
    if (previous && main.contains(previous) && focusNode(previous, reveal !== false)) return;
    if (guide && focusGuideEntry()) return;
    focusNode(mainFocus(), reveal !== false);
    setRailExpanded(false);
  }

  function markNavigation() {
    var active = activeSection();
    sections.forEach(function (item) {
      var button = el('nav-' + item.id);
      if (item.id === active) {
        button.classList.add('is-selected');
        button.setAttribute('aria-current', 'page');
      } else {
        button.classList.remove('is-selected');
        button.removeAttribute('aria-current');
      }
    });
  }

  function channelCount(length) {
    return i18n.count('channels', length);
  }

  function channelTiming(channel) {
    var schedule = data.onAir(channel, now);
    var show = schedule.current;
    var following = schedule.next;
    if (!show) return '<span class="channel-current muted">' + t("no_programme") + '</span>';
    return '<span class="channel-current" title="' + esc(show.title) + '">' + esc(show.title) + '</span>' +
      '<span class="channel-times"><span>' + time(show.start) + '–' + time(show.end) + '</span>' +
      progress(programmeProgress(show), null) + '</span>' +
      (following ? '<span class="channel-next" title="' + esc(following.title) + '">' +
        t("next") + time(following.start) + ' ' + esc(following.title) + '</span>' : '');
  }

  function channelRow(channel) {
    var body = '<span class="channel-number">' + two(channel.number) + '</span>' + logo(channel) +
      '<span class="channel-copy"><span class="channel-name" title="' + esc(channel.title) + '">' + esc(channel.title) +
      '</span><span class="channel-timing"' + attr('data-timing', channel.id) + '>' + channelTiming(channel) + '</span></span>' +
      (channel.id === lastLive ? '<span class="last-watched" title="' + t("last_watched") + '" aria-label="' + t("last_watched") + '">' +
        icon('play') + '</span>' : '');
    return '<div class="channel-row">' + control('ch-' + channel.id, 'live', body, 'channel-open',
      attr('data-id', channel.id) + attr('aria-label', t("watch_live") + channel.title)) +
      favoriteButton('channels', channel, 'ch-favorite-' + channel.id, 'mobile-only') + '</div>';
  }

  function visibleChannels(page) {
    if (data.live) return page.filter === 'favorites' ? data.live.items.filter(function (row) { return row.favorite; }) : data.live.items;
    return catalogs.channels.filter(function (channel) {
      if (page.filter === 'favorites') return isFavorite('channels', channel.id);
      return page.filter === 'all' || page.filter === channel.category;
    });
  }

  function livePage(page) {
    if (data.live) page.filter = data.live.currentFilter;
    var categories = [t("all_channels"), t("favorites"), t("nature"), t("cinema"), t("discovery"), t("music")];
    var keys = ['all', 'favorites', 'Природа', 'Кино', 'Познание', 'Музыка'];
    if (data.connected) {
      keys = ['all', 'favorites'];
      if (data.live) {
        data.liveCategories.forEach(function (c) { keys.push('category:' + c.ref); });
        categories = [t("all_channels"), t("favorites")].concat(data.liveCategories.map(function (c) { return c.title; }));
      } else {
        catalogs.channels.forEach(function (c) { if (c.category && keys.indexOf(c.category) < 0) keys.push(c.category); });
        categories = [t("all_channels"), t("favorites")].concat(keys.slice(2));
      }
    }
    var channels = visibleChannels(page);
    if (!channels.some(function (channel) { return channel.id === page.preview; })) {
      page.preview = channels.length ? channels[0].id : null;
    }
    return '<section class="screen screen-live">' + header(t("live_tv"), dateClock() + (data.live ? control('live-refresh', 'live-refresh', t("refresh_list"), 'button') : '')) +
      '<div class="filter-strip" id="live-filters" data-scroll="filters" aria-label="' + t("channel_categories") + '">' +
      categories.map(function (name, i) {
        return chip('channel-filter-' + i, 'filter', keys[i], name, page.filter === keys[i], i === 1 ? 'heart' : null);
      }).join('') + (data.live && data.live.nextCategory !== null ? control('live-categories-more', 'live-categories-more', t("more_categories"), 'button chip') : '') + '</div>' +
      (data.live && data.live.readError ? '<p role="status">' + t("could_not_refresh_the_list_try_loading_it_again") + '</p>' : '') +
      (channels.length ? '<div class="live-layout"><div class="live-list">' +
        '<div class="section-line"><h2>' + t("channels") + '</h2><span>' + channelCount(channels.length) + '</span></div>' +
        '<div class="channel-scroller" id="channel-scroller" data-scroll="channels">' +
        channels.map(channelRow).join('') + (data.live && data.live.hasMore() ? control('live-more', 'live-more', t("more_channels"), 'button') : '') + '</div></div>' +
        '<section class="preview tv-only" id="preview" data-scroll="preview" aria-label="' + t("channel_preview") + '"></section></div>' :
        page.filter !== 'favorites' ? empty(t("no_channels"), t("there_are_no_channels_in_this_category_yet"), 'screen') : empty(t("no_favorites_yet"), t("add_a_channel_using_the_heart_button"), 'heart')) + '</section>';
  }

  function liveTag() { return '<span class="live-tag"><span></span>' + t("on_air") + '</span>'; }

  function previewTiming(channel) {
    var pair = data.onAir(channel, now);
    var show = pair.current;
    if (!show) return '<p class="preview-summary">' + t("no_programme_for_this_channel") + '</p>';
    return '<div class="preview-time"><span>' + time(show.start) + '</span>' + progress(programmeProgress(show), t("programme_progress")) +
      '<span>' + time(show.end) + '</span></div><p class="preview-summary">' + esc(show.description) + '</p>';
  }

  function previewNext(channel) {
    var next = data.onAir(channel, now).next;
    return next ? '<span>' + t("next_88") + time(next.start) + '</span> <strong>' + esc(next.title) + '</strong>' : '';
  }

  function renderPreview(id) {
    var pane = el('preview');
    var channel = data.item('channels', id);
    if (!pane || !channel || previewId === id) return;
    previewId = id;
    var show = data.onAir(channel, now).current;
    pane.innerHTML = '<div class="preview-frame">' + art(channel, channel.still, 'wide', t("frame_unavailable")) +
      '<div class="preview-shade"></div><div class="preview-top"><div class="live-tags">' +
      liveTag() + (data.live ? '' : '<span class="demo-tag">' + t("demo") + '</span>') + '</div>' +
      favoriteButton('channels', channel, 'preview-favorite') + '</div>' +
      '<div class="preview-heading">' + logo(channel) + '<div><p>' + esc(channel.title) + '</p>' +
      '<h2 id="preview-title">' + (show ? esc(show.title) : t("no_programme")) + '</h2></div></div></div>' +
      '<div class="preview-body"><div id="preview-timing" data-scroll="preview-description" role="region" aria-label="' + t("programme_description") + '" tabindex="-1">' + previewTiming(channel) + '</div>' +
      '<div class="preview-actions">' +
      control('preview-play', 'live', icon('play') + t("watch_live_92"), 'button button-accent', attr('data-id', channel.id)) +
      control('preview-guide', 'guide-for', icon('calendar') + '<span>' + t("guide") + '</span>', 'button button-secondary',
        attr('data-id', channel.id)) + '</div>' +
      '<p class="preview-next" id="preview-next">' + previewNext(channel) + '</p></div>';
    var previous = main.querySelector('.channel-open.is-previewed');
    if (previous) previous.classList.remove('is-previewed');
    var row = el('ch-' + id);
    if (row) row.classList.add('is-previewed');
    if (data.live && !playerLayer && !suppressPreview) {
      if (settingsApi && settings.preview === false) data.live.close().catch(liveError);
      else presentLive(id, false);
    }
  }

  function posterItem(item, kind) {
    var percent = kind === 'movies' ? positionPercent(contentKey(kind, item.id)) : 0;
    var detail = item.year + ' · ' + item.genre;
    return control('card-' + kind + '-' + item.id, 'details', art(item, item.poster, 'poster', item.title) +
      '<span class="poster-caption"><strong>' + esc(item.title) + '</strong><span>' + esc(detail) + '</span>' +
      (percent ? progress(percent, t("watched")) : '') + '</span>', 'poster-card',
      attr('data-kind', kind) + attr('data-id', item.id) + attr('title', item.title));
  }

  function homePage() {
    var film = data.item('movies', data.home.feature);
    var filmAttr = film && attr('data-id', film.id);
    var resume = film && hasResume(contentKey('movies', film.id));
    var live = catalogs.channels.slice(0, 3).map(function (channel) {
      return control('home-live-' + channel.id, 'live', art(channel, channel.still, 'wide', channel.title) +
        '<span class="home-channel-info"><strong>' + esc(channel.title) + '</strong><span data-timing="' +
        esc(channel.id) + '">' + channelTiming(channel) + '</span></span>', 'home-channel',
        attr('data-id', channel.id));
    }).join('');
    var state = discovery && discovery.home();
    return '<section class="screen screen-home">' + header(t("home"), dateClock()) +
      (state && state.pending ? '<p role="status">' + t("loading") + '</p>' : '') +
      (state && (state.error || state.historyError) ? '<p role="status">' + t("could_not_load_part_of_the_home_page") + '</p>' : '') +
      (state ? control('home-refresh', 'home-refresh', t("refresh"), 'button') : '') +
      (film ? '<section class="home-feature">' + art(film, film.still, 'wide', film.title) +
      '<div class="home-feature-copy"><p class="home-meta">' + t("movie") + esc(film.genre) + ' · ' + film.year +
      ' · ' + durationLabel(film.minutes) + '</p><h2>' + esc(film.title) + '</h2><p class="home-deck">' +
      esc(film.teaser || film.description) + '</p><div class="home-actions">' +
      control('home-watch', 'movie', icon('play') + (resume ? t("resume") : t("watch")), 'button button-accent', filmAttr) +
      control('home-details', 'details', t("about_this_movie"), 'button', filmAttr + attr('data-kind', 'movies')) +
      '</div></div></section>' : '') + '<div class="home-heading"><h2>' + t("on_air_now") + '</h2>' +
      control('home-channels', 'navigate', t("all_channels") + icon('right'), 'home-link', attr('data-value', 'channels')) +
      '</div><div class="home-live-list" data-scroll="home-live">' + live + '</div>' +
      (state && state.continue && state.continue.length ? '<div class="home-heading"><h2>' + t("continue_watching") + '</h2></div>' +
        state.continue.map(function (entry) { return groupResult(entry.kind, entry.item, entry, 'continue'); }).join('') : '') +
      '<div class="home-heading"><h2>' + t("movies_and_series") + '</h2></div><div class="poster-grid">' +
      data.home.picks.map(function (pick) { return posterItem(data.item(pick.kind, pick.id), pick.kind); }).join('') +
      '</div>' + (state ? '<div class="home-heading"><h2>' + t("watch_history") + '</h2></div>' +
        (state.history && state.history.length ? state.history.map(function (entry) {
          return groupResult(entry.kind, entry.item, entry, 'history');
        }).join('') : empty(state.historyPending ? t("loading") : state.historyError ? t("no_connection") : t("history_is_empty"), '', 'clock')) +
        (state.next !== null || state.historyError ? control('history-more', 'history-more', state.historyError ? t("retry") : t("more_history"), 'button') : '') : '') + '</section>';
  }

  function catalogPage(page) {
    var kind = page.screen;
    var items = catalogs[kind];
    var state = library && library.sections[kind];
    var genres = ['all'], names = [t("all_genres")];
    if (state) {
      state.categories.forEach(function (category) { genres.push('category:' + category.ref); names.push(category.title); });
    } else items.forEach(function (item) { if (genres.indexOf(item.genre) < 0) { genres.push(item.genre); names.push(item.genre); } });
    return '<section class="screen screen-catalog">' + header(labels[kind], dateClock()) +
      '<div class="filter-strip" id="genre-filters" data-scroll="filters" aria-label="' + t("genres") + '">' +
      genres.map(function (genre, i) {
        return chip('genre-filter-' + i, 'filter', genre, names[i], (state ? state.filter : page.filter) === genre);
      }).join('') + (state && state.nextCategory !== null ? control('library-categories-more', 'library-categories-more', t("more_categories"), 'button chip') : '') +
      '</div>' + (state && state.error ? '<p role="status">' + t("could_not_load_the_catalog") + '</p>' +
        control('library-retry', 'library-retry', t("retry"), 'button') : '') +
      (state && !items.length ? empty(state.pending ? t("loading") : t("catalog_is_empty"), t("choose_another_category_or_source"), 'film') : '') +
      '<div class="poster-grid">' +
      items.filter(function (item) { return state || page.filter === 'all' || item.genre === page.filter; })
        .map(function (item) { return posterItem(item, kind); }).join('') + '</div>' +
      (state && state.next !== null ? control('library-more', 'library-more', t("load_more"), 'button') : '') + '</section>';
  }

  function episodeChoice(series, season, episode) {
    var key = contentKey('episode', library ? episode.ref : series.id, season.number, episode.number);
    var percent = positionPercent(key);
    var status = percent ? (positions[key].complete ? t("watched") : t("watched_115") + percent + '%') : t("not_started");
    return control('episode-' + (library ? episode.ref : season.number + '-' + episode.number), 'episode',
      '<span class="episode-count">' + two(episode.number) + '</span><span class="episode-copy"><strong>' +
      esc(episode.title) + '</strong><span>' + durationLabel(episode.minutes) + ' · ' + status + '</span>' +
      progress(percent, t("watch_progress")) + '</span><span class="episode-play">' + icon('play') + '</span>',
      'episode-row', attr('data-id', series.id) + attr('data-season', season.number) +
      attr('data-episode', episode.number) + (library ? attr('data-ref', episode.ref) : '') + attr('aria-label', t("episode") + episode.number + '. ' + episode.title + '. ' + status));
  }

  function detailPage(page) {
    var kind = page.screen === 'movie' ? 'movies' : 'series';
    var item = data.item(kind, page.id);
    if (!item) return empty(t("details_unavailable"), t("open_the_catalog_again"), 'film');
    var movie = kind === 'movies';
    var resume = hasResume(contentKey(kind, item.id));
    var meta = item.year + ' · ' + item.genre + ' · ' + (movie ? durationLabel(item.minutes) :
      i18n.count('seasons', item.seasons.length));
    var actions = movie ? control('detail-play', 'movie', icon('play') + (resume ? t("resume") : t("watch")),
      'button button-accent', attr('data-id', item.id)) : '';
    var season = movie ? null : item.seasons.filter(function (entry) { return entry.number === page.season; })[0];
    return '<section class="screen screen-detail"><div class="detail-top">' +
      control('detail-back', 'back', icon('back') + '<span>' + t("back") + '</span>', 'button button-back') + '</div>' +
      '<div class="detail-layout">' + art(item, item.poster, 'poster', item.title) +
      '<div class="detail-copy"><p class="detail-type">' + (movie ? t("movie_124") : t("series_125")) + '</p><h1>' +
      esc(item.title) + '</h1><p class="detail-meta">' + esc(meta) + '</p><p class="detail-description">' +
      esc(item.description) + '</p><div class="detail-actions">' + actions +
      favoriteButton(kind, item, 'detail-favorite') + '</div></div></div>' +
      (season ? '<section class="episodes"><h2>' + t("episodes") + '</h2><div class="filter-strip" id="season-filters" data-scroll="seasons">' +
        item.seasons.map(function (entry) {
          return chip('season-' + entry.number, 'season', entry.number, t("season_127") + entry.number, entry === season);
        }).join('') + '</div><div class="episode-list">' +
        season.episodes.map(function (entry) { return episodeChoice(item, season, entry); }).join('') + '</div></section>' : '') +
      (library && !movie && item.episodesLoaded && !item.seasons.length ? empty(t("no_episodes_yet"), '', 'layers') : '') +
      (library && !movie && item.nextEpisode != null ? control('episodes-more', 'episodes-more', t("more_episodes"), 'button', attr('data-id', item.id)) : '') +
      (library && !movie && item.episodeError ? control('episodes-retry', 'episodes-retry', t("retry_loading_episodes"), 'button', attr('data-id', item.id)) : '') +
      '</section>';
  }

  function normalize(value) { return value.toLowerCase().replace(/ё/g, 'е').trim(); }

  function matchesSearch(item, query) {
    var searchText = item.title + ' ' + (item.category || item.genre);
    if (item.seasons) {
      item.seasons.forEach(function (season) {
        season.episodes.forEach(function (episode) { searchText += ' ' + episode.title; });
      });
    }
    return normalize(searchText).indexOf(query) !== -1;
  }

  function groupResult(kind, item, entry, prefix) {
    var channel = kind === 'channels';
    var visual = channel ? logo(item) : art(item, item.poster, 'poster', item.title);
    var playback = entry && entry.playback;
    var unavailable = entry && entry.available === false;
    var saved = unavailable && item.progress;
    var id = (prefix || 'result') + '-' + kind + '-' + (playback ? playback.ref : item.id);
    var action = channel ? 'live' : 'details';
    if (entry && !channel) action = playback && playback.kind === 'episode' ? 'episode' : 'movie';
    return '<div class="result-row">' + control(id, action,
      visual + '<span class="result-copy"><strong>' + esc(item.title) + '</strong><span>' +
      esc(unavailable ? t("source_unavailable") + (item.episodeTitle ? ' · ' + item.episodeTitle : '') :
        playback && playback.kind === 'episode' ? playback.title : channel ? item.category : item.year + ' · ' + item.genre) + '</span>' +
      (saved ? progress(saved.watched ? 100 : saved.durationMs > 0 ? Math.round(saved.positionMs * 100 / saved.durationMs) : 0, t("watched")) : '') +
      '</span>' + (unavailable ? '' : icon(channel || entry ? 'play' : 'right')),
      'result-open', attr('data-id', item.id) + attr('data-kind', kind) + (playback ? attr('data-ref', playback.ref) +
        attr('data-season', playback.season) + attr('data-episode', playback.episode) : '') + (unavailable ? ' disabled' : '')) +
      (unavailable ? '' : favoriteButton(kind, item, prefix ? id + '-favorite' : 'result-favorite-' + kind + '-' + item.id)) + (prefix === 'history' ? control(id + '-remove', 'history-remove', icon('close'),
        'button icon-button', attr('data-ref', playback ? playback.ref : item.ref) + attr('aria-label', t("remove_from_history"))) : '') + '</div>';
  }

  function resultGroups(page) {
    var query = normalize(page.query);
    var isSearch = page.screen === 'search';
    if (isSearch && !query) {
      return empty(t("what_would_you_like_to_watch"), t("enter_a_channel_movie_or_series_title"), 'search');
    }
    var discoveryState = discovery && discovery.collection(page.screen);
    var groupKinds = Object.keys(labels).concat(discovery && isSearch ? ['programmes'] : []);
    var groups = groupKinds.map(function (kind) {
      var remote = discoveryState && discoveryState.query === (isSearch ? page.query.trim() : '') && discoveryState.groups[kind];
      if (kind === 'programmes' || remote) {
        if (!remote) return '';
        var title = kind === 'programmes' ? t("programmes") : labels[kind];
        var rows = remote.items.filter(function (item) { return isSearch || item.favorite; }).map(function (item, index) {
          if (kind !== 'programmes') return groupResult(kind, item);
          return groupResult('channels', Object.assign({}, item.channel, {title: item.title,
            category: item.channel.title + ' · ' + time(item.startMs)}), null, 'programme-' + index);
        }).join('');
        return (rows || remote.pending || remote.error ? '<section class="result-group"><h2>' + title + '</h2>' + rows +
          (remote.pending ? '<p role="status">' + t("loading") + '</p>' : '') +
          (remote.error ? '<p role="status">' + t("could_not_load_results") + '</p>' : '') : '') +
          (remote.error || remote.next !== null ? control('discovery-more-' + kind, 'discovery-more', remote.error ? t("retry") : t("load_more"),
            'button', attr('data-kind', kind)) : '') + (rows || remote.pending || remote.error ? '</section>' : '');
      }
      var cache = data.live && kind === 'channels' && data.live.collections[page.screen];
      var items = cache ? (cache.query === (isSearch ? page.query.trim() : '') ? cache.items : []) : catalogs[kind];
      var found = items.filter(function (item) {
        return isSearch ? (cache ? true : matchesSearch(item, query)) : isFavorite(kind, item.id);
      });
      return found.length ? '<section class="result-group"><div class="section-line"><h2>' + labels[kind] +
        '</h2><span>' + i18n.number(found.length) + '</span></div>' +
        found.map(function (item) { return groupResult(kind, item); }).join('') + '</section>' : '';
    }).join('');
    var collection = data.live && data.live.collections[page.screen];
    var more = collection && (collection.dirty || collection.nextOffset != null) ?
      (collection.dirty ? '<p role="status">' + t("could_not_load_channels") + '</p>' : '') +
      control('collection-more', 'collection-more', collection.dirty ? t("retry_channels") : t("more_channels"), 'button') : '';
    if (collection && collection.pending && !groups) return empty(t("loading"), '', 'search');
    if (collection && collection.dirty && !groups) return empty(t("no_connection"), t("try_loading_channels_again"), 'screen') + more;
    return groups ? groups + more : (isSearch ?
      empty(t("nothing_found"), t("try_another_title_or_genre"), 'search') :
      empty(t("no_favorites_yet"), t("mark_channels_movies_or_series_with_a_heart_to_find_them_here"), 'heart'));
  }

  function collectionPage(page) {
    var search = page.screen === 'search';
    return '<section class="screen screen-results">' + header(search ? t("search") : t("favorites"), dateClock()) +
      (search ? '<div class="search-field">' + icon('search') + '<input id="search-input" type="search" ' +
        'autocomplete="off" placeholder="' + t("channels_movies_series") + '" aria-label="' + t("search_catalogs") + '"' + (data.live ? ' maxlength="256"' : '') +
        attr('value', page.query) + '></div>' : '') +
      '<div id="results" class="results" aria-live="polite">' + resultGroups(page) + '</div></section>';
  }

  function settingText(name, description) {
    return '<span class="setting-text"><strong>' + esc(name) + '</strong><span>' + esc(description) + '</span></span>';
  }

  function settingValue(name, value, description) {
    return '<div class="setting-row">' + settingText(name, description) + '<span class="setting-value">' +
      esc(value) + '</span></div>';
  }

  function settingToggle(id, name, description, selected) {
    return control('setting-' + id, 'setting-toggle', settingText(name, description) +
      '<span class="switch" aria-hidden="true"></span>', 'setting-row setting-control',
      ' role="switch"' + attr('aria-checked', selected) + attr('aria-label', name) + attr('data-value', id));
  }

  function settingSource(id, name, description) {
    return control('setting-source-' + id, 'setting-source', settingText(name, description) +
      icon('right'), 'setting-row setting-control', attr('data-value', name) + ' aria-haspopup="dialog"');
  }

  function settingsRows(category) {
    var shadows = settingToggle('shadows', t("interface_shadows"), t("soft_depth_for_buttons_cards_and_fields"), settings.shadows !== false);
    var muted = settingToggle('muted', t("start_muted"), t("for_new_playback_sessions"), settings.muted === true);
    var cover = settingToggle('cover', t("fill_screen"), t("enlarge_the_frame_to_fill_the_screen_edges_may_be_cropped"), settings.cover === true);
    if (category === 'quick') return shadows + muted + cover + (settingsApi ? settingsApi.rows(category) : '');
    if (category === 'interface') {
      return shadows + (settingsApi ? settingsApi.rows(category) :
        control('setting-language', 'choose-language', settingText(t('interface_language'), t(i18n.selection() === 'ru' ? 'russian' : i18n.selection() === 'en' ? 'english' : 'system_language')), 'setting-row setting-control', ' aria-haspopup="dialog"')) +
        control('setting-theme', 'choose-theme', settingText(t("theme"), themes[settings.theme].name) +
          icon('right'), 'setting-row setting-control', ' aria-haspopup="dialog"') +
        settingValue(t("layout"), tv ? t("tv") : t("phone"), t("adapts_to_the_screen_and_input_method"));
    }
    if (category === 'playback') return muted + cover + (settingsApi ? settingsApi.rows(category) : '');
    if (category === 'guide') {
      if (settingsApi && settingsApi.rows(category)) return settingsApi.rows(category);
      return settingValue(t("time_zone"), t("system"), t("programme_times_match_the_device_local_time")) +
        settingValue(t("available_days"), t("7_days"), t("today_three_days_before_and_three_days_after")) +
        settingValue(t("schedule"), data.guide ? t("sources") : t("demo"), data.guide ? t("connected_channel_programmes") : t("always_includes_current_programmes"));
    }
    if (category === 'sources' && sources) return sources.rows() + (settingsApi ? settingsApi.rows(category) : '');
    if (category === 'sources') {
      return settingValue(t("demo_catalog"), t("active"), t("local_fervo_tv_channels_movies_and_series")) +
        control('setting-source-m3u', 'add-playlist', settingText(t("add_playlist"), t("m3u_or_m3u8_from_a_link_or_file")) +
          icon('plus'), 'setting-row setting-control playlist-add') +
        settingSource('xtream', 'Xtream', t("channel_movie_and_series_catalogs")) +
        settingSource('xmltv', 'XMLTV', t("channel_schedule"));
    }
    if (settingsApi) return settingsApi.rows('about');
    return settingValue(t("version"), t("html_prototype"), t("fervo_tv_for_phones_and_tvs")) +
      settingValue(t("library"), t("local"), channelCount(catalogs.channels.length) +
        t("movies_184") + i18n.number(catalogs.movies.length) + t("series_185") + i18n.number(catalogs.series.length)) +
      settingValue(t("your_data"), t("on_this_device"), t("favorites_settings_and_playback_positions_are_saved_automatically"));
  }

  function settingsCards(query) {
    var text = normalize(query || '');
    var found = settingSections.filter(function (section) {
      return normalize(section.label + ' ' + section.description + ' ' + section.keywords).indexOf(text) !== -1;
    });
    return found.length ? found.map(function (section) {
      return control('settings-tab-' + section.id, 'settings-tab',
        '<span class="settings-card-top"><span class="settings-card-icon">' + icon(section.icon) +
        '</span><span class="settings-card-meta">' + esc(section.meta) + '</span></span>' +
        '<strong>' + esc(section.label) + '</strong><span class="settings-card-description">' +
        esc(section.description) + '</span>', 'settings-card', attr('data-value', section.id));
    }).join('') : empty(t("setting_not_found"), t("try_sound_shadows_or_m3u"), 'search');
  }

  function settingsContext() {
    var count = Object.keys(favorites).filter(function (key) { return favorites[key]; }).length;
    return '<aside class="settings-context"><div class="settings-library"><span class="settings-library-icon">' +
      icon('layers') + '</span><strong>' + t("your_library") + '</strong><span>' + (data.connected ? t("playlist") : t("demo_catalog")) + '</span>' +
      '<p><span>' + channelCount(catalogs.channels.length) + '</span><span>' + t("movies_192") +
      i18n.number(catalogs.movies.length) + '</span><span>' + t("series_193") + i18n.number(catalogs.series.length) + '</span></p></div>' +
      '<div class="settings-shortcuts"><h2>' + t("quick_access") + '</h2>' +
      control('settings-favorites', 'navigate', icon('heart') + '<span>' + t("favorites") + '</span><b>' + count + '</b>',
        'settings-shortcut', attr('data-value', 'favorites')) +
      control('settings-guide', 'navigate', icon('calendar') + '<span>' + t("tv_guide") + '</span>',
        'settings-shortcut', attr('data-value', 'guide')) +
      control('settings-sources', 'settings-tab', icon('layers') + '<span>' + t("sources") + '</span>',
        'settings-shortcut', attr('data-value', 'sources')) + '</div>' +
      '<p class="settings-local-state">' + icon('check') + '<span>' + t("favorites_and_progress") + '<br>' + t("are_saved_on_this_device") + '</span></p></aside>';
  }

  function settingsPreview(category) {
    if (category === 'quick' || category === 'interface') {
      return '<div class="settings-sample" aria-hidden="true"><div class="settings-sample-screen">' +
        icon('mountain') + '<span>Fervo TV</span></div><div class="settings-sample-controls"><i></i><i></i><i></i></div>' +
        '<div class="settings-sample-track"><i></i></div></div><h2>' + themes[settings.theme].name + '</h2><p>' +
        (settings.shadows === false ? t("shadows_are_off_selection_and_focus_remain_visible") :
          t("soft_depth_inset_fields_and_bright_button_edges")) + '</p>';
    }
    if (category === 'playback' && !catalogs.channels.length) return '';
    if (category === 'playback') {
      return '<div class="settings-picture' + (settings.cover === true ? ' is-cover' : '') + '">' +
        art(catalogs.channels[0], catalogs.channels[0].still, 'wide', t("frame_unavailable")) + '</div>' +
        '<h2>' + (settings.cover === true ? t("fill_screen") : t("fit_frame")) + '</h2>' +
        '<p>' + (settings.cover === true ? t("video_fills_the_entire_area_parts_of_the_edges_are_cropped") :
          t("video_proportions_are_preserved_bars_may_appear_at_the_edges")) + '</p>';
    }
    if (category === 'guide') {
      var channel = catalogs.channels[0];
      var show = channel && data.onAir(channel, now).current;
      if (!show) return empty(t("no_programme"), t("schedule_is_not_available_yet"), 'calendar');
      return '<div class="settings-guide-sample">' + logo(channel) + '<strong>' + esc(channel.title) +
        '</strong><p>' + esc(show.title) + '</p><span>' + rangeLabel(show) + '</span>' +
        progress(programmeProgress(show), t("programme_progress")) + '</div><h2>' + t("on_air_now") + '</h2>' +
        '<p>' + t("the_schedule_is_linked_to_channels_and_the_player") + '</p>' +
        control('settings-open-guide', 'navigate', icon('calendar') + t("open_guide"),
          'button button-accent', attr('data-value', 'guide'));
    }
    if (category === 'sources' && data.connected) return '<h2>' + t("connected_playlist") + '</h2>';
    if (category === 'sources') {
      var saved = loadStore('playlists');
      var names = Object.keys(saved).filter(function (key) { return saved[key] && saved[key].name; });
      return '<span class="settings-aside-icon">' + icon('playlist') + '</span><h2>' + t("my_playlists") + '</h2>' +
        (names.length ? names.map(function (key) {
          var entry = saved[key];
          return '<p class="saved-playlist">' + icon(entry.file ? 'file' : 'link') +
            '<strong>' + esc(entry.name) + '</strong></p>';
        }).join('') : '<p>' + t("added_playlists_will_appear_here") + '</p>') +
        '<p class="settings-note">' + t("in_the_demo_live_tv_uses_the_local_fervo_tv_catalog") + '</p>';
    }
    return '<span class="settings-aside-icon">' + icon('screen') + '</span><h2>Fervo TV</h2>' +
      '<p>' + t("live_tv_movies_and_series_on_a_big_screen_and_in_your_hand") + '</p>' +
      (settingsApi ? '<p>' + t("shared_settings_are_saved_in_the_app_theme_and_shadows_apply_to_the_html_interface") + '</p>' : '<span class="demo-tag">' + t("demo_version") + '</span>');
  }

  function playlistField(key, label, placeholder, value, glyph) {
    // The first-run form stays in the DOM while the demo is open.
    var id = key === 'url' ? 'playlist-draft-url' : 'playlist-' + key;
    return '<label class="playlist-field" for="' + id + '">' + label + '</label>' +
      '<div class="search-field">' + icon(glyph) + '<input id="' + id + '" type="text"' +
      attr('data-field', key) + attr('placeholder', placeholder) + attr('value', value) +
      (key === 'name' ? ' maxlength="80"' : ' inputmode="url" autocapitalize="off" spellcheck="false"') +
      ' autocomplete="off" aria-describedby="playlist-error"></div>';
  }

  function playlistPage(draft) {
    var file = draft.method === 'file';
    return '<section class="screen screen-settings screen-playlist"><div class="settings-breadcrumb">' +
      control('playlist-back', 'back', icon('back') + t("sources"), 'button button-back') + '</div>' +
      header(sources && draft.sourceId ? t("edit_source") : t("add_playlist"), dateClock()) + '<div class="settings-detail-layout">' +
      '<form class="playlist-form" id="playlist-draft-form">' +
      (sources ? '<p>' + esc(draft.type) + (draft.sourceId ? (draft.type === 'XTREAM' ? t("enter_the_username_and_password_again_for_another_server") : t("empty_connection_fields_keep_their_previous_values")) : '') + '</p>' :
      '<div class="filter-strip" role="group" aria-label="' + t("import_method") + '">' +
      chip('playlist-link', 'playlist-method', 'link', t("from_link"), !file, 'link') +
      chip('playlist-file', 'playlist-method', 'file', t("from_file"), file, 'file') + '</div>') +
      playlistField('name', t("name"), t("for_example_home_tv"), draft.name, 'playlist') +
      (file ? '<span class="playlist-field">' + t("m3u_or_m3u8_file") + '</span>' +
        '<input type="file" id="playlist-picker" accept=".m3u,.m3u8" hidden>' +
        control('playlist-browse', 'playlist-browse', icon('file') + '<span>' +
          esc(draft.file ? draft.file.name : t("choose_file")) + '</span>', 'button playlist-browse') :
        playlistField('url', sources && draft.type === 'XTREAM' ? t("server_address") : t("playlist_link"), 'https://example.com/playlist.m3u', draft.url, 'link')) +
      (sources ? sources.fields(draft) : playlistField('epg', t("xmltv_guide") + '<small>' + t("optional") + '</small>', 'https://example.com/guide.xml', draft.epg, 'calendar')) +
      '<p id="playlist-error" role="alert">' + (sources ? esc(sources.message()) : '') + '</p><div class="playlist-actions">' +
      '<button class="button button-accent" id="playlist-save" type="submit"' + (sources && sources.isBusy() ? ' disabled' : '') + '>' +
      icon('plus') + (sources ? t("save") : t("add")) + '</button>' +
      control('playlist-cancel', 'back', t("cancel"), 'button') + '</div></form>' +
      '<aside class="settings-explainer playlist-sample"><div class="playlist-art" aria-hidden="true">' +
      icon('playlist') + '</div><h2 id="playlist-title">' + esc(draft.name.trim() || t("new_playlist")) + '</h2>' +
      '<p>' + (sources && draft.type === 'XTREAM' ? t("xtream_server") : file ? t("file_on_this_device") : t("m3u_or_m3u8_link")) + '</p>' +
      '<p class="settings-note">' + (sources ? t("the_connection_is_stored_in_the_app_other_source_catalogs_are_preserved") :
        t("the_playlist_is_saved_in_this_browser_the_demo_does_not_import_its_channels")) + '</p>' +
      '</aside></div></section>';
  }

  function playlistError(id, message) {
    var error = el('playlist-error');
    var field = el(id);
    var row = field.tagName === 'INPUT' ? field.parentNode : field;
    row.parentNode.insertBefore(error, row.nextSibling);
    error.textContent = message;
    focusById(id, true);
    ensureVisible(error);
  }

  function savePlaylist(draft) {
    if (sources) return sources.save(draft);
    var entry = { name: draft.name.trim(), epg: draft.epg.trim() };
    var key = 'playlist:' + normalize(entry.name);
    function validLink(url) {
      try { return /^https?:\/\/[^\s]+$/i.test(url) && !!new URL(url).hostname; }
      catch (error) { return false; }
    }
    function storeEntry() {
      var saved = loadStore('playlists');
      if (saved[key]) return playlistError('playlist-name', t("a_playlist_with_this_name_already_exists"));
      saved[key] = entry;
      if (!writeStore('playlists', saved)) return playlistError('playlist-save', t("could_not_save_the_playlist_check_available_browser_storage"));
      back();
      tell(t('playlist_added', {name: entry.name}));
    }
    if (!entry.name) return playlistError('playlist-name', t("enter_a_playlist_name"));
    if (draft.method === 'link') {
      entry.url = draft.url.trim();
      if (!validLink(entry.url)) return playlistError('playlist-draft-url', t("enter_an_http_or_https_playlist_link"));
    } else if (!draft.file || !/\.m3u8?$/i.test(draft.file.name)) {
      return playlistError('playlist-browse', t("choose_an_m3u_or_m3u8_file"));
    }
    if (draft.method === 'file' && draft.file.size > 2 * 1024 * 1024) {
      return playlistError('playlist-browse', t("choose_a_file_up_to_2_mb_for_the_demo"));
    }
    if (entry.epg && !validLink(entry.epg)) return playlistError('playlist-epg', t("check_the_guide_link"));
    if (entry.url) return storeEntry();
    var form = el('playlist-draft-form');
    var reader = new FileReader();
    entry.file = draft.file.name;
    form.setAttribute('aria-busy', 'true');
    reader.onloadend = function () {
      if (form !== el('playlist-draft-form')) return;
      form.removeAttribute('aria-busy');
      if (entry.name !== draft.name.trim() || entry.epg !== draft.epg.trim()) return;
      if (reader.error || !/^\s*(#EXTM3U\b|https?:\/\/)/i.test(reader.result)) {
        return playlistError('playlist-browse', t("could_not_read_the_m3u_playlist_check_the_file"));
      }
      entry.content = reader.result;
      storeEntry();
    };
    reader.readAsText(draft.file);
  }

  function settingsPage(page) {
    if (page.playlist) return playlistPage(page.playlist);
    var active = settingSections.filter(function (section) { return section.id === page.settingsTab; })[0];
    if (!active) {
      return '<section class="screen screen-settings">' + header(t("settings"), dateClock()) +
        '<div class="settings-layout">' + settingsContext() + '<div class="settings-workspace">' +
        '<div class="search-field settings-search">' + icon('search') +
        '<input id="settings-search" type="search" autocomplete="off" placeholder="' + t("find_a_setting") + '" ' +
        'aria-label="' + t("search_settings") + '"' + attr('value', page.settingsQuery) + '></div>' +
        '<div class="settings-grid" id="settings-grid" aria-live="polite">' + settingsCards(page.settingsQuery) +
        '</div></div></div></section>';
    }
    return '<section class="screen screen-settings screen-settings-detail"><div class="settings-breadcrumb">' +
      control('settings-home', 'back', icon('back') + '<span>' + t("settings") + '</span>', 'button button-back') + '</div>' +
      header(active.label, dateClock()) + '<div class="settings-detail-layout"><section class="settings-sheet">' +
      '<div class="settings-sheet-intro">' + icon(active.icon) + '<p>' + esc(active.description) + '</p></div>' +
      '<div class="settings-rows">' + settingsRows(active.id) + '</div></section>' +
      '<aside class="settings-explainer">' + settingsPreview(active.id) + '</aside></div></section>';
  }

  function guideRange() {
    return settingsApi && Number.isInteger(settings.epgDays) ? {min: -1, max: clamp(settings.epgDays, 1, 14) - 1} : {min: -3, max: 3};
  }

  function guideDateControls(page) {
    var range = guideRange();
    return '<div class="guide-tools"><div class="date-controls" aria-label="' + t("choose_day") + '">' +
      iconButton('epg-prev', 'day-step', 'left', t("previous_day"),
        attr('data-value', -1) + (page.offset <= range.min ? ' disabled' : '')) +
      control('epg-date', 'choose-date', icon('calendar') + '<span>' + dateHeading(page.offset) + '</span>' + icon('down'),
        'button date-button', ' aria-haspopup="dialog"') +
      iconButton('epg-next', 'day-step', 'right', t("next_day"),
        attr('data-value', 1) + (page.offset >= range.max ? ' disabled' : '')) + '</div>' +
      control('epg-now', 'guide-now', icon('clock') + '<span>' + t("now") + '</span>', 'button button-accent') + '</div>';
  }

  function rangeLabel(entry) { return time(entry.start) + '–' + time(entry.end); }

  function showButton(entry, classes, body, extra) {
    return control('epg-' + entry.id, 'programme', body, classes + (isCurrent(entry) ? ' is-now' : ''),
      attr('data-programme', entry.id) + attr('title', (entry.gap ? t('no_programme') : entry.title) + ', ' + rangeLabel(entry)) + (extra || ''));
  }

  function guideSourceRows(page) { return page.guideRows || catalogs.channels; }

  function guideRefreshChannels(page) {
    var selected = data.item('channels', page.channel);
    return tv || !selected ? guideSourceRows(page) : [selected];
  }

  function guideChannels(page) {
    var rows = guideSourceRows(page);
    if (!data.guide || !settingsApi || settings.guideEmpty !== false) return rows;
    var date = data.day(Number.isInteger(page.offset) ? page.offset : 0, now);
    return rows.filter(function (channel) {
      return data.schedule(channel, date.start, date.end).some(function (entry) { return !entry.gap; }) ||
        data.guide.loading(channel, date.start, date.end) || data.guide.error(channel, date.start, date.end);
    });
  }

  function mobileGuide(page, day) {
    var channel = data.item('channels', page.channel);
    return control('epg-channel', 'choose-channel', logo(channel) + '<span>' + esc(channel.title) + '</span>' + icon('down'),
      'button guide-channel-choice', ' aria-haspopup="dialog"') + guideAgenda(channel, day);
  }

  function guideAgenda(channel, day) {
    var schedule = data.schedule(channel, day.start, day.end).filter(function (entry) { return !entry.gap; });
    return '<div class="agenda" id="agenda" data-scroll="agenda">' +
      (schedule.length ? schedule.map(function (entry) {
        return showButton(entry, 'agenda-row', '<span class="agenda-time">' + time(entry.start) + '<small>' +
          time(entry.end) + '</small></span><span class="agenda-copy"><strong>' + esc(entry.title) +
          '</strong><span class="agenda-current">' + t("now") + '</span></span>' + icon('right'));
      }).join('') :
        empty(t("no_programme"), t("the_channel_is_available_to_watch"), 'calendar') +
        control('agenda-watch', 'live', icon('play') + t("watch_live_92"), 'button button-accent', attr('data-id', channel.id))) +
      '</div>';
  }

  function guideX(point) { return (point - guide.day.start) / minute * guide.scale; }

  function anchorForDay(day) {
    var midnight = data.day(0, now).start;
    return clamp(day.start + now - midnight, day.start, day.end - 1);
  }

  function guideChannelLabel(channel, entries) {
    return logo(channel) + '<div><strong title="' + esc(channel.title) + '">' + esc(channel.title) + '</strong><span>' +
      (entries.some(function (entry) { return !entry.gap; }) ? two(channel.number) : t("no_programme")) + '</span></div>';
  }

  function guideRow(channel, rowIndex) {
    (guide.rows[rowIndex] || []).forEach(function (entry) { delete guide.cells[entry.id]; });
    var day = guide.day, entries = data.schedule(channel, day.start, day.end);
    guide.rows[rowIndex] = entries;
    var cells = entries.map(function (entry, columnIndex) {
      guide.cells[entry.id] = { entry: entry, row: rowIndex, column: columnIndex };
      var start = guideX(Math.max(entry.start, day.start));
      var end = guideX(Math.min(entry.end, day.end));
      return showButton(entry, 'guide-cell', '<span class="cell-meta">' + rangeLabel(entry) +
        '</span><strong>' + esc(entry.gap ? t('no_programme') : entry.title) + '</strong>',
        ' style="left:' + start + 'px;width:' + (end - start) + 'px"');
    }).join('');
    return '<div' + attr('id', 'guide-row-' + channel.id) + ' class="guide-row' +
      (entries.length ? '' : ' guide-row-empty') + '">' + cells + '</div>';
  }

  function timeGrid(page, day) {
    var channels = guideChannels(page);
    guide = {
      day: day,
      channels: channels.slice(),
      scale: window.innerWidth >= 1600 ? 4.4 : 3.35,
      rows: [],
      cells: {},
      anchor: page.anchor != null ? clamp(page.anchor, day.start, day.end - 1) : anchorForDay(day),
      focused: null,
      pendingAnchor: null
    };
    var width = Math.ceil(guideX(day.end));
    var marker = '<div id="epg-now-marker" class="epg-now-marker" hidden></div>';
    var scale = '';
    for (var point = day.start; point < day.end; point += 30 * minute) {
      scale += '<span class="guide-tick" style="left:' + guideX(point) + 'px">' + time(point) + '</span>';
    }
    var channelNames = '';
    var rows = channels.map(function (channel, rowIndex) {
      var row = guideRow(channel, rowIndex);
      var label = guideChannelLabel(channel, guide.rows[rowIndex]);
      channelNames += data.guide ? control('guide-channel-' + channel.id, 'guide-row', label, 'guide-channel-label',
        attr('data-id', channel.id) + ' style="width:100%;text-align:left"') : '<div class="guide-channel-label">' + label + '</div>';
      return row;
    }).join('');

    return '<div class="guide-board"><div class="guide-corner">' + icon('grid') + t("channel_252") + '</div>' +
      '<div class="guide-scale"><div id="guide-scale-track" class="guide-scale-track" style="width:' + width + 'px">' +
      scale + '<span id="epg-now-label" class="epg-now-label" hidden></span></div></div>' +
      '<div class="guide-channels"><div id="guide-channel-track" class="guide-channel-track">' + channelNames + '</div></div>' +
      '<div class="guide-scroller" id="guide-scroll" data-scroll="guide" aria-label="' + t("programmes_by_channel_and_time") + '">' +
      '<div class="guide-grid" style="width:' + width + 'px">' + rows + marker + '</div></div></div>';
  }

  function guideRetry(page, day) {
    var channels = guideRefreshChannels(page);
    return data.guide && channels.some(function (channel) { return data.guide.error(channel, day.start, day.end); }) ?
      control('epg-retry', 'guide-refresh', t("could_not_refresh_the_guide_retry"), 'button') : '';
  }

  function updateGuideRetry(page, day) {
    var retry = el('epg-retry'), html = guideRetry(page, day);
    if (retry && !html) retry.remove();
    else if (!retry && html) main.querySelector('.guide-tools').insertAdjacentHTML('afterend', html);
  }

  function pruneGuideRows(channels) {
    if (!guide || channels.some(function (channel) { return !el('guide-row-' + channel.id); })) return false;
    var keep = Object.create(null);
    channels.forEach(function (channel) { keep[channel.id] = true; });
    for (var index = guide.channels.length - 1; index >= 0; index--) {
      var channel = guide.channels[index];
      if (keep[channel.id]) continue;
      guide.rows[index].forEach(function (entry) { delete guide.cells[entry.id]; });
      el('guide-row-' + channel.id).remove();
      el('guide-channel-' + channel.id).remove();
      guide.rows.splice(index, 1);
      guide.channels.splice(index, 1);
    }
    guide.rows.forEach(function (entries, row) {
      entries.forEach(function (entry) { guide.cells[entry.id].row = row; });
    });
    if (!channels.length) {
      main.querySelector('.guide-board').outerHTML = empty(t("no_channels"), t("no_schedule_available"), 'calendar');
      guide = null;
    }
    return true;
  }

  function guidePage(page) {
    var range = guideRange();
    page.offset = clamp(page.offset, range.min, range.max);
    var channels = guideChannels(page);
    page.guideVisible = channels.map(function (channel) { return channel.id; }).join('|');
    if (!channels.some(function (channel) { return channel.id === page.channel; })) page.channel = channels.length ? channels[0].id : null;
    var day = data.day(page.offset, now);
    page.renderedDay = day.start;
    if (!channels.length) return '<section class="screen screen-guide">' + header(t("tv_guide"), dateClock()) +
      guideDateControls(page) + empty(t("no_channels"), t("no_schedule_available"), 'calendar') + '</section>';
    var body = tv ? timeGrid(page, day) : mobileGuide(page, day);
    return '<section class="screen screen-guide">' + header(t("tv_guide"), dateClock()) +
      guideDateControls(page) + guideRetry(page, day) + body + '</section>';
  }

  function syncGuide() {
    var scroll = el('guide-scroll');
    if (!scroll) return;
    el('guide-scale-track').style.left = -scroll.scrollLeft + 'px';
    el('guide-channel-track').style.top = -scroll.scrollTop + 'px';
  }

  function centerGuide(point) {
    if (!guide) return;
    var scroll = el('guide-scroll');
    scroll.scrollLeft = guideX(point) - scroll.clientWidth * 0.29;
    syncGuide();
  }

  function updateGuideTime() {
    var page = frame().page, date = data.day(page.offset, now);
    if (guide) {
      var line = el('epg-now-marker');
      var label = el('epg-now-label');
      var visible = now >= guide.day.start && now < guide.day.end;
      line.hidden = !visible;
      label.hidden = !visible;
      if (visible) {
        line.style.left = guideX(now) + 'px';
        label.style.left = guideX(now) + 'px';
        label.textContent = time(now);
      }
    }
    each(main.querySelectorAll('[data-programme]'), function (button) {
      var id = button.getAttribute('data-programme');
      var entry = guide && guide.cells[id] ? guide.cells[id].entry : data.guide ?
        data.programme(id, data.item('channels', page.channel), date.start, date.end) : data.programme(id);
      if (isCurrent(entry)) button.classList.add('is-now');
      else button.classList.remove('is-now');
    });
  }

  function renderPage() {
    var page = frame().page;
    var renderers = {
      home: homePage, channels: livePage, movies: catalogPage, series: catalogPage,
      movie: detailPage, show: detailPage, guide: guidePage,
      search: collectionPage, favorites: collectionPage, settings: settingsPage
    };
    now = Date.now();
    guide = null;
    previewId = null;
    markNavigation();
    main.classList.toggle('is-live', page.screen === 'channels');
    if (data.live) document.documentElement.classList.toggle('native-preview', page.screen === 'channels' && tv);
    var catalogLoading = sources && sources.isLoadingCatalog();
    if (library && !catalogLoading && data.catalogAvailable !== false && (page.screen === 'movies' || page.screen === 'series')) library.ensure(page.screen).catch(liveError);
    if (discovery && !catalogLoading && data.catalogAvailable !== false) {
      if (page.screen === 'home') discovery.ensureHome();
      if (page.screen === 'search' || page.screen === 'favorites') discovery.ensure(page.screen, page.query);
    }
    if (data.live && !catalogLoading && data.catalogAvailable !== false && (page.screen === 'search' || page.screen === 'favorites')) data.live.collect(page.screen, page.query).catch(liveError);
    main.innerHTML = data.connected && (catalogLoading || data.catalogAvailable === false) && page.screen !== 'settings' ?
      empty(catalogLoading ? t("refreshing_catalog") : t("catalog_unavailable"), catalogLoading ?
        t("wait_for_loading_to_finish") : t("could_not_read_channels_retry_reading_in_source_settings"), 'retry') +
      control('catalog-sources', 'settings-tab', t("sources"), 'button', attr('data-value', 'sources')) : renderers[page.screen](page);
    main.scrollTop = 0;
    if (page.screen === 'channels' && tv && page.preview) renderPreview(page.preview);
    else if (data.live && page.screen === 'channels' && !playerLayer && !suppressPreview) data.live.close().catch(liveError);
    if (page.screen === 'guide') {
      if (guide) {
        el('guide-scroll').addEventListener('scroll', syncGuide);
        centerGuide(guide.anchor);
      } else if (page.offset === 0 && el('agenda')) {
        var current = el('agenda').querySelector('.is-now');
        if (current) el('agenda').scrollTop = current.offsetTop - el('agenda').offsetTop - 35;
      }
      updateGuideTime();
    }
    syncSettingsControls();
  }

  function makePage(screen, args) {
    var page = {
      screen: screen, filter: 'all', query: '', season: 1, offset: 0,
      channel: catalogs.channels.length ? catalogs.channels[0].id : null, settingsTab: null, settingsQuery: ''
    };
    if (args) Object.keys(args).forEach(function (key) { page[key] = args[key]; });
    return page;
  }

  function liveMedia(id) {
    var channel = data.item('channels', id);
    if (!channel) return null;
    return { title: channel.title, poster: channel.still, source: channel.source || {}, channel: channel };
  }

  function vodMedia(layer) {
    var item = data.item(layer.kind === 'movie' ? 'movies' : 'series', layer.id);
    if (!item) return null;
    if (layer.kind === 'movie') {
      return { title: item.title, subtitle: t("movie_124"), poster: item.still, source: item.source, ref: item.ref, key: contentKey('movies', item.id) };
    }
    var seasonIndex = item.seasons.map(function (s) { return s.number; }).indexOf(layer.season);
    var season = item.seasons[seasonIndex];
    if (!season) return null;
    var index = season.episodes.map(function (episode) { return library ? episode.ref : episode.number; }).indexOf(library ? layer.ref : layer.episode);
    var episode = season.episodes[index];
    if (!episode) return null;
    var nextSeason = season.episodes[index + 1] ? season : item.seasons[seasonIndex + 1];
    var next = nextSeason === season ? season.episodes[index + 1] : (nextSeason && nextSeason.episodes[0]);
    return {
      title: episode.title, subtitle: item.title + t("season_260") + season.number + t("episode_261") + episode.number,
      poster: item.still, source: episode.source, ref: episode.ref, key: contentKey('episode', library ? episode.ref : item.id, season.number, episode.number),
      next: next && { type: 'player', kind: 'episode', id: item.id, season: nextSeason.number, episode: next.number, ref: next.ref }
    };
  }

  function videoMarkup() {
    return '<video id="media" tabindex="0" preload="auto" playsinline webkit-playsinline aria-label="' + t("demo_video") + '"></video>' +
      '<div class="player-top"><div class="player-heading">' +
      iconButton('player-back', 'back', 'back', t("back")) +
      '<div class="player-text"><div id="player-label" class="player-label"></div>' +
      '<h1 id="player-title"></h1><p id="player-subtitle"></p></div></div>' +
      iconButton('player-full', 'full', 'full', t("fullscreen")) + '</div>' +
      '<div class="player-status" id="player-status" role="status" hidden></div>' +
      '<div class="player-status" id="auto-next" role="dialog" aria-label="' + t("next_episode") + '" hidden></div>' +
      '<div class="player-bottom"><div id="transport-line"></div><div class="transport" id="transport"></div></div>';
  }

  function playerControls(media) {
    transportFocus = 'player-toggle';
    var center = iconButton('player-toggle', 'play-toggle', 'pause', t("pause"));
    var layouts = '<div class="transport-group">';
    if (media.channel) {
      layouts += iconButton('player-prev', 'channel-step', 'left', t("previous_channel"), attr('data-value', -1)) + center +
        iconButton('player-next', 'channel-step', 'right', t("next_channel"), attr('data-value', 1));
      el('transport-line').innerHTML = '<div class="live-transport"><span class="channel-number">' + two(media.channel.number) +
        '</span>' + logo(media.channel) + '<strong>' + esc(media.channel.title) + '</strong><span id="player-live-time"></span></div>';
    } else {
      layouts += control('player-rewind', 'seek-step', '−10', 'button icon-button seek-button',
        attr('data-value', -10) + ' aria-label="' + t("back_10_seconds") + '" title="' + t("back_10_seconds") + '"') + center +
        control('player-forward', 'seek-step', '+10', 'button icon-button seek-button',
          attr('data-value', 10) + ' aria-label="' + t("forward_10_seconds") + '" title="' + t("forward_10_seconds") + '"');
      el('transport-line').innerHTML = '<div class="seek-line"><span id="player-position">0:00</span>' +
        '<input id="player-seek" class="seek-range" type="range" min="0" max="0" value="0" step="0.1" ' +
        'aria-label="' + t("playback_position") + '"><span id="player-duration">0:00</span></div>';
    }
    layouts += '</div><div class="transport-group player-options">';
    if (media.next) layouts += control('player-next-episode', 'next-episode',
      icon('next') + '<span>' + t("next_episode") + '</span>', 'button button-accent');
    if (media.source.audio && media.source.audio.length > 1) {
      layouts += iconButton('player-audio', 'choose-audio', 'audio', t("audio_tracks"), ' aria-haspopup="dialog"');
    }
    if (media.source.subtitles && media.source.subtitles.length) {
      layouts += iconButton('player-subtitles', 'choose-subtitles', 'captions', t("subtitles"), ' aria-haspopup="dialog"');
    }
    layouts += iconButton('player-mute', 'mute', 'volume', t("mute"), ' aria-pressed="false"') + '</div>';
    el('transport').innerHTML = layouts;
  }

  function updatePlayerLabels() {
    if (!playerMedia) return;
    var media = playerMedia;
    el('player-label').innerHTML = (media.channel ? liveTag() : '') + (data.live ? '' : '<span class="demo-tag">' + t("demo") + '</span>');
    var title = el('player-title');
    var subtitle = el('player-subtitle');
    if (media.channel) {
      var show = data.onAir(media.channel, now).current;
      title.textContent = show ? show.title : media.title;
      subtitle.textContent = show ? media.title + ' · ' + rangeLabel(show) : t("no_programme");
      el('player-live-time').textContent = show ? t("until") + time(show.end) : '';
    } else {
      title.textContent = media.title;
      subtitle.textContent = media.subtitle;
    }
  }

  function updatePlayer(state) {
    if (!playerMedia) return;
    if (data.live && state.audioTracks) {
      var tracks = {audio: state.audioTracks, subtitles: state.subtitleTracks};
      if (JSON.stringify(playerMedia.source) !== JSON.stringify(tracks)) {
        playerMedia.source = tracks;
        var focused = document.activeElement.id;
        playerControls(playerMedia);
        if (focused && el(focused)) el(focused).focus();
        if (topLayer() && /^(audio|subtitles)$/.test(topLayer().type)) renderOverlay(topLayer());
      }
      ['player-seek', 'player-rewind', 'player-forward'].forEach(function (id) {
        if (el(id)) el(id).disabled = !state.seekable;
      });
    }
    var status = el('player-status');
    var previous = status.getAttribute('data-state');
    var next = state.blocked ? 'blocked' : state.state;
    if (previous !== next) {
      status.setAttribute('data-state', next);
      status.hidden = next !== 'loading' && next !== 'error' && next !== 'blocked' && next !== 'ended';
      if (next === 'loading') status.innerHTML = '<span class="spinner" aria-hidden="true"></span><strong>' + t("loading") + '</strong>';
      if (next === 'blocked') status.innerHTML = '<strong>' + t("press_play_to_start") + '</strong>';
      if (next === 'ended') status.innerHTML = '<strong>' + t("playback_finished") + '</strong>';
      if (next === 'error') {
        status.innerHTML = '<strong>' + t("video_unavailable") + '</strong><p>' + t("try_playing_it_again") + '</p>' +
          control('player-retry', 'retry', icon('retry') + t("retry"), 'button button-accent');
        if (tv && topLayer() === playerLayer) focusById('player-retry', false);
      } else if (previous === 'error' && tv && topLayer() === playerLayer) {
        focusById('player-toggle', false);
      }
    }
    var toggle = el('player-toggle');
    var symbol = state.paused ? 'play' : 'pause';
    var label = state.paused ? t("play") : t("pause");
    if (toggle.getAttribute('aria-label') !== label) {
      toggle.innerHTML = icon(symbol);
      toggle.setAttribute('aria-label', label);
      toggle.title = label;
    }
    var mute = el('player-mute');
    var muteLabel = state.muted ? t("unmute") : t("mute");
    if (mute.getAttribute('aria-label') !== muteLabel) {
      mute.innerHTML = icon(state.muted ? 'mute' : 'volume');
      mute.setAttribute('aria-label', muteLabel);
      mute.setAttribute('aria-pressed', state.muted);
      mute.title = muteLabel;
    }
    var subtitleButton = el('player-subtitles');
    if (subtitleButton) subtitleButton.setAttribute('aria-pressed', state.subtitle >= 0);
    var range = el('player-seek');
    if (range) {
      range.max = state.duration;
      range.value = state.position;
      range.setAttribute('aria-valuetext', mediaTime(state.position) + t("of") + mediaTime(state.duration));
      if (range.style.setProperty) {
        range.style.setProperty('--seek-position', (state.duration ? 100 * state.position / state.duration : 0) + '%');
      }
      el('player-position').textContent = mediaTime(state.position);
      el('player-duration').textContent = mediaTime(state.duration);
    }
    var prompt = el('auto-next'), ref = playerMedia.ref || playerMedia.key;
    var offerNext = playerMedia.next && settings.autoNext === true && cancelledNext !== ref &&
      state.state === 'playing' && state.duration >= 60 && state.duration - state.position <= 10;
    if (offerNext && prompt.hidden) {
      prompt.innerHTML = '<strong>' + t("next_episode") + '</strong><div>' +
        control('auto-next-now', 'auto-next-now', t("next_episode"), 'button button-accent') +
        control('auto-next-cancel', 'auto-next-cancel', t("cancel"), 'button') + '</div>';
      prompt.hidden = false;
      if (tv) focusById('auto-next-cancel', false);
    } else if (!offerNext && !prompt.hidden) {
      var restorePromptFocus = prompt.contains(document.activeElement);
      prompt.hidden = true;
      if (restorePromptFocus) focusById('player-toggle', false);
    }
    if (state.state === 'ended' && playerLayer.kind === 'episode' && endingRef !== ref) {
      endingRef = ref;
      if (playerMedia.next && settings.autoNext === true && cancelledNext !== ref) playEpisode(playerMedia.next, 'player-toggle', true);
      else back();
    }
  }

  function showPlayer(layer) {
    if (layer && layer.kind !== 'live' && !vodMedia(layer)) {
      var invalidIndex = frame().layers.indexOf(layer);
      if (invalidIndex >= 0) frame().layers.splice(invalidIndex);
      layer = null;
    }
    if (!layer) {
      if (playerLayer) {
        if (fullElement()) exitFull();
        playback.stop();
        document.documentElement.classList.remove('native-full');
        player.hidden = true;
        playerLayer = null;
        playerMedia = null;
      }
      return;
    }
    if (layer === playerLayer) return;
    var media = layer.kind === 'live' ? liveMedia(layer.id) : vodMedia(layer);
    if (!media) { tell(t("this_channel_is_no_longer_available_choose_another")); return; }
    if (!playback) {
      player.innerHTML = videoMarkup();
      video = el('media');
      if (data.live) {
        playback = window.FervoPlayback.createPlatform(data.live, data.api, function (state) {
          var ref = playerMedia && (playerMedia.ref || playerMedia.channel && playerMedia.channel.id);
          if (data.live.state().ref === ref) {
            if (state.error === 'UNKNOWN_REF') playback.open();
            else updatePlayer(state);
          }
        });
        playback.open = function () { presentLive(playerLayer.id, true); };
        playback.stop = function () {
          var ref = data.live.state().ref;
          if (!tv || frame().page.screen !== 'channels') data.live.close().then(function () {
            return library && library.readPosition(ref);
          }).then(function () {
            if (discovery && frame().page.screen === 'home') return discovery.ensureHome(true);
          }).then(function () { if (!playerLayer) updatePage(frame().focus, true); }, liveError);
        };
      } else playback = window.FervoPlayback.create(video, positionStore, updatePlayer);
    }
    if (!playerLayer) video.muted = settings.muted === true;
    playerLayer = layer;
    playerMedia = media;
    video.setAttribute('aria-label', media.title);
    cancelledNext = null; endingRef = null;
    el('auto-next').hidden = true;
    if (playerMedia.channel) {
      if (lastLive && lastLive !== layer.id) recallLive = lastLive;
      lastLive = layer.id;
    }
    channelDigits = ''; clearTimeout(channelDigitTimer);
    player.hidden = false;
    el('player-full').hidden = !(document.documentElement.requestFullscreen || document.documentElement.webkitRequestFullscreen);
    playerControls(playerMedia);
    if (data.live) el('player-full').hidden = true;
    updatePlayerLabels();
    playback.open(playerMedia);
  }

  function liveError() { tell(t("could_not_perform_the_action_refresh_the_list_and_retry")); }

  function nativeState(state) {
    var expected = playerMedia && (playerMedia.ref || playerMedia.channel && playerMedia.channel.id);
    if (playerLayer && state.ref !== expected) return;
    if (library) library.readPosition(state.ref).catch(liveError);
    if (playerLayer && playback.receive) playback.receive(state);
  }

  function presentLive(id, full) {
    document.documentElement.classList.toggle('native-full', full);
    requestAnimationFrame(function () {
      if (!full && settingsApi && settings.preview === false) return;
      if (full ? !playerLayer || playerLayer.id !== id : playerLayer || previewId !== id) return;
      var target = full ? el('media') : main.querySelector('.preview-frame');
      if (!target) return;
      var rect = target.getBoundingClientRect();
      var left = Math.max(0, rect.left), top = Math.max(0, rect.top);
      var width = Math.min(innerWidth, rect.right) - left, height = Math.min(innerHeight, rect.bottom) - top;
      if (width <= 0 || height <= 0) return;
      var bounds = {x: left / innerWidth, y: top / innerHeight,
        width: width / innerWidth, height: height / innerHeight,
        background: getComputedStyle(document.documentElement).getPropertyValue('--bg').trim()};
      var opening = library && playerMedia && playerMedia.ref && full ? library.open(playerMedia.ref, bounds, settings.muted === true) :
        data.live.open(id, full ? 'full' : 'preview', bounds, settings.muted === true || (!full && settingsApi && !settings.previewSound), frame().page.screen);
      opening.then(nativeState, liveError);
    });
  }

  function fullElement() { return document.fullscreenElement || document.webkitFullscreenElement; }

  function exitFull() {
    var exit = document.exitFullscreen || document.webkitExitFullscreen;
    if (exit) {
      var result = exit.call(document);
      if (result && result.catch) result.catch(function () {});
    }
  }

  function toggleFull() {
    var target = document.documentElement;
    var enter = target.requestFullscreen || target.webkitRequestFullscreen;
    if (fullElement()) exitFull();
    else if (enter) {
      var result = enter.call(target);
      if (result && result.catch) result.catch(function () { tell(t("fullscreen_is_unavailable")); });
    }
  }

  function dialogOption(id, action, value, body, selected) {
    return control(id, action, body + (selected ? icon('check', 'option-check') : ''), 'dialog-option' +
      (selected ? ' is-selected' : ''), attr('data-value', value) + attr('aria-pressed', selected));
  }

  function modalContent(layer) {
    if (layer.type === 'player-list') {
      var rows = layer.recent && discovery ? (discovery.home().history || []).filter(function (entry) {
        return entry.kind === 'channels' && entry.available !== false;
      }).map(function (entry) { return entry.item; }) : data.live ? data.live.items : catalogs.channels;
      return {label: layer.recent ? t("watch_history") : t("all_channels"),
        body: '<div data-player-panel="' + (layer.recent ? 'recent' : 'channels') + '">' + rows.map(function (row) {
          return control('player-channel-' + row.id, 'player-channel', esc(row.title), 'dialog-option', attr('data-id', row.id));
        }).join('') + '</div>'};
    }
    if (layer.type === 'channel-actions') {
      var channel = data.item('channels', layer.id);
      return {label: channel.title, body: '<div data-channel-actions>' + favoriteButton('channels', channel, 'channel-action-favorite') + '</div>'};
    }
    if (layer.type === 'language') return {label: t('interface_language'), body: ['', 'ru', 'en'].map(function (tag, index) {
      return dialogOption('language-option-' + index, 'pick-language', tag, t(['system_language', 'russian', 'english'][index]), i18n.selection() === tag);
    }).join('')};
    if (settingsApi) { var settingsModal = settingsApi.modal(layer); if (settingsModal) return settingsModal; }
    if (sources && layer.type === 'source-remove') return sources.modal(layer);
    if (layer.type === 'theme') {
      return { label: t("interface_theme"), body: Object.keys(themes).map(function (key) {
        return dialogOption('theme-' + key, 'pick-theme', key, '<i aria-hidden="true" class="theme-swatch swatch-' +
          key + '"></i><span>' + themes[key].name + '</span>', settings.theme === key);
      }).join('') };
    }
    if (layer.type === 'programme') {
      var entry = layer.entry || data.programme(layer.id);
      var channel = entry && data.item('channels', entry.channelId);
      if (!entry || !channel) return {label: t("schedule_changed"), body: '<p>' + t("choose_the_programme_again") + '</p>'};
      return {
        label: entry.gap ? t('no_programme') : entry.title,
        body: '<div class="programme-channel">' + logo(channel) + '<strong>' + esc(channel.title) + '</strong>' +
          (isCurrent(entry) ? '<span class="current-label">' + t("now") + '</span>' : '') + '</div>' +
          '<p class="programme-date">' + icon('clock') + dateLabel(entry.start) + ' · ' + rangeLabel(entry) + '</p>' +
          '<p class="programme-description">' + esc(entry.description) + '</p>' +
          (entry.gap || isCurrent(entry) ? control('programme-watch', 'live', icon('play') + t("watch_live_92"), 'button button-accent',
            attr('data-id', channel.id)) : '')
      };
    }
    if (layer.type === 'date') {
      var offsets = [], range = guideRange();
      for (var offset = range.min; offset <= range.max; offset++) offsets.push(offset);
      return {
        label: t("guide_day"),
        body: offsets.map(function (offset) {
          return dialogOption('day-option-' + offset, 'pick-date', offset, '<span>' + dateHeading(offset) + '</span>',
            frame().page.offset === offset);
        }).join('')
      };
    }
    if (layer.type === 'channel') {
      return {
        label: t("guide_channel"),
        body: guideChannels(frame().page).map(function (channel) {
          return dialogOption('guide-option-' + channel.id, 'pick-channel', channel.id,
            logo(channel) + '<span>' + esc(channel.title) + '</span>', frame().page.channel === channel.id);
        }).join('')
      };
    }
    if (layer.type === 'source') {
      return {
        label: layer.name,
        body: '<p class="programme-description">' + t("this_is_a_demo_section_the_catalog_and_guide_are_loaded_from_local_files") + '</p>'
      };
    }
    var audio = layer.type === 'audio';
    var list = audio ? playerMedia.source.audio : playerMedia.source.subtitles;
    var state = playback.snapshot();
    return {
      label: audio ? t("audio_tracks") : t("subtitles"),
      body: (audio ? '' : dialogOption('track-option--1', 'pick-subtitles', -1, '<span>' + t("off") + '</span>', state.subtitle === -1)) +
        list.map(function (track, i) {
          return dialogOption('track-option-' + i, audio ? 'pick-audio' : 'pick-subtitles', i,
            '<span>' + esc(track.label) + '</span>', (audio ? state.audio : state.subtitle) === i);
        }).join('')
    };
  }

  function renderOverlay(layer) {
    if (!layer || layer.type === 'player') {
      overlay.hidden = true;
      overlay.innerHTML = '';
      return;
    }
    var content = modalContent(layer);
    overlay.innerHTML = '<section class="dialog" role="dialog" aria-modal="true" aria-labelledby="dialog-title">' +
      '<div class="dialog-header"><h2 id="dialog-title">' + esc(content.label) + '</h2>' +
      iconButton('dialog-close', 'back', 'close', t("close")) + '</div>' +
      '<div class="dialog-body" data-scroll="dialog">' + content.body + '</div></section>';
    overlay.hidden = false;
    syncSettingsControls();
  }

  function syncSettingsControls() {
    if (settingsApi) { settingsApi.sync(main); settingsApi.sync(overlay); }
  }

  function each(collection, callback) { Array.prototype.forEach.call(collection, callback); }

  function visible(element) {
    return element && !element.disabled && (element.offsetWidth > 0 || element.offsetHeight > 0);
  }

  function scope() { return !overlay.hidden ? overlay : (!player.hidden ? player : shell); }

  function candidates(container) {
    return Array.prototype.filter.call(container.querySelectorAll('button, input'), visible);
  }

  function ensureVisible(node) {
    for (var parent = node.parentElement; parent && parent !== document.body; parent = parent.parentElement) {
      if (!parent.hasAttribute('data-scroll')) continue;
      var margin = parent.id === 'main' ? 0 : 5;
      var bounds = parent.getBoundingClientRect();
      var rect = node.getBoundingClientRect();
      var left = bounds.left + parent.clientLeft + margin;
      var right = bounds.left + parent.clientLeft + parent.clientWidth - margin;
      var top = bounds.top + parent.clientTop + margin;
      var bottom = bounds.top + parent.clientTop + parent.clientHeight - margin;
      if (rect.left < left) parent.scrollLeft += rect.left - left;
      else if (rect.right > right) parent.scrollLeft += rect.right - right;
      if (rect.top < top) parent.scrollTop += rect.top - top;
      else if (rect.bottom > bottom) parent.scrollTop += rect.bottom - bottom;
    }
    syncGuide();
  }

  function focusNode(node, reveal) {
    if (!visible(node)) return false;
    try { node.focus({ preventScroll: true }); }
    catch (error) { node.focus(); }
    if (reveal) ensureVisible(node);
    return true;
  }

  function focusById(id, reveal) { return focusNode(el(id), reveal); }

  function scrollSnapshot() {
    var values = {};
    each(document.querySelectorAll('[data-scroll]'), function (node) {
      if (!visible(node)) return;
      values[node.getAttribute('data-scroll')] = { x: node.scrollLeft, y: node.scrollTop };
    });
    return values;
  }

  function restoreScroll(values) {
    if (!values) return;
    each(document.querySelectorAll('[data-scroll]'), function (node) {
      var saved = values[node.getAttribute('data-scroll')];
      if (!saved) return;
      node.scrollLeft = saved.x;
      node.scrollTop = saved.y;
    });
    syncGuide();
  }

  function mainFocus() {
    var page = frame().page;
    if (page.screen === 'home') return el('home-watch') || el('home-channels');
    if (page.screen === 'channels') return page.preview ? el('ch-' + page.preview) : el('channel-filter-1');
    if (page.screen === 'guide') return el('epg-now');
    if (page.screen === 'movie') return el('detail-play');
    if (page.screen === 'show') return el('season-' + page.season) || el('detail-favorite');
    if (page.screen === 'search') return el('search-input');
    if (page.playlist) return sources ? el('playlist-name') : el('playlist-' + page.playlist.method);
    if (page.screen === 'settings') return page.settingsTab ?
      (main.querySelector('.settings-sheet button') || el('settings-open-guide') || el('settings-home')) :
      (main.querySelector('.settings-card') || el('settings-search'));
    return main.querySelector('.poster-card, .result-open') || el('nav-' + activeSection());
  }

  function defaultFocus() {
    var layer = topLayer();
    if (!layer) return mainFocus();
    if (layer.type === 'player') return el(playerMedia && playerMedia.channel ? (data.live ? 'player' : 'media') : 'player-toggle');
    if (layer.type === 'player-list') return overlay.querySelector('.dialog-option') || el('dialog-close');
    if (layer.type === 'programme') return el('programme-watch') || el('dialog-close');
    return overlay.querySelector('.is-selected') || el('dialog-close');
  }

  var trail = [{ page: makePage('home'), layers: [] }];
  var cursor = 0;
  var session = String(Date.now()) + '-' + Math.random();
  var nativeHistory = false;
  var waitingBack = false;
  var refreshOnBack = false;
  var navigationMode = data.connected ? 'playlist' : 'demo';
  var historyFrames = {};
  var activeHistory = null;
  var restoredFrame = false;

  function historyKey(state) {
    return state && typeof state.fervo === 'string' && typeof state.index === 'number' &&
      state.index >= 0 && state.index % 1 === 0 ? state.fervo + ':' + state.index : null;
  }

  function navigationRoute(page) {
    if (!page || typeof page !== 'object' || Array.isArray(page)) return null;
    if (!sections.some(function (section) { return section.id === page.screen; }) &&
        page.screen !== 'movie' && page.screen !== 'show') return null;
    if (page.screen === 'guide' && !guideSourceRows(page).length) return null;
    var route = { screen: page.screen };
    if (page.screen === 'movie' || page.screen === 'show') {
      if (typeof page.id !== 'string' || !/^[a-zA-Z0-9_-]{1,128}$/.test(page.id) ||
          !data.item(page.screen === 'movie' ? 'movies' : 'series', page.id)) return null;
      route.id = page.id;
    }
    if (page.screen === 'settings' && page.settingsTab != null) {
      if (!settingSections.some(function (section) { return section.id === page.settingsTab; })) return null;
      route.settingsTab = page.settingsTab;
    }
    return route;
  }

  function saveNavigation() {
    var routes = [];
    for (var index = cursor; index >= 0 && routes.length < 20; index--) {
      var route = navigationRoute(trail[index].page);
      if (route && JSON.stringify(route) !== JSON.stringify(routes[0])) routes.unshift(route);
    }
    // Keep only routes: forms, searches, API data and playback layers can contain secrets.
    var saved = { v: 1, mode: navigationMode, at: Date.now(), routes: routes };
    writeStore('navigation', saved);
    if (nativeHistory) {
      try {
        var state = history.state;
        if (!historyKey(state)) state = { fervo: session, index: 0 };
        activeHistory = { fervo: state.fervo, index: state.index, navigation: saved };
        history.replaceState(activeHistory, '');
        historyFrames[historyKey(activeHistory)] = { trail: trail, cursor: cursor, restored: restoredFrame, routes: routes };
      }
      catch (error) { nativeHistory = false; }
    }
  }

  function readNavigation(saved) {
    if (!saved || saved.v !== 1 || saved.mode !== navigationMode || typeof saved.at !== 'number' || !isFinite(saved.at) ||
        saved.at > Date.now() || Date.now() - saved.at > 86400000 ||
        !Array.isArray(saved.routes) || !saved.routes.length || saved.routes.length > 20) return null;
    var routes = saved.routes.map(navigationRoute);
    return routes.some(function (route) { return !route; }) ? null : routes;
  }

  function frame() { return trail[cursor]; }

  function topLayer() {
    var layers = frame().layers;
    return layers[layers.length - 1];
  }

  function layerPlayer() {
    var layers = frame().layers;
    var layer = layers.filter(function (entry) { return entry.type === 'player'; })[0];
    if (layer && layer.kind !== 'live' && !vodMedia(layer)) {
      layers.splice(layers.indexOf(layer));
      return null;
    }
    return layer;
  }

  function remember(from) {
    var active = el(from) || document.activeElement;
    if (active && scope().contains(active)) frame().focus = active.id;
    frame().scroll = scrollSnapshot();
  }

  function applyFrame(index, restore, keepPlayback) {
    var before = frame();
    cursor = index;
    var current = frame();
    current.layers = current.layers.filter(availableLiveLayer);
    var nextPlayer = layerPlayer();
    if (data.live && !keepPlayback && !nextPlayer && !playerLayer && (current.page.screen !== 'channels' || !tv)) data.live.close().catch(liveError);
    var leavingPlayer = !!playerLayer && !nextPlayer;
    if (leavingPlayer) showPlayer(null);
    if (before.page !== current.page || leavingPlayer || refreshOnBack) {
      renderPage();
      refreshOnBack = false;
    }
    if (nextPlayer) showPlayer(nextPlayer);
    renderOverlay(topLayer());
    var modal = !overlay.hidden;
    shell.setAttribute('aria-hidden', modal || nextPlayer ? 'true' : 'false');
    player.setAttribute('aria-hidden', modal ? 'true' : 'false');

    if (restore && guide && current.page.anchor != null) guide.pendingAnchor = current.page.anchor;
    if (restore && current.focus && scope().contains(el(current.focus)) && focusById(current.focus, !current.scroll)) {
      restoreScroll(current.scroll);
    } else if (restore || tv || modal || nextPlayer || current.page.screen === 'search') {
      if (restore) restoreScroll(current.scroll);
      focusNode(defaultFocus(), true);
    }
    if (guide) guide.pendingAnchor = null;
    saveNavigation();
  }

  function push(next, from) {
    remember(from);
    var index = cursor + 1;
    trail.splice(index, trail.length - index, next);
    if (nativeHistory) {
      try { history.pushState({ fervo: activeHistory ? activeHistory.fervo : session,
        index: activeHistory ? activeHistory.index + 1 : index }, ''); }
      catch (error) { nativeHistory = false; }
    }
    restoredFrame = false;
    applyFrame(index, false);
  }

  function openPage(screen, args, from) {
    if (frame().page.screen === screen && !args) {
      if (tv) focusNode(mainFocus(), true);
      return;
    }
    push({ page: makePage(screen, args), layers: [] }, from);
  }

  function openLayer(layer, from) {
    push({ page: frame().page, layers: frame().layers.concat(layer) }, from);
  }

  function handleBack() {
    if (el('auto-next') && !el('auto-next').hidden) {
      cancelNext();
      return true;
    }
    if (data.guide && guide && !topLayer() && document.activeElement.hasAttribute('data-programme')) {
      return focusGuideRow(frame().page.channel);
    }
    if (tv && railExpanded && !topLayer()) {
      closeRail();
      return true;
    }
    if (!cursor) return false;
    if (fullElement() && overlay.hidden) exitFull();
    else back();
    return true;
  }

  window.fervoBack = handleBack;

  function back() {
    if (!cursor || waitingBack) return;
    if (nativeHistory) {
      waitingBack = true;
      history.back();
    } else {
      remember();
      var index = cursor - 1;
      while (index > 0 && trail[index] === frame()) index--;
      applyFrame(index, true);
    }
  }

  function updatePage(focusId, keepScroll) {
    var saved = keepScroll ? scrollSnapshot() : null;
    renderPage();
    if (saved) restoreScroll(saved);
    if (!topLayer() && !focusById(focusId, true)) focusNode(mainFocus(), true);
  }

  function playEpisode(layer, from, replace) {
    if (!layer) return;
    var current = frame(), ticket = episodeRequest;
    var ready = library ? library.prepareEpisode(layer.id, layer.ref) : Promise.resolve(true);
    ready.then(function (item) {
      if (!item || current !== frame() || ticket !== episodeRequest) return;
      if (replace) replacePlaying(layer);
      else openLayer(layer, from);
    }).catch(function () {
      if (current === frame() && ticket === episodeRequest) liveError();
    });
  }

  function replacePlaying(layer) {
    var index = cursor;
    while (index > 0 && trail[index - 1].layers.indexOf(playerLayer) >= 0) index--;
    var playing = trail[index], position = playing.layers.indexOf(playerLayer);
    if (position < 0) return;
    playing.layers.splice(position, playing.layers.length - position, layer);
    // Browser entries cannot be removed: closed dialogs share the updated player frame.
    for (var next = index + 1; next <= cursor; next++) trail[next] = playing;
    applyFrame(cursor, false, true);
  }

  function cancelNext() {
    cancelledNext = playerMedia.ref || playerMedia.key;
    el('auto-next').hidden = true;
    if (tv) focusById('player-toggle', false);
  }

  function stepChannel(direction) {
    var page = frame().page;
    var channels = data.live ? (page.screen === 'channels' ? data.live.items :
      ((page.screen === 'search' || page.screen === 'favorites') ? data.live.collections[page.screen].items : catalogs.channels)) : catalogs.channels;
    if (!channels.length) { tell(t("no_channels_available")); return; }
    var index = channels.map(function (row) { return row.id; }).indexOf(playerMedia.channel.id);
    replacePlaying({ type: 'player', kind: 'live', id: channels[(index + direction + channels.length) % channels.length].id });
  }

  function chooseChannelNumber() {
    // shortcut: digits tune the loaded channel page, add number lookup before accepting paged numeric tuning.
    var number = Number(channelDigits);
    channelDigits = ''; clearTimeout(channelDigitTimer);
    if (!playerLayer || !playerMedia.channel) return;
    var channels = catalogs.channels.filter(function (row) { return row.number === number; });
    if (channels.length === 1) replacePlaying({type: 'player', kind: 'live', id: channels[0].id});
  }

  function openPlayerList(recent) {
    var layer = {type: 'player-list', recent: recent};
    openLayer(layer, data.live ? 'player' : 'media');
    if (recent && discovery) discovery.ensureHome(true).then(function () {
      if (topLayer() === layer) { renderOverlay(layer); focusNode(defaultFocus(), true); }
    }).catch(liveError);
  }

  window.fervoPlayerKey = function (key) {
    if (tv && !topLayer() && frame().page.screen === 'channels' && /^(Channel|Page)(Up|Down)$/.test(key)) {
      var rows = Array.prototype.slice.call(main.querySelectorAll('.channel-open'));
      var index = rows.indexOf(document.activeElement), direction = /Down$/.test(key) ? 10 : -10;
      focusNode(rows[clamp(Math.max(0, index) + direction, 0, rows.length - 1)], true);
      return true;
    }
    if (!playerLayer || topLayer() !== playerLayer) return false;
    if (playerMedia.channel && /^[0-9]$/.test(key)) {
      channelDigits = (channelDigits + key).slice(-4); tell(channelDigits);
      clearTimeout(channelDigitTimer); channelDigitTimer = setTimeout(chooseChannelNumber, 1500);
      return true;
    }
    if (key === 'Enter' && channelDigits) { chooseChannelNumber(); return true; }
    if (playerMedia.channel && key === 'LastChannel' && recallLive) {
      replacePlaying({type: 'player', kind: 'live', id: recallLive}); return true;
    }
    var playerFocused = document.activeElement === player || document.activeElement === video;
    if (playerMedia.channel && playerFocused) {
      if (key === 'Enter') { focusById('player-toggle', false); return true; }
      if (key === 'ArrowLeft' || key === 'ArrowRight') { openPlayerList(key === 'ArrowRight'); return true; }
    }
    var forward = /^(ChannelUp|PageUp|MediaTrackNext)$/.test(key);
    var previous = /^(ChannelDown|PageDown|MediaTrackPrevious)$/.test(key);
    if (playerMedia.channel && (forward || previous || (playerFocused && (key === 'ArrowUp' || key === 'ArrowDown')))) {
      stepChannel(forward || key === 'ArrowUp' ? 1 : -1);
      return true;
    }
    if (key === 'MediaTrackNext' && playerMedia.next) {
      ++episodeRequest;
      playEpisode(playerMedia.next, 'player-toggle', true);
      return true;
    }
    return false;
  };

  function nearestProgramme(entries, point) {
    var nearest = null;
    var best = Infinity;
    entries.forEach(function (entry) {
      var distance = point < entry.start ? entry.start - point : (point >= entry.end ? point - entry.end + 1 : 0);
      if (distance < best) {
        best = distance;
        nearest = entry;
      }
    });
    return nearest;
  }

  function focusProgramme(entry, anchor) {
    if (!entry || !guide) return false;
    guide.pendingAnchor = anchor;
    var moved = focusById('epg-' + entry.id, true);
    guide.pendingAnchor = null;
    return moved;
  }

  function focusGuideEntry() {
    var page = frame().page;
    var channel = data.item('channels', page.channel);
    var entries = guide.rows[guideChannels(page).indexOf(channel)] || [];
    if (!entries.length) entries = guide.rows[0] || [];
    return focusProgramme(nearestProgramme(entries, guide.anchor), guide.anchor) || focusById('epg-now', false);
  }

  function focusGuideRow(id) {
    var node = el('guide-channel-' + id), scroll = el('guide-scroll');
    if (!node || !scroll) return false;
    if (node.offsetTop < scroll.scrollTop) scroll.scrollTop = node.offsetTop;
    else if (node.offsetTop + node.offsetHeight > scroll.scrollTop + scroll.clientHeight) {
      scroll.scrollTop = node.offsetTop + node.offsetHeight - scroll.clientHeight;
    }
    syncGuide();
    return focusNode(node, false);
  }

  function jumpToNow() {
    var page = frame().page;
    now = Date.now();
    page.offset = 0;
    page.anchor = now;
    renderPage();
    var date = data.day(0, now);
    page.guideNowPending = data.guide && data.guide.loading(data.item('channels', page.channel), date.start, date.end);
    if (guide) {
      focusGuideEntry();
    } else {
      var current = data.onAir(data.item('channels', page.channel), now).current;
      if (!current || !focusById('epg-' + current.id, true)) focusById('epg-now', false);
    }
  }

  function chooseGuideValue(key, value, initiator) {
    var page = frame().page;
    if (key === 'channel' && !guideChannels(page).some(function (channel) { return channel.id === value; })) return;
    if (key === 'offset') { var range = guideRange(); value = clamp(value, range.min, range.max); }
    page[key] = value;
    page.guideNowPending = false;
    if (key === 'offset') page.anchor = null;
    if (topLayer()) {
      var previous = trail[cursor - 1];
      previous.scroll = null;
      refreshOnBack = true;
      back();
    } else {
      updatePage(initiator, false);
      if (!visible(el(initiator))) focusById('epg-date', false);
    }
  }

  function tell(message) {
    notice.textContent = message;
    notice.hidden = false;
    clearTimeout(noticeTimer);
    noticeTimer = setTimeout(function () { notice.hidden = true; }, 2100);
  }

  function toggleFavorite(kind, id, initiator) {
    var key = contentKey(kind, id);
    var enabled = !isFavorite(kind, id);
    if (data.connected) {
      data.setFavorite(id, enabled, frame().page.screen).then(function () { applyFavorite(kind, id, initiator, enabled); },
        function () { tell(t("could_not_save_favorites")); });
    } else applyFavorite(kind, id, initiator, enabled);
  }

  function applyFavorite(kind, id, initiator, enabled) {
    var key = contentKey(kind, id);
    if (enabled) favorites[key] = true;
    else delete favorites[key];
    if (!data.connected) writeStore('favorites', favorites);
    var page = frame().page;
    if (page.screen === 'favorites' || (page.screen === 'channels' && page.filter === 'favorites')) {
      updatePage(initiator, true);
    } else {
      each(main.querySelectorAll('.favorite-button'), function (button) {
        if (button.getAttribute('data-kind') !== kind || button.getAttribute('data-id') !== id) return;
        var selected = isFavorite(kind, id);
        var label = selected ? t("remove_from_favorites") : t("add_to_favorites");
        button.setAttribute('aria-pressed', selected);
        button.setAttribute('aria-label', label);
        button.title = label;
        if (selected) button.classList.add('is-selected');
        else button.classList.remove('is-selected');
      });
    }
    tell(favorites[key] ? t("added_to_favorites") : t("removed_from_favorites"));
  }

  function clickAction(button) {
    ++episodeRequest;
    var action = button.getAttribute('data-action');
    var id = button.getAttribute('data-id');
    var kind = button.getAttribute('data-kind');
    var value = button.getAttribute('data-value');
    var page = frame().page;
    var from = button.id;

    if (sources && sources.action(action, value, from)) return;
    if (settingsApi && settingsApi.action(action, value, from)) return;
    switch (action) {
      case 'navigate':
        setRailExpanded(false);
        if (discovery && data.catalogAvailable !== false) {
          if (value === 'home') discovery.ensureHome(true);
          if (value === 'search' || value === 'favorites') discovery.ensure(value, '', true);
        }
        openPage(value, null, from);
        break;
      case 'home-refresh': discovery.ensureHome(true); updatePage(from, true); break;
      case 'history-more': discovery.history(true); updatePage(from, true); break;
      case 'history-remove':
        var watched = (discovery.home().history || []).filter(function (entry) {
          return (entry.playback ? entry.playback.ref : entry.item.ref) === button.getAttribute('data-ref');
        })[0];
        if (watched) discovery.remove(watched).catch(liveError);
        break;
      case 'discovery-more': discovery.more(page.screen, kind, true); updatePage(from, true); break;
      case 'back': back(); break;
      case 'settings-tab':
        openPage('settings', { settingsTab: value }, from);
        break;
      case 'choose-language': openLayer({type: 'language'}, from); break;
      case 'pick-language': i18n.use(value); back(); break;
      case 'setting-toggle':
        settings[value] = value === 'shadows' ? settings[value] === false : settings[value] !== true;
        writeStore('settings', settings);
        setMode();
        updatePage(from, true);
        break;
      case 'setting-source': openLayer({ type: 'source', name: value }, from); break;
      case 'add-playlist':
        openPage('settings', { playlist: { method: 'link', name: '', url: '', epg: '' } }, from);
        break;
      case 'playlist-method':
        page.playlist.method = value;
        updatePage(from, true);
        break;
      case 'playlist-browse': fileFocus = from; el('playlist-picker').click(); break;
      case 'choose-theme': openLayer({ type: 'theme' }, from); break;
      case 'pick-theme':
        settings.theme = value;
        writeStore('settings', settings);
        setMode();
        refreshOnBack = true;
        back();
        break;
      case 'collection-more': data.live.collect(page.screen, page.query, true).catch(liveError); break;
      case 'live-categories-more': data.live.moreCategories().catch(liveError); break;
      case 'library-more': library.more(page.screen).catch(liveError); break;
      case 'library-retry': Promise.all([library.load(page.screen, library.sections[page.screen].filter), library.categories(page.screen, false)]).catch(liveError); break;
      case 'library-categories-more': library.categories(page.screen, true).catch(liveError); break;
      case 'episodes-more': library.episodes(id, true).catch(liveError); break;
      case 'episodes-retry': library.episodes(id, !!data.item('series', id).episodesLoaded).catch(liveError); break;
      case 'live-more': data.live.more().catch(liveError); break;
      case 'live-refresh': data.live.load(page.filter).catch(liveError); break;
      case 'filter':
        if (library && (page.screen === 'movies' || page.screen === 'series')) {
          library.load(page.screen, value).then(function () {
            page.filter = value;
            if (page === frame().page) updatePage(from, false);
          }, liveError);
          break;
        }
        if (data.live && page.screen === 'channels') {
          data.live.load(value).then(function () { page.filter = value; updatePage(from, false); }, liveError);
          break;
        }
        page.filter = value;
        updatePage(from, false);
        break;
      case 'season':
        page.season = Number(value);
        updatePage(from, true);
        break;
      case 'details':
        if (library && kind === 'series') {
          library.episodes(id).then(function (item) {
            if (page === frame().page && item) openPage('show', {id: id, season: item.seasons.length ? item.seasons[0].number : 1}, from);
          }, liveError);
        } else openPage(kind === 'movies' ? 'movie' : 'show', { id: id }, from);
        break;
      case 'favorite': toggleFavorite(kind, id, from); break;
      case 'guide-for':
        var selection = data.live && data.live.guideSelection();
        openPage('guide', {channel: id, guideRows: selection ? selection.rows : null,
          guideFilter: selection ? selection.filter : null, guideCategory: selection ? selection.category : null}, from);
        break;
      case 'guide-now': jumpToNow(); break;
      case 'guide-row':
        // shortcut: the original guide has no preview surface, add windowed OK when its layout is approved.
        page.channel = id; openLayer({ type: 'player', kind: 'live', id: id }, from); break;
      case 'guide-refresh':
        var date = data.day(page.offset, now);
        data.guide.load(guideRefreshChannels(page), date.start, date.end, true).catch(function (error) {
          if (error.code !== 'UNKNOWN_REF') liveError();
        });
        break;
      case 'choose-date': openLayer({ type: 'date' }, from); break;
      case 'choose-channel': openLayer({ type: 'channel' }, from); break;
      case 'day-step': chooseGuideValue('offset', page.offset + Number(value), from); break;
      case 'pick-date': chooseGuideValue('offset', Number(value), from); break;
      case 'pick-channel': chooseGuideValue('channel', value, from); break;
      case 'programme':
        var programmeId = button.getAttribute('data-programme');
        var dateWindow = data.day(page.offset, now);
        var channelId = guide && guide.cells[programmeId] ? guide.cells[programmeId].entry.channelId : page.channel;
        var entry = data.guide ? data.programme(programmeId, data.item('channels', channelId), dateWindow.start, dateWindow.end) : data.programme(programmeId);
        if (!entry) {
          updatePage(from, true);
          tell(t("the_schedule_changed_choose_the_programme_again"));
          break;
        }
        page.channel = entry.channelId;
        openLayer({ type: 'programme', id: programmeId, entry: entry }, from);
        break;
      case 'demo': sessionStorage.setItem('fervo.openDemo', '1'); location.reload(); break;
      case 'source-file': if (sources) sources.pickFile().catch(function () { tell(t('action_unavailable')); }); break;
      case 'live':
        openLayer({ type: 'player', kind: 'live', id: id }, from); break;
      case 'movie': openLayer({ type: 'player', kind: 'movie', id: id }, from); break;
      case 'episode': playEpisode({
        type: 'player', kind: 'episode', id: id, season: Number(button.getAttribute('data-season')),
        episode: Number(button.getAttribute('data-episode')), ref: button.getAttribute('data-ref')
      }, from); break;
      case 'play-toggle': playback.toggle(); break;
      case 'seek-step': playback.seek(playback.snapshot().position + Number(value)); break;
      case 'mute': playback.mute(); break;
      case 'retry': playback.retry(); break;
      case 'full': toggleFull(); break;
      case 'choose-audio': openLayer({ type: 'audio' }, from); break;
      case 'choose-subtitles': openLayer({ type: 'subtitles' }, from); break;
      case 'pick-audio': playback.setAudio(Number(value)); back(); break;
      case 'pick-subtitles': playback.setSubtitle(Number(value)); back(); break;
      case 'next-episode': playEpisode(playerMedia.next, from, true); break;
      case 'auto-next-cancel': cancelNext(); break;
      case 'auto-next-now': playEpisode(playerMedia.next, from, true); break;
      case 'player-channel':
        var previousFrame = trail[cursor - 1];
        previousFrame.layers[previousFrame.layers.length - 1] = {type: 'player', kind: 'live', id: id};
        back();
        break;
      case 'channel-step':
        stepChannel(Number(value));
        break;
    }
  }

  function ancestorWith(node, attribute) {
    for (; node && node !== document; node = node.parentNode) {
      if (node.getAttribute && node.hasAttribute(attribute)) return node;
    }
    return null;
  }

  function selectPreview(button) {
    if (!tv || frame().page.screen !== 'channels' || button.id.indexOf('ch-') !== 0 ||
      button.getAttribute('data-action') !== 'live') return;
    var id = button.getAttribute('data-id');
    frame().page.preview = id;
    renderPreview(id);
  }

  function keyName(event) {
    var byCode = {
      13: 'Enter', 27: 'Escape', 37: 'ArrowLeft', 38: 'ArrowUp', 39: 'ArrowRight', 40: 'ArrowDown',
      461: 'BrowserBack', 10009: 'BrowserBack'
    };
    return byCode[event.keyCode] || event.key;
  }

  function moveGuide(node, direction) {
    if (data.guide && guide && node.getAttribute('data-action') === 'guide-row') {
      var page = frame().page, channels = guideChannels(page);
      page.channel = node.getAttribute('data-id');
      if (direction === 'ArrowRight') focusGuideEntry();
      else if (direction === 'ArrowLeft') focusById('nav-guide', false);
      else {
        var index = channels.map(function (channel) { return channel.id; }).indexOf(page.channel);
        var channel = channels[index + (direction === 'ArrowUp' ? -1 : 1)];
        if (channel) { page.channel = channel.id; focusGuideRow(channel.id); }
        else if (direction === 'ArrowUp') focusById('epg-now', false);
      }
      return true;
    }
    var id = node.getAttribute('data-programme');
    var cell = guide && guide.cells[id];
    if (!cell) return false;
    var entries = guide.rows[cell.row];
    var target;
    if (direction === 'ArrowLeft' || direction === 'ArrowRight') {
      var diff = direction === 'ArrowLeft' ? -1 : 1;
      target = entries[cell.column + diff];
      if (target) {
        focusProgramme(target, (Math.max(guide.day.start, target.start) + Math.min(guide.day.end, target.end)) / 2);
      } else if (diff === -1) focusById('nav-guide', false);
      return true;
    }
    var vertical = direction === 'ArrowUp' ? -1 : 1;
    for (var row = cell.row + vertical; row >= 0 && row < guide.rows.length; row += vertical) {
      target = nearestProgramme(guide.rows[row], guide.anchor);
      if (target) {
        focusProgramme(target, guide.anchor);
        return true;
      }
    }
    if (vertical === -1) focusById('epg-now', false);
    return true;
  }

  function moveFromRail(node, direction) {
    if (!navigation.contains(node)) return false;
    if (direction === 'ArrowRight') {
      closeRail();
    } else if (direction === 'ArrowLeft') {
      setRailExpanded(true);
    } else if (direction === 'ArrowUp' || direction === 'ArrowDown') {
      var items = candidates(navigation);
      var index = items.indexOf(node);
      focusNode(items[index + (direction === 'ArrowDown' ? 1 : -1)], false);
    }
    return true;
  }

  function moveInChannels(node, direction) {
    var list = el('channel-scroller');
    if (!list) return false;
    if (list.contains(node)) {
      if (direction === 'ArrowLeft') focusById('nav-channels', false);
      if (direction === 'ArrowRight') focusById('preview-play', true);
      if (direction === 'ArrowUp' || direction === 'ArrowDown') {
        var column = node.classList.contains('favorite-button') ? 'favorite-button' : 'channel-open';
        var items = candidates(list).filter(function (button) { return button.classList.contains(column) || button.id === 'live-more'; });
        var index = items.indexOf(node);
        var next = items[index + (direction === 'ArrowDown' ? 1 : -1)];
        if (next) focusNode(next, true);
        else if (direction === 'ArrowUp') {
          focusNode(el('live-filters').querySelector('.is-selected'), true);
        }
      }
      return true;
    }
    if ((node.id === 'preview-play' || node.id === 'preview-favorite') && direction === 'ArrowLeft') {
      return focusById('ch-' + previewId, true);
    }
    if ((node.id === 'preview-play' || node.id === 'preview-guide') && direction === 'ArrowUp') {
      var timing = el('preview-timing');
      if (timing.scrollHeight > timing.clientHeight + 1) return focusNode(timing, true);
      return focusById('preview-favorite', true);
    }
    if (node.id === 'preview-timing') {
      var step = Math.max(32, node.clientHeight - 24);
      if (direction === 'ArrowUp' && node.scrollTop > 0) node.scrollTop -= step;
      else if (direction === 'ArrowDown' && node.scrollTop + node.clientHeight < node.scrollHeight - 1) node.scrollTop += step;
      else if (direction === 'ArrowUp') return focusById('preview-favorite', true);
      else if (direction === 'ArrowLeft') return focusById('ch-' + previewId, true);
      else return focusById('preview-play', true);
      return true;
    }
    if (node.id === 'preview-favorite' && direction === 'ArrowDown') return focusById('preview-play', true);
    return false;
  }

  function spatialMove(node, direction) {
    var horizontal = direction === 'ArrowLeft' || direction === 'ArrowRight';
    var sign = direction === 'ArrowLeft' || direction === 'ArrowUp' ? -1 : 1;
    var rect = node.getBoundingClientRect();
    var x = (rect.left + rect.right) / 2;
    var y = (rect.top + rect.bottom) / 2;
    var best = Infinity;
    var match = null;
    candidates(scope()).forEach(function (button) {
      if (button === node || button.hasAttribute('data-programme')) return;
      var there = button.getBoundingClientRect();
      var dx = (there.left + there.right) / 2 - x;
      var dy = (there.top + there.bottom) / 2 - y;
      var forward = (horizontal ? dx : dy) * sign;
      if (forward < 3) return;
      var cross = Math.abs(horizontal ? dy : dx);
      var overlap = horizontal ?
        Math.min(rect.bottom, there.bottom) - Math.max(rect.top, there.top) :
        Math.min(rect.right, there.right) - Math.max(rect.left, there.left);
      var score = forward + cross * (overlap > 3 ? 0.62 : 3.5);
      if (score < best) {
        best = score;
        match = button;
      }
    });
    if (!topLayer() && match && navigation.contains(match) && direction === 'ArrowLeft') {
      return focusById('nav-' + activeSection(), false);
    }
    return focusNode(match, true);
  }

  function movePlayerControls(node, key) {
    var seek = el('player-seek');
    if (node === seek) {
      if (key === 'ArrowLeft' || key === 'ArrowRight') {
        playback.seek(playback.snapshot().position + (key === 'ArrowLeft' ? -5 : 5));
      } else if (key === 'ArrowDown') focusById(transportFocus, false);
      else if (key === 'ArrowUp') focusById('player-back', false);
      return true;
    }
    var transport = el('transport');
    if (!transport.contains(node)) return false;
    if (key === 'ArrowUp' && seek) {
      transportFocus = node.id;
      focusNode(seek, false);
      return true;
    }
    if (key === 'ArrowLeft' || key === 'ArrowRight') {
      var items = candidates(transport);
      var next = items[items.indexOf(node) + (key === 'ArrowRight' ? 1 : -1)];
      if (next) focusNode(next, false);
      return true;
    }
    return false;
  }

  function keydown(event) {
    var key = keyName(event);
    var layer = topLayer();
    if (key === 'Escape' || key === 'BrowserBack' || key === 'GoBack') {
      if (handleBack()) event.preventDefault();
      return;
    }
    if (!event.altKey && !event.ctrlKey && !event.metaKey && window.fervoPlayerKey(key)) { event.preventDefault(); return; }
    if (layer && key === 'Tab') {
      var tabbable = candidates(scope());
      var index = tabbable.indexOf(document.activeElement);
      if (index < 0 || (event.shiftKey ? index === 0 : index === tabbable.length - 1)) {
        event.preventDefault();
        focusNode(tabbable[event.shiftKey ? tabbable.length - 1 : 0], true);
      }
      return;
    }
    if (!tv || !/^Arrow(Left|Right|Up|Down)$/.test(key) || event.altKey || event.ctrlKey || event.metaKey) return;
    var node = document.activeElement;
    if (node && (node.id === 'search-input' || node.id === 'settings-search' || node.hasAttribute('data-field')) &&
        (key === 'ArrowLeft' || key === 'ArrowRight')) {
      if (key === 'ArrowLeft' && node.selectionStart === 0 && node.selectionEnd === 0) {
        event.preventDefault();
        focusById('nav-' + activeSection(), false);
      }
      return;
    }
    event.preventDefault();
    if (!scope().contains(node) || !visible(node) || node === document.body) {
      focusNode(defaultFocus(), true);
      return;
    }
    if (layer && layer.type === 'player' && movePlayerControls(node, key)) return;
    if (!layer) {
      if (node.id === 'playlist-epg' && key === 'ArrowDown') {
        focusById('playlist-save', true);
        return;
      }
      if (node.id === 'playlist-name' && key === 'ArrowUp') {
        focusNode(mainFocus(), true);
        return;
      }
      if (node.id === 'settings-search' && key === 'ArrowDown') {
        focusNode(main.querySelector('.settings-card'), true);
        return;
      }
      if (moveFromRail(node, key) || moveGuide(node, key) || moveInChannels(node, key)) return;
      if (guide && node.id.indexOf('epg-') === 0 && key === 'ArrowDown') {
        if (data.guide) focusGuideRow(frame().page.channel);
        else focusGuideEntry();
        return;
      }
    }
    spatialMove(node, key);
  }

  function updateClock() {
    now = Date.now();
    if (el('clock-time')) {
      el('clock-time').textContent = time(now);
      el('clock-date').textContent = clockLabel();
    }
    each(main.querySelectorAll('[data-timing]'), function (node) {
      node.innerHTML = channelTiming(data.item('channels', node.getAttribute('data-timing')));
    });
    if (previewId && el('preview-timing')) {
      var channel = data.item('channels', previewId);
      var current = data.onAir(channel, now).current;
      el('preview-title').textContent = current ? current.title : t("no_programme");
      el('preview-timing').innerHTML = previewTiming(channel);
      el('preview-next').innerHTML = previewNext(channel);
    }
    if (frame().page.screen === 'guide') {
      var day = data.day(frame().page.offset, now);
      if (data.guide) data.guide.load(guideRefreshChannels(frame().page), day.start, day.end).catch(function () {});
      if (day.start !== frame().page.renderedDay) {
        var active = document.activeElement.id;
        updatePage(active, false);
      } else updateGuideTime();
    }
    if (playerLayer) updatePlayerLabels();
    var layer = topLayer();
    if (layer && layer.type === 'programme') {
      var hasWatch = !!el('programme-watch');
      var entry = layer.entry || data.programme(layer.id);
      if (hasWatch !== !!(entry && (entry.gap || isCurrent(entry)))) {
        var focus = document.activeElement.id;
        renderOverlay(layer);
        if (!focusById(focus, false)) focusNode(defaultFocus(), false);
      }
    }
  }

  function setMode() {
    if (!tv) railExpanded = false;
    if (!Object.prototype.hasOwnProperty.call(themes, settings.theme)) settings.theme = 'graphite';
    document.documentElement.setAttribute('data-theme', settings.theme);
    document.querySelector('meta[name="theme-color"]').content = themes[settings.theme].background;
    document.documentElement.className = (tv ? 'mode-tv' : 'mode-mobile') +
      (railExpanded ? ' rail-expanded' : '') +
      (settings.shadows === false ? ' no-shadows' : '') + (settings.cover === true ? ' video-cover' : '') +
      (data.live ? ' native-live' : '') + (data.live && playerLayer ? ' native-full' : '') +
      (data.live && tv && frame().page.screen === 'channels' ? ' native-preview' : '');
  }

  document.addEventListener('click', function (event) {
    if (event.target === overlay) {
      back();
      return;
    }
    var button = ancestorWith(event.target, 'data-action');
    if (tv && railExpanded && !button && main.contains(event.target)) closeRail();
    if (button && !button.disabled && scope().contains(button)) clickAction(button);
  });

  document.addEventListener('focusin', function (event) {
    var node = event.target;
    if (!scope().contains(node)) return;
    if (tv) {
      if (navigation.contains(node) && !topLayer()) {
        if (!railExpanded) railReturnFocus = event.relatedTarget && main.contains(event.relatedTarget) ? event.relatedTarget.id : null;
        setRailExpanded(true);
      } else setRailExpanded(false);
    }
    if (!topLayer() && node.hasAttribute('data-action')) selectPreview(node);
    if (guide && node.hasAttribute('data-programme')) {
      var cell = guide.cells[node.getAttribute('data-programme')];
      if (!cell) return;
      if (guide.pendingAnchor !== null) guide.anchor = guide.pendingAnchor;
      else if (guide.focused !== cell.entry.id) {
        guide.anchor = (Math.max(guide.day.start, cell.entry.start) + Math.min(guide.day.end, cell.entry.end)) / 2;
      }
      guide.focused = cell.entry.id;
      frame().page.anchor = guide.anchor;
      frame().page.channel = cell.entry.channelId;
    }
  });

  navigation.parentNode.addEventListener('mouseleave', function () {
    if (tv && railExpanded && !topLayer()) closeRail(false);
  });

  document.addEventListener('mousemove', function (event) {
    if (!tv || topLayer()) return;
    var button = ancestorWith(event.target, 'data-action');
    if (button && navigation.contains(button) && button !== document.activeElement) {
      focusNode(button, false);
    }
    if (button && button.classList.contains('channel-open') && button !== document.activeElement) {
      focusNode(button, false);
    }
  });

  document.addEventListener('submit', function (event) {
    if (event.target.id !== 'playlist-draft-form') return;
    event.preventDefault();
    if (!waitingBack && !event.target.hasAttribute('aria-busy')) savePlaylist(frame().page.playlist);
  });

  document.addEventListener('change', function (event) {
    if (event.target.id !== 'playlist-picker' || !event.target.files.length) return;
    frame().page.playlist.file = event.target.files[0];
    updatePage('playlist-browse', true);
  });

  document.addEventListener('input', function (event) {
    var node = event.target;
    var field = node.getAttribute('data-field');
    if (field || node.id === 'settings-search' || node.id === 'search-input') frame().modified = true;
    if (field) {
      frame().page.playlist[field] = node.type === 'checkbox' ? node.checked : node.value;
      if (field === 'name' && el('playlist-title')) el('playlist-title').textContent = node.value.trim() || t("new_playlist");
      el('playlist-error').textContent = '';
      if (field === 'emptyPassword') updatePage('source-empty-password', true);
    }
    if (node.id === 'settings-search') {
      frame().page.settingsQuery = node.value;
      el('settings-grid').innerHTML = settingsCards(node.value);
    }
    if (node.id === 'search-input') {
      if (discovery) discovery.ensure('search', node.value);
      if (data.live) node.value = node.value.slice(0, 256);
      frame().page.query = node.value;
      if (data.live) data.live.collect('search', node.value).catch(liveError);
      el('results').innerHTML = resultGroups(frame().page);
    }
    if (node.id === 'player-seek') playback.seek(Number(node.value));
  });

  document.addEventListener('error', function (event) {
    var node = event.target;
    if (node.tagName === 'IMG' && node.hasAttribute('data-logo-title')) { node.parentNode.textContent = node.getAttribute('data-logo-title'); return; }
    if (node.tagName !== 'IMG' || !node.hasAttribute('data-fallback-title')) return;
    node.parentNode.classList.remove('has-art');
    node.parentNode.querySelector('.art-fallback span').textContent = node.getAttribute('data-fallback-title');
    node.hidden = true;
  }, true);

  var gesture = null, longPress = null, suppressClick = null;
  document.addEventListener('touchstart', function (event) {
    if (tv || event.touches.length !== 1) return;
    var point = event.touches[0], row = event.target.closest('.channel-open');
    gesture = {x: point.clientX, y: point.clientY, player: playerLayer && topLayer() === playerLayer && playerMedia.channel &&
      !event.target.closest('button,input')};
    if (row && !topLayer()) longPress = setTimeout(function () {
      suppressClick = row;
      openLayer({type: 'channel-actions', id: row.getAttribute('data-id')}, row.id);
    }, 600);
  }, {passive: true});
  document.addEventListener('touchmove', function (event) {
    if (!gesture || event.touches.length !== 1) return;
    var point = event.touches[0];
    if (Math.abs(point.clientX - gesture.x) + Math.abs(point.clientY - gesture.y) > 15) clearTimeout(longPress);
    if (gesture.player) event.preventDefault();
  }, {passive: false});
  document.addEventListener('touchend', function (event) {
    clearTimeout(longPress);
    var start = gesture; gesture = null;
    if (!start || !start.player || !playerLayer || !event.changedTouches.length) return;
    var point = event.changedTouches[0], dx = point.clientX - start.x, dy = point.clientY - start.y;
    if (Math.max(Math.abs(dx), Math.abs(dy)) < 48) return;
    event.preventDefault();
    if (Math.abs(dy) > Math.abs(dx)) stepChannel(dy < 0 ? 1 : -1);
    else {
      openPlayerList(dx < 0);
    }
  }, {passive: false});
  document.addEventListener('touchcancel', function () { clearTimeout(longPress); gesture = null; });
  document.addEventListener('click', function (event) {
    var row = suppressClick; suppressClick = null;
    if (row && row.contains(event.target)) { event.preventDefault(); event.stopImmediatePropagation(); }
  }, true);
  document.addEventListener('contextmenu', function (event) {
    if (!tv && event.target.closest('.channel-open')) event.preventDefault();
  });
  document.addEventListener('keydown', keydown);
  window.addEventListener('popstate', function (event) {
    waitingBack = false;
    var state = event.state;
    var key = historyKey(state);
    if (!key) return;
    var before = frame().page;
    remember();
    var cached = state.navigation && state.navigation.mode === navigationMode && historyFrames[key];
    var routes = cached ? cached.routes : readNavigation(state.navigation);
    if (routes && activeHistory && state.fervo === activeHistory.fervo &&
        state.index > 0 && state.index !== activeHistory.index &&
        ((cached && cached.trail[cached.cursor] === frame()) ||
          (restoredFrame && (!cached || (cached.restored && !cached.trail[cached.cursor].modified)))) &&
        JSON.stringify(routes) === JSON.stringify(activeHistory.navigation.routes)) {
      // Discarded layers duplicate a page; a history boundary may produce no next popstate.
      var direction = state.index < activeHistory.index ? -1 : 1;
      activeHistory = state;
      history.go(direction);
      return;
    }
    if (cached) {
      trail = cached.trail;
      cursor = cached.cursor;
      restoredFrame = cached.restored;
      refreshOnBack = refreshOnBack || before !== frame().page;
    } else {
      trail = (routes || [{ screen: 'home' }]).map(function (route) {
        return { page: makePage(route.screen, route), layers: [] };
      });
      cursor = trail.length - 1;
      restoredFrame = true;
      refreshOnBack = true;
    }
    applyFrame(cursor, true);
  });

  function availableLiveLayer(layer) {
    return !data.live || layer.type !== 'player' || layer.kind !== 'live' || layer === playerLayer || !!data.item('channels', layer.id);
  }

  function guideScopes() {
    var depth = 0, allDepth = 0, categories = new Map(), trails = new Set([trail]);
    Object.keys(historyFrames).forEach(function (key) { trails.add(historyFrames[key].trail); });
    trails.forEach(function (savedTrail) {
      savedTrail.forEach(function (entry) {
        if (entry.page.screen === 'guide' && entry.page.guideFilter === 'all' && entry.page.guideRows) {
          allDepth = Math.max(allDepth, entry.page.guideRows.length);
        } else if (entry.page.screen === 'guide' && entry.page.guideFilter === 'favorites' && entry.page.guideRows) {
          depth = Math.max(depth, entry.page.guideRows.length);
        } else if (entry.page.screen === 'guide' && entry.page.guideCategory && entry.page.guideRows) {
          var old = categories.get(entry.page.guideFilter);
          if (!old || old.depth < entry.page.guideRows.length) categories.set(entry.page.guideFilter,
            {filter: entry.page.guideFilter, category: entry.page.guideCategory, depth: entry.page.guideRows.length});
        }
      });
    });
    return {favorites: depth, all: allDepth, categories: Array.from(categories.values())};
  }

  function clearGuideFrames(keepPlayer, refreshed) {
    var previousFilter = refreshed && refreshed.previousFilter;
    var trails = new Set([trail]);
    Object.keys(historyFrames).forEach(function (key) { trails.add(historyFrames[key].trail); });
    trails.forEach(function (savedTrail) {
      savedTrail.forEach(function (entry) {
        if (keepPlayer) entry.layers = entry.layers.filter(availableLiveLayer);
        if (entry.page.screen !== 'guide') return;
        if (keepPlayer && entry.page.guideRows) {
          var origin = entry.page.guideFilter || previousFilter;
          if (origin === previousFilter || origin === data.live.currentFilter) {
            entry.page.guideRows = data.live.items.slice();
            entry.page.guideFilter = data.live.currentFilter;
            entry.page.guideCategory = refreshed.categoryIdentity || null;
          } else if (origin === 'favorites') {
            entry.page.guideRows = data.live.collections.favorites.items.slice(0, entry.page.guideRows.length);
          } else if (origin === 'all') {
            entry.page.guideRows = catalogs.channels.slice(0, entry.page.guideRows.length);
          } else {
            var view = refreshed.guides && refreshed.guides.get(origin);
            entry.page.guideRows = view ? view.rows.slice(0, entry.page.guideRows.length) : [];
            if (view) { entry.page.guideFilter = view.filter; entry.page.guideCategory = view.category; }
          }
        } else {
          delete entry.page.guideRows; delete entry.page.guideFilter; delete entry.page.guideCategory;
        }
        if (keepPlayer && data.item('channels', entry.page.channel)) return;
        entry.page.channel = null;
        entry.layers = keepPlayer ? entry.layers.filter(function (layer) { return layer.type === 'player'; }) : [];
        entry.focus = null; entry.scroll = null;
      });
    });
  }

  if (discovery) discovery.onChange(function (screen) {
    if (playerLayer || (screen && frame().page.screen !== screen)) return;
    if (frame().page.screen === 'search' && document.activeElement.id === 'search-input') {
      el('results').innerHTML = resultGroups(frame().page); return;
    }
    updatePage(document.activeElement.id, true);
  });

  if (library) library.onChange(function (change) {
    catalogs = data.catalogs;
    if (change && change.invalidated) {
      var trails = new Set([trail]);
      Object.keys(historyFrames).forEach(function (key) { trails.add(historyFrames[key].trail); });
      trails.forEach(function (savedTrail) { savedTrail.forEach(function (entry) {
        entry.layers = entry.layers.filter(function (layer) { return layer.type !== 'player' || layer.kind === 'live'; });
      }); });
      if (playerLayer && playerLayer.kind !== 'live') showPlayer(null);
    }
    if (!playerLayer) updatePage(document.activeElement.id, true);
  });

  if (data.live) {
    data.live.onChange(function (change) {
      catalogs = data.catalogs;
      if (change && change.invalidated) {
        guideRecovery = null;
        if (data.guide) data.guide.invalidate();
        clearGuideFrames(false);
      }
      if (guideRecovery && change && change.references) return;
      if (guideRecovery && !guideRecovery.current()) guideRecovery = null;
      if (change && change.categoryMissing) tell(t("the_category_changed_choose_another"));
      if (change && change.collection) {
        if (frame().page.screen !== change.collection) return;
        if (document.activeElement.id === 'search-input') { el('results').innerHTML = resultGroups(frame().page); return; }
      }
      suppressPreview = !!(change && change.stale);
      if (!playerLayer) updatePage(document.activeElement.id, true);
      suppressPreview = false;
    });
    setInterval(function () {
      if (!document.hidden && data.live.state().ref) data.live.poll().then(nativeState, liveError);
    }, 1000);
  }

  var guideRecovery = null;
  if (data.guide) data.guide.onChange(function (change) {
    if (change.unknown && data.live) {
      if (guideRecovery) return;
      var recovery = {current: data.live.referenceGuard()};
      guideRecovery = recovery;
      var selected = frame().page, date = data.day(selected.offset, now);
      if (selected.screen === 'guide' && !el('epg-retry') && main.querySelector('.guide-tools')) {
        main.querySelector('.guide-tools').insertAdjacentHTML('afterend', guideRetry(selected, date));
      }
      var scopes = guideScopes();
      data.live.refreshReferences(scopes.favorites, scopes.categories, scopes.all).then(function (page) {
        if (guideRecovery !== recovery || !page) return;
        data.guide.invalidate();
        clearGuideFrames(true, page);
        var pane = el('preview'), playingPreview = previewId, activeId = document.activeElement.id;
        suppressPreview = true;
        try {
          refreshOnBack = true;
          applyFrame(cursor, true, true);
          var visiblePreview = frame().page.screen === 'channels' && visibleChannels(frame().page).some(function (row) { return row.id === playingPreview; });
          if (pane && playingPreview && playingPreview === data.live.state().ref && visiblePreview && el('preview')) {
            el('preview').replaceWith(pane);
            previewId = playingPreview;
            frame().page.preview = playingPreview;
            focusById(activeId, false);
          } else if (pane && playingPreview && !playerLayer && !visiblePreview) {
            data.live.close().catch(liveError);
          }
        } finally {
          suppressPreview = false;
        }
        tell(page.categoryMissing ? t("the_category_changed_choose_another") : t("the_channel_list_was_refreshed_choose_the_channel_again"));
        if (frame().page.screen === 'guide' && !topLayer() && !playerLayer) {
          if (tv) focusGuideRow(frame().page.channel);
          else focusById('epg-channel', false);
        }
      }).catch(liveError).then(function () {
        if (guideRecovery === recovery) guideRecovery = null;
      });
      return;
    }
    if (guideRecovery) return;
    now = Date.now();
    var page = frame().page;
    if (page.screen === 'channels' || page.screen === 'home') {
      var channel = data.item('channels', change.channelId);
      if (!channel || channel.sourceId !== change.sourceId) return;
      each(main.querySelectorAll('[data-timing]'), function (node) {
        if (node.getAttribute('data-timing') === channel.id) node.innerHTML = channelTiming(channel);
      });
      if (previewId === channel.id && el('preview-timing')) {
        var current = data.onAir(channel, now).current;
        el('preview-title').textContent = current ? current.title : t("no_programme");
        el('preview-timing').innerHTML = previewTiming(channel);
        el('preview-next').innerHTML = previewNext(channel);
      }
      return;
    }
    if (page.screen === 'settings' && page.settingsTab === 'guide') {
      var aside = main.querySelector('.settings-explainer'), activeId = document.activeElement.id;
      if (aside) { aside.innerHTML = settingsPreview('guide'); focusById(activeId, false); }
      return;
    }
    if (page.screen !== 'guide') return;
    var date = data.day(page.offset, now);
    if (change.from !== date.start || change.to !== date.end) return;
    var channels = guideChannels(page), visibleIds = channels.map(function (channel) { return channel.id; }).join('|');
    if (settingsApi && settings.guideEmpty === false && visibleIds !== page.guideVisible) {
      var layer = topLayer();
      if (playerLayer || (layer && layer.type !== 'channel')) { refreshOnBack = true; return; }
      var active = document.activeElement, focusId = active.id, wasCell = active.hasAttribute('data-programme');
      if (!channels.some(function (channel) { return channel.id === page.channel; })) page.channel = channels.length ? channels[0].id : null;
      if (tv && pruneGuideRows(channels)) {
        page.guideVisible = visibleIds;
        updateGuideRetry(page, date);
        syncGuide();
        if (!layer && !active.isConnected && !focusById(focusId, false)) {
          if (wasCell && guide) focusGuideEntry();
          else if (!focusGuideRow(page.channel)) focusNode(mainFocus(), false);
        }
      } else updatePage(focusId, true);
      if (layer) {
        renderOverlay(layer);
        if (!focusById(focusId, true)) focusNode(defaultFocus(), true);
      }
      return;
    }
    var index = channels.findIndex(function (channel) {
      return channel.id === change.channelId && channel.sourceId === change.sourceId;
    });
    if (index < 0 || (!tv && page.channel !== change.channelId)) return;
    if (playerLayer || topLayer()) { refreshOnBack = true; return; }
    var active = document.activeElement, wasCell = active.hasAttribute('data-programme');
    if (guide) {
      var row = el('guide-row-' + change.channelId), channel = channels[index];
      if (!row) return;
      row.outerHTML = guideRow(channel, index);
      el('guide-channel-' + channel.id).innerHTML = guideChannelLabel(channel, guide.rows[index]);
    } else {
      var agenda = el('agenda');
      if (!agenda) return;
      var scrollTop = agenda.scrollTop;
      agenda.outerHTML = guideAgenda(data.item('channels', page.channel), date);
      el('agenda').scrollTop = scrollTop;
    }
    updateGuideRetry(page, date);
    if (!active.isConnected && !focusById(active.id, false)) {
      if (wasCell && guide) focusGuideEntry();
      else focusNode(mainFocus(), false);
    }
    if (page.screen === 'guide' && page.guideNowPending && !data.guide.loading(data.item('channels', page.channel), date.start, date.end)) {
      page.guideNowPending = false;
      if (guide) focusGuideEntry();
      else {
        var current = data.onAir(data.item('channels', page.channel), now).current;
        if (current) focusById('epg-' + current.id, true);
      }
    }
  });

  window.addEventListener('resize', function () {
    var next = isTV();
    if (next !== tv || (guide && guide.scale !== (window.innerWidth >= 1600 ? 4.4 : 3.35))) {
      var active = document.activeElement.id;
      tv = next;
      setMode();
      renderPage();
      if (!topLayer() && tv && !focusById(active, true)) focusNode(mainFocus(), true);
    }
    if (data.live) {
      if (playerLayer) presentLive(playerLayer.id, true);
      else if (tv && previewId) presentLive(previewId, false);
    }
  });

  window.addEventListener('pagehide', function () { if (playback) { playback.flush(); if (playback.dispose) playback.dispose(); } });
  document.addEventListener('visibilitychange', function () {
    if (document.hidden && playback) playback.flush();
    else if (!document.hidden) updateClock();
  });

  var restoredRoutes = null;
  try {
    var existingState = history.state;
    if (historyKey(existingState)) restoredRoutes = readNavigation(existingState.navigation);
  } catch (error) { /* Fall back to the stored routes if browser history is unavailable. */ }
  var restoredNative = !!restoredRoutes;
  restoredRoutes = restoredRoutes || readNavigation(loadStore('navigation'));
  restoredFrame = !!restoredRoutes;
  if (restoredRoutes) {
    trail = restoredRoutes.map(function (route) { return { page: makePage(route.screen, route), layers: [] }; });
    cursor = trail.length - 1;
  }
  try {
    if (!restoredNative) {
      restoredRoutes = trail.map(function (entry) { return navigationRoute(entry.page); });
      for (var restoredIndex = 0; restoredIndex <= cursor; restoredIndex++) {
        var state = { fervo: session, index: restoredIndex,
          navigation: { v: 1, mode: navigationMode, at: Date.now(), routes: restoredRoutes.slice(0, restoredIndex + 1) } };
        if (restoredIndex) history.pushState(state, '');
        else history.replaceState(state, '');
      }
    }
    nativeHistory = true;
  } catch (error) { /* Local playback still works in browsers without history state. */ }

  i18n.onChange(function () {
    var focused = document.activeElement && document.activeElement.id;
    localizeLabels();
    renderNavigation();
    updatePage(focused, true);
    if (playerMedia) {
      var localizedMedia = playerLayer.kind === 'live' ? null : vodMedia(playerLayer);
      if (localizedMedia) playerMedia.subtitle = localizedMedia.subtitle;
      playerControls(playerMedia);
      el('player-back').setAttribute('aria-label', t('back'));
      el('player-back').title = t('back');
      el('player-full').setAttribute('aria-label', t('fullscreen'));
      el('player-full').title = t('fullscreen');
      video.setAttribute('aria-label', t('demo_video'));
      el('player-status').removeAttribute('data-state');
      updatePlayer(playback.snapshot());
      updatePlayerLabels();
    }
    renderOverlay(topLayer());
    focusById(focused, true);
    notice.hidden = true;
  });
  setMode();
  renderNavigation();
  renderPage();
  if (tv || restoredFrame) focusNode(mainFocus(), true);
  saveNavigation();
  setInterval(updateClock, 15000);
}());
