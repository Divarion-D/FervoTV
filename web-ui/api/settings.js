(function (root, factory) {
  'use strict';
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.FervoSettings = factory();
}(this, function () {
  'use strict';
  var i18n = typeof module === 'object' && module.exports ? require('../i18n.js') : window.FervoI18n;
  var t = i18n.t;
  function create(api) {
    var values = {}, about = null, memory = {}, writable = [], busy = false, ui;
    var resets = ['engine', 'live-engine', 'live-format', 'scale', 'volume', 'audio-delay', 'audio-track', 'subtitle-track'];
    function accept(state) {
      Object.keys(values).forEach(function (key) { delete values[key]; });
      Object.keys(state.values).forEach(function (key) { values[key] = state.values[key]; });
      about = state.about || null;
      memory = state.playerMemory || {};
      writable = Array.isArray(state.writable) ? state.writable : Object.keys(state.values);
      if (typeof values.language === 'string') i18n.use(values.language, state.systemLanguage);
      return values;
    }
    function choices() { return {
      language: {name: t('interface_language'), options: i18n.languages()},
      epgDays: {name: t("guide_days"), options: Array.from({length: 14}, function (_, i) { return [i + 1, i18n.number(i + 1)]; })},
      epgShift: {name: t("guide_offset"), options: Array.from({length: 113}, function (_, i) { var n = (i - 56) * 15; return [n, i18n.number(n) + t("min")]; })},
      playlistRefresh: {name: t("auto_refresh_playlist"), options: [['ON_START', t("at_startup")], ['HOURS_6', t("every_6_hours")],
        ['DAILY', t("daily")], ['WEEKLY', t("weekly")], ['EVERY_N_DAYS', t("every_few_days")], ['MANUAL', t("manual")]]},
      refreshDays: {name: t("refresh_interval"), options: [2, 3, 5, 7, 10, 14, 30].map(function (n) { return [n, i18n.number(n) + t("days")]; })},
      playerVolume: {name: t("default_volume"), options: Array.from({length: 16}, function (_, i) { return [i * 10, i18n.number(i / 10, {style: 'percent'})]; })}
    }; }
    function select(key) {
      if (!canWrite(key)) return '';
      var c = choices()[key], option = c.options.filter(function (row) { return row[0] === values[key]; })[0];
      return ui.control('setting-' + key, 'settings-choice', ui.settingText(c.name, option ? option[1] : String(values[key])),
        'setting-row setting-control', ui.attr('data-value', key) + ' aria-haspopup="dialog"');
    }
    function button(action, name, label) { return ui.control('settings-' + action, 'settings-action', name, 'button', ui.attr('data-value', action) + ui.attr('aria-label', label || name)); }
    function canWrite(key) { return writable.indexOf(key) >= 0; }
    function toggle(key, name, description) { return canWrite(key) ? ui.settingToggle(key, name, description, values[key]) : ''; }
    function writing(value) { busy = value; if (ui) ui.stateChanged(); }
    function write(patch) {
      if (busy) return Promise.reject(new Error('BUSY'));
      if (Object.keys(patch).some(function (key) { return !canWrite(key); })) return Promise.reject(new Error('UNSUPPORTED'));
      writing(true);
      return api.call('settings.set', {values: patch}).then(accept).then(function (value) {
        writing(false); return value;
      }, function (error) { writing(false); throw error; });
    }
    function save(key, value, from, close) {
      if (busy) return;
      var patch = {}, layer = ui.topLayer(), page = ui.page(); patch[key] = value;
      write(patch).then(function () {
        ui.changed(key);
        if (close && ui.topLayer() === layer) ui.back();
        else if (ui.page() === page && !ui.topLayer()) ui.updatePage(from, true);
      }).catch(function () {
        if (ui.page() === page && ui.topLayer() === layer) ui.restoreFocus(from, false);
        ui.tell(t("could_not_save_the_setting_try_again"));
      });
    }
    return {
      values: values,
      read: function () { return api.call('settings.get').then(accept).then(function (value) {
        if (ui) ui.changed();
        return value;
      }); },
      write: write,
      bind: function (helpers) { ui = helpers; },
      sync: function (container) {
        container.setAttribute('aria-busy', String(busy));
        Array.prototype.forEach.call(container.querySelectorAll('[data-action]'), function (button) {
          var action = button.getAttribute('data-action'), key;
          if (action === 'setting-toggle' || action === 'settings-choice') key = button.getAttribute('data-value');
          else if (action === 'choose-theme' || action === 'pick-theme') key = 'theme';
          else if (action === 'settings-pick') key = ui.topLayer() && ui.topLayer().key;
          else if (action === 'settings-action' || action === 'settings-reset-confirm') { button.disabled = busy; return; }
          else return;
          button.disabled = busy || !canWrite(key);
        });
      },
      rows: function (category) {
        if (category === 'interface') return select('language');
        if (category === 'quick') return toggle('rememberLive', t("remember_category_and_channel"), t("shared_live_tv_setting"));
        if (category === 'playback') return select('playerVolume') +
          toggle('autoNext', t("next_episode"), t("continue_watching_automatically")) +
          toggle('preview', t("channel_preview_367"), t("video_beside_the_channel_list")) +
          toggle('previewSound', t("preview_sound"), t("shared_live_tv_setting")) +
          resets.filter(function (name) { return typeof memory['reset-' + name] === 'number'; }).map(function (name) {
            return '<div class="setting-row">' + ui.settingText(t('reset_' + name.replace(/-/g, '_')), i18n.number(memory['reset-' + name])) +
              button('reset-' + name, t('reset_saved_choices'), t('reset_saved_choices') + ': ' + t('reset_' + name.replace(/-/g, '_'))) + '</div>';
          }).join('');
        if (category === 'guide') return select('epgDays') + select('epgShift') +
          toggle('guideEmpty', t("channels_without_programmes"), t("show_in_the_tv_guide"));
        if (category === 'sources') return select('playlistRefresh') +
          (values.playlistRefresh === 'EVERY_N_DAYS' ? select('refreshDays') : '') +
          toggle('autoLogos', t("find_logos_automatically"), t("shared_app_setting"));
        if (category === 'about') return !about ? ui.settingValue(t("application"), 'Fervo TV', t("settings_are_saved_on_this_device")) :
          ui.settingValue(t("version"), about.version + ' (' + about.build + ')' + (about.debug ? ' debug' : ''), t("installed_fervo_tv_build")) +
          ui.settingValue(t("author"), about.author, 'Fervo TV') + ui.settingValue(t("repository"), about.repository, t("the_link_remains_visible_without_a_browser")) +
          button('repository', t("open_repository")) + button('changelog', t("what_s_new")) + button('licenses', t("licenses")) +
          button('save-file', t('save_settings_file')) + button('load-file', t('load_settings_file'));
        return '';
      },
      modal: function (layer) {
        if (layer.type === 'settings-reset') return {label: t('reset_saved_choices'), body: '<p>' + ui.esc(t('reset_' + layer.reset.replace('reset-', '').replace(/-/g, '_'))) + '</p>' +
          '<p>' + t('reset_choices_confirm') + '</p>' + ui.control('settings-reset-confirm', 'settings-reset-confirm', t('reset_saved_choices'), 'button') +
          ui.control('settings-reset-cancel', 'back', t('cancel'), 'button')};
        if (layer.type === 'settings-document') return {label: t(layer.document === 'changelog' ? 'what_s_new' : 'licenses'), body: '<p>' + t('original_document_language') + '</p><pre style="white-space:pre-wrap;overflow-wrap:anywhere">' + ui.esc(layer.text) + '</pre>'};
        if (layer.type !== 'settings-choice') return null;
        var c = choices()[layer.key];
        return {label: c.name, body: c.options.map(function (row, index) {
          return ui.dialogOption('settings-option-' + index, 'settings-pick', String(index), ui.esc(row[1]), values[layer.key] === row[0]);
        }).join('')};
      },
      action: function (action, value, from) {
        if (action === 'settings-reset-confirm') {
          var resetLayer = ui.topLayer(), resetPage = ui.page();
          if (busy || !resetLayer || resetLayer.type !== 'settings-reset') return true;
          writing(true);
          api.call('settings.action', {action: resetLayer.reset, confirmed: true}).then(accept).then(function () {
            ui.changed('playerMemory');
            writing(false);
            if (ui.topLayer() === resetLayer) ui.back();
            else if (ui.page() === resetPage && !ui.topLayer()) ui.updatePage(from, true);
          }).catch(function () { writing(false); ui.tell(t('action_unavailable')); });
        } else if (action === 'setting-toggle') save(value, value === 'shadows' ? values[value] === false : values[value] !== true, from);
        else if (action === 'pick-theme') save('theme', value, from, true);
        else if (action === 'settings-choice' && choices()[value]) ui.openLayer({type: 'settings-choice', key: value}, from);
        else if (action === 'settings-pick') {
          var layer = ui.topLayer(), option = layer && choices()[layer.key] && choices()[layer.key].options[Number(value)];
          if (option) save(layer.key, option[0], from, true);
        } else if (action === 'settings-action') {
          if (busy) return true;
          if (Object.prototype.hasOwnProperty.call(memory, value)) ui.openLayer({type: 'settings-reset', reset: value}, from);
          else if (value === 'changelog' || value === 'licenses') {
            var page = ui.page();
            api.call('settings.get', {document: value}).then(function (result) {
              if (ui.page() === page && !ui.topLayer()) ui.openLayer({type: 'settings-document', document: value, text: result.text}, from);
            }).catch(function () { ui.tell(t("could_not_open_the_document")); });
          } else api.call('settings.action', {action: value}).catch(function () { ui.tell(t("action_unavailable")); });
        } else return false;
        return true;
      }
    };
  }
  return {create: create};
}));
