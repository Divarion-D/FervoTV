(function (root) {
  'use strict';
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
        message = 'Выполняется…';
        ui.updatePage();
        var failed = false;
        return call(op, args).then(function (value) {
          if (op === 'source.check') accounts[args.sourceId] = value;
        }).catch(function () {
          failed = true;
          message = 'Не удалось выполнить операцию. Проверьте подключение и повторите.';
        }).then(read).then(function () {
          if (loadingCatalog) return reloadCatalog();
        }).then(function () {
          if (!failed) message = 'Готово';
        }).catch(function () {
          failed = true;
          message = 'Не удалось прочитать состояние. Нажмите «Обновить состояние».';
        }).then(function () {
          busy = loadingCatalog = false;
          if (!failed && done) done();
          ui.updatePage();
        });
      }
      function button(id, action, title, value) {
        return ui.control(id, action, title, 'button', ui.attr('data-value', value || '') + (busy ? ' disabled' : ''));
      }
      function field(key, label, value, type, disabled) {
        return '<label class="playlist-field" for="source-' + key + '">' + label + '</label>' +
          '<div class="search-field"><input id="source-' + key + '" data-field="' + key + '" type="' + (type || 'text') +
          '" autocomplete="off" spellcheck="false"' + ui.attr('value', value || '') + (busy || disabled ? ' disabled' : '') + '></div>';
      }
      function editor(type, entry, from) {
        ui.openPage('settings', {playlist: {method: 'link', sourceId: entry && entry.sourceId,
          name: entry ? entry.title : '', label: entry ? entry.label : '', type: type,
          originalTitle: entry && entry.title, originalLabel: entry && entry.label,
          url: '', username: '', password: '', emptyPassword: false, userAgent: '', referer: ''}}, from);
      }
      return {
        read: read,
        bind: function (helpers) { ui = helpers; },
        rows: function () {
          return '<p role="status">' + ui.esc(message) + '</p>' +
            button('source-read', 'source-read', 'Обновить состояние') +
            button('source-all', 'source-select', 'Все источники' + (state.selected === null ? ' (выбраны)' : ''), '') +
            button('source-refresh-all', 'source-refresh', 'Обновить все источники', '') +
            state.items.map(function (entry) {
              var id = entry.sourceId, account = accounts[id];
              var details = entry.type + ' · Каналы: ' + (entry.channels == null ? '—' : entry.channels) +
                ' · Фильмы: ' + (entry.movies == null ? '—' : entry.movies) + ' · Сериалы: ' + (entry.series == null ? '—' : entry.series) +
                ' · Обновлено: ' + (entry.savedAt == null ? '—' : new Date(entry.savedAt).toLocaleString('ru-RU')) +
                (entry.pending ? ' · Требуется импорт' : '') + (state.primaryId === id ? ' · Основной' : '');
              if (account) details += ' · Активен: ' + (account.active == null ? '—' : account.active ? 'да' : 'нет') +
                ' · Пробный: ' + (account.trial == null ? '—' : account.trial ? 'да' : 'нет') +
                ' · Подключения: ' + (account.activeConnections == null ? '—' : account.activeConnections) + '/' +
                (account.maxConnections == null ? '—' : account.maxConnections) + ' · Срок: ' +
                (account.expiresAtEpochSeconds == null ? '—' : new Date(account.expiresAtEpochSeconds * 1000).toLocaleString('ru-RU'));
              return '<div class="setting-row"><div>' + ui.settingText(entry.title + ' · ' + entry.label, details) +
                button('source-select-' + id, 'source-select', state.selected === id ? 'Выбран' : 'Выбрать', id) +
                button('source-edit-' + id, 'source-edit', 'Изменить', id) +
                button('source-refresh-' + id, 'source-refresh', entry.pending ? 'Повторить импорт' : 'Обновить', id) +
                (state.primaryId !== id ? button('source-primary-' + id, 'source-primary', 'Сделать основным', id) : '') +
                (entry.type === 'XTREAM' ? button('source-check-' + id, 'source-check', 'Проверить аккаунт', id) : '') +
                button('source-remove-' + id, 'source-remove', 'Удалить', id) + '</div></div>';
            }).join('') + button('source-add-m3u', 'source-add', 'Добавить плейлист M3U', 'M3U') +
            button('source-add-xtream', 'source-add', 'Добавить Xtream', 'XTREAM') +
            ui.control('open-classic', 'classic', 'Обычный интерфейс / локальный файл', 'button') +
            ui.control('open-demo', 'demo', 'Посмотреть демо', 'button');
        },
        isBusy: function () { return busy; },
        isLoadingCatalog: function () { return loadingCatalog; },
        message: function () { return message; },
        fields: function (draft) {
          return field('label', 'Короткая метка', draft.label) +
            (draft.type === 'XTREAM' ? field('username', 'Логин', draft.username) + field('password', 'Пароль', draft.password, 'password', draft.emptyPassword) +
              '<label class="button" for="source-empty-password"><input id="source-empty-password" type="checkbox" data-field="emptyPassword"' +
              (draft.emptyPassword ? ' checked' : '') + (busy ? ' disabled' : '') + '>Использовать пустой пароль</label>' : '') +
            field('userAgent', 'User-Agent (необязательно)', draft.userAgent) + field('referer', 'Referer (необязательно)', draft.referer);
        },
        save: function (draft) {
          if (busy) return;
          var args = {}, title = draft.name.trim(), label = draft.label.trim() || title.slice(0, 32);
          if (!draft.sourceId || draft.name !== draft.originalTitle) args.title = title;
          if (!draft.sourceId || draft.label !== draft.originalLabel) args.label = label;
          if (!title) { message = 'Введите название'; ui.updatePage(); return; }
          if (!draft.sourceId || draft.url.trim()) {
            args.connection = {type: draft.type};
            args.connection[draft.type === 'XTREAM' ? 'server' : 'url'] = draft.url.trim();
            if (draft.username || !draft.sourceId) args.connection.user = draft.username;
            if (draft.emptyPassword || draft.password || !draft.sourceId) args.connection.pass = draft.emptyPassword ? '' : draft.password;
          } else if (draft.username || draft.password || draft.emptyPassword || draft.userAgent || draft.referer) {
            message = 'Для изменения подключения введите адрес.'; ui.updatePage(); return;
          }
          if (args.connection && (!draft.sourceId || draft.userAgent)) args.connection.userAgent = draft.userAgent;
          if (args.connection && (!draft.sourceId || draft.referer)) args.connection.referer = draft.referer;
          if (draft.sourceId) args.sourceId = draft.sourceId;
          run(draft.sourceId ? 'source.update' : 'source.add', args, function () {
            draft.url = draft.username = draft.password = draft.userAgent = draft.referer = '';
            draft.emptyPassword = false;
            if (ui.isEditing(draft)) ui.back();
          });
        },
        modal: function (layer) {
          return {label: 'Удалить источник?', body: '<p>' + ui.esc(layer.title) +
            '. Будет удалён только каталог этого источника.</p>' +
            button('source-confirm-remove', 'source-confirm-remove', 'Удалить', layer.sourceId) +
            ui.control('source-cancel-remove', 'back', 'Отмена', 'button')};
        },
        action: function (action, value, from) {
          if (action.indexOf('source-') !== 0) return false;
          if (busy) return true;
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
