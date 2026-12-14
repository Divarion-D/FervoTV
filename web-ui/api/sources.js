(function (root) {
  'use strict';
  var i18n = root.FervoI18n, t = i18n.t;
  root.FervoSources = {
    create: function (call, reloadCatalog, invalidateCatalog) {
      var state = {items: []}, busy = false, loadingCatalog = false, message = '', accounts = {}, ui;
      function read() {
        return call('source.state').then(function (value) {
          if (value.loading) return new Promise(function (resolve) { setTimeout(resolve, 1000); }).then(read);
          state = value;
          return value;
        });
      }
      function run(op, args, done) {
        if (busy) return;
        busy = true;
        loadingCatalog = op !== 'source.check' && op !== 'source.primary';
        if (/^source\.(update|remove|check)$/.test(op)) delete accounts[args.sourceId];
        if (loadingCatalog) invalidateCatalog();
        message = "working";
        ui.updatePage();
        var failed = false;
        return call(op, args).then(function (value) {
          if (op === 'source.check') accounts[args.sourceId] = value;
        }).catch(function () {
          failed = true;
          message = "could_not_complete_the_operation_check_the_connection_and_retry";
        }).then(read).then(function () {
          if (loadingCatalog) return reloadCatalog();
        }).then(function () {
          if (!failed) message = "done";
        }).catch(function () {
          failed = true;
          message = "could_not_read_the_state_press_refresh_state";
        }).then(function () {
          busy = loadingCatalog = false;
          if (!failed && done) done();
          ui.updatePage();
        });
      }
      function button(id, action, title, value) {
        return ui.control(id, action, title, 'button', ui.attr('data-value', value || '') + (busy ? ' disabled' : ''));
      }
      function number(value) { return value == null ? '—' : i18n.number(value); }
      function field(key, label, value, type, disabled) {
        return '<label class="playlist-field" for="source-' + key + '">' + label + '</label>' +
          '<div class="search-field"><input id="source-' + key + '" data-field="' + key + '" type="' + (type || 'text') +
          '" autocomplete="off" spellcheck="false"' + ui.attr('value', value || '') + (busy || disabled ? ' disabled' : '') + '></div>';
      }
      function checkbox(key, label, checked) {
        return '<label class="button" for="source-' + key + '"><input id="source-' + key + '" type="checkbox" data-field="' + key + '"' +
          (checked ? ' checked' : '') + (busy ? ' disabled' : '') + '>' + label + '</label>';
      }
      function editor(type, entry, from) {
        ui.openPage('settings', {playlist: {method: 'link', sourceId: entry && entry.sourceId,
          name: entry ? entry.title : '', label: entry ? entry.label : '', type: type,
          originalTitle: entry && entry.title, originalLabel: entry && entry.label,
          url: '', username: '', password: '', emptyPassword: false, userAgent: '', referer: '',
          editableOptions: state.editableOptions === true, hls: entry ? entry.hls : false, clearUserAgent: false, clearReferer: false}}, from);
      }
      return {
        read: read,
        isEmpty: function () { return !busy && state.configured === false && !state.pending && !state.loading && !state.items.length; },
        pickFile: function () { return call('settings.action', {action: 'source-file'}); },
        bind: function (helpers) { ui = helpers; },
        rows: function () {
          return '<p role="status">' + ui.esc(message ? t(message) : '') + '</p>' +
            '<div class="setting-row"><div class="source-actions">' +
            button('source-all', 'source-select', t("all_sources") + (state.selected === null ? t("selected") : ''), '') +
            button('source-read', 'source-read', t("refresh_state")) +
            button('source-refresh-all', 'source-refresh', t("refresh_all_sources"), '') +
            '</div></div>' +
            state.items.map(function (entry) {
              var id = entry.sourceId, account = accounts[id];
              var details = entry.type + t("channels_319") + number(entry.channels) +
                t("movies_320") + number(entry.movies) + t("series_321") + number(entry.series) +
                t("updated") + (entry.savedAt == null ? '—' : i18n.date(entry.savedAt, {year: 'numeric', month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit'})) +
                (entry.pending ? t("import_required") : '') + (state.primaryId === id ? t("primary") : '');
              if (account) details += t("active_325") + (account.active == null ? '—' : account.active ? t("yes") : t("no")) +
                t("trial") + (account.trial == null ? '—' : account.trial ? t("yes") : t("no")) +
                t("connections") + number(account.activeConnections) + '/' +
                number(account.maxConnections) + t("expires") +
                (account.expiresAtEpochSeconds == null ? '—' : i18n.date(account.expiresAtEpochSeconds * 1000, {year: 'numeric', month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit'}));
              return '<div class="setting-row source-card">' + ui.settingText(entry.title + ' · ' + entry.label, details) +
                '<div class="source-actions">' +
                button('source-select-' + id, 'source-select', state.selected === id ? t("selected_331") : t("select"), id) +
                button('source-edit-' + id, 'source-edit', t("edit"), id) +
                button('source-refresh-' + id, 'source-refresh', entry.pending ? t("retry_import") : t("refresh"), id) +
                (state.primaryId !== id ? button('source-primary-' + id, 'source-primary', t("make_primary"), id) : '') +
                (entry.type === 'XTREAM' ? button('source-check-' + id, 'source-check', t("check_account"), id) : '') +
                button('source-remove-' + id, 'source-remove', t("delete"), id) + '</div></div>';
            }).join('') + '<div class="setting-row"><div class="source-actions">' +
            button('source-add-m3u', 'source-add', t("add_m3u_playlist"), 'M3U') +
            button('source-add-xtream', 'source-add', t("add_xtream"), 'XTREAM') +
            '</div></div><div class="setting-row"><div class="source-actions">' +
            ui.control('settings-source-file', 'source-file', t('from_file'), 'button') + '</div></div>';
        },
        isBusy: function () { return busy; },
        isLoadingCatalog: function () { return loadingCatalog; },
        message: function () { return message ? t(message) : ''; },
        fields: function (draft) {
          return field('label', t("short_label"), draft.label) +
            (draft.type === 'XTREAM' ? field('username', t("username"), draft.username) + field('password', t("password"), draft.password, 'password', draft.emptyPassword) +
              '<label class="button" for="source-empty-password"><input id="source-empty-password" type="checkbox" data-field="emptyPassword"' +
              (draft.emptyPassword ? ' checked' : '') + (busy ? ' disabled' : '') + '>' + t("use_an_empty_password") + '</label>' : '') +
            (draft.editableOptions && draft.type === 'XTREAM' ? checkbox('hls', t('xtream_hls'), draft.hls) : '') +
            field('userAgent', t("user_agent_optional"), draft.userAgent) +
            (draft.sourceId && draft.editableOptions ? checkbox('clearUserAgent', t('clear_user_agent'), draft.clearUserAgent) : '') +
            field('referer', t("referer_optional"), draft.referer) +
            (draft.sourceId && draft.editableOptions ? checkbox('clearReferer', t('clear_referer'), draft.clearReferer) : '');
        },
        save: function (draft) {
          if (busy) return;
          var args = {}, title = draft.name.trim(), label = draft.label.trim() || title.slice(0, 32);
          if (!draft.sourceId || draft.name !== draft.originalTitle) args.title = title;
          if (!draft.sourceId || draft.label !== draft.originalLabel) args.label = label;
          if (!title) { message = "enter_a_name"; ui.updatePage(); return; }
          if (!draft.sourceId || draft.url.trim()) {
            args.connection = {type: draft.type};
            args.connection[draft.type === 'XTREAM' ? 'server' : 'url'] = draft.url.trim();
            if (draft.username || !draft.sourceId) args.connection.user = draft.username;
            if (draft.emptyPassword || draft.password || !draft.sourceId) args.connection.pass = draft.emptyPassword ? '' : draft.password;
          } else if (draft.username || draft.password || draft.emptyPassword || (!draft.editableOptions && (draft.userAgent || draft.referer))) {
            message = "enter_an_address_to_change_the_connection"; ui.updatePage(); return;
          }
          var options = {};
          if (!draft.sourceId || draft.userAgent || draft.clearUserAgent) options.userAgent = draft.clearUserAgent ? '' : draft.userAgent;
          if (!draft.sourceId || draft.referer || draft.clearReferer) options.referer = draft.clearReferer ? '' : draft.referer;
          if (draft.editableOptions && draft.type === 'XTREAM') options.hls = draft.hls;
          if (args.connection) Object.keys(options).forEach(function (key) { args.connection[key] = options[key]; });
          else if (draft.editableOptions && Object.keys(options).length) args.options = options;
          if (draft.sourceId) args.sourceId = draft.sourceId;
          run(draft.sourceId ? 'source.update' : 'source.add', args, function () {
            draft.url = draft.username = draft.password = draft.userAgent = draft.referer = '';
            draft.emptyPassword = false;
            if (ui.isEditing(draft)) ui.back();
          });
        },
        modal: function (layer) {
          return {label: t("delete_source"), body: '<p>' + ui.esc(layer.title) +
            t("only_this_source_catalog_will_be_removed") + '</p>' +
            button('source-confirm-remove', 'source-confirm-remove', t("delete"), layer.sourceId) +
            ui.control('source-cancel-remove', 'back', t("cancel"), 'button')};
        },
        action: function (action, value, from) {
          if (action.indexOf('source-') !== 0) return false;
          if (busy) return true;
          if (action === 'source-file') return false;
          var entry = state.items.filter(function (item) { return item.sourceId === value; })[0];
          if (action === 'source-add') { message = ''; editor(value, null, from); }
          else if (action === 'source-edit' && entry) { message = ''; editor(entry.type, entry, from); }
          else if (action === 'source-remove' && entry) ui.openLayer({type: 'source-remove', sourceId: value, title: entry.title}, from);
          else if (action === 'source-confirm-remove') { ui.back(); run('source.remove', {sourceId: value, confirmed: true}); }
          else if (action === 'source-select') run('source.select', {sourceId: value || null});
          else if (action === 'source-refresh') run('source.refresh', {sourceId: value || null});
          else if (action === 'source-primary') run('source.primary', {sourceId: value});
          else if (action === 'source-check') run('source.check', {sourceId: value});
          else if (action === 'source-read') run('source.state', {});
          return true;
        }
      };
    }
  };
}(this));
