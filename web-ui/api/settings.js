(function (root, factory) {
  'use strict';
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.FervoSettings = factory();
}(this, function () {
  'use strict';
  function create(api) {
    var values = {}, about = null, writable = [], busy = false, ui;
    function accept(state) {
      Object.keys(values).forEach(function (key) { delete values[key]; });
      Object.keys(state.values).forEach(function (key) { values[key] = state.values[key]; });
      about = state.about || null;
      writable = Array.isArray(state.writable) ? state.writable : Object.keys(state.values);
      return values;
    }
    var choices = {
      epgDays: {name: 'Дней программы', options: Array.from({length: 14}, function (_, i) { return [i + 1, String(i + 1)]; })},
      epgShift: {name: 'Сдвиг программы', options: Array.from({length: 113}, function (_, i) { var n = (i - 56) * 15; return [n, n + ' мин']; })},
      playlistRefresh: {name: 'Автообновление плейлиста', options: [['ON_START', 'При запуске'], ['HOURS_6', 'Каждые 6 часов'],
        ['DAILY', 'Раз в день'], ['WEEKLY', 'Раз в неделю'], ['EVERY_N_DAYS', 'Через несколько дней'], ['MANUAL', 'Вручную']]},
      refreshDays: {name: 'Интервал обновления', options: [2, 3, 5, 7, 10, 14, 30].map(function (n) { return [n, n + ' дн.']; })},
      playerVolume: {name: 'Громкость по умолчанию', options: Array.from({length: 16}, function (_, i) { return [i * 10, i * 10 + '%']; })}
    };
    function select(key) {
      if (!canWrite(key)) return '';
      var c = choices[key], option = c.options.filter(function (row) { return row[0] === values[key]; })[0];
      return ui.control('setting-' + key, 'settings-choice', ui.settingText(c.name, option ? option[1] : String(values[key])),
        'setting-row setting-control', ui.attr('data-value', key) + ' aria-haspopup="dialog"');
    }
    function button(action, name) { return ui.control('settings-' + action, 'settings-action', name, 'button', ui.attr('data-value', action)); }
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
        ui.tell('Не удалось сохранить настройку. Повторите попытку.');
      });
    }
    return {
      values: values,
      read: function () { return api.call('settings.get').then(accept); },
      write: write,
      bind: function (helpers) { ui = helpers; },
      sync: function (container) {
        container.setAttribute('aria-busy', String(busy));
        Array.prototype.forEach.call(container.querySelectorAll('[data-action]'), function (button) {
          var action = button.getAttribute('data-action'), key;
          if (action === 'setting-toggle' || action === 'settings-choice') key = button.getAttribute('data-value');
          else if (action === 'choose-theme' || action === 'pick-theme') key = 'theme';
          else if (action === 'settings-pick') key = ui.topLayer() && ui.topLayer().key;
          else return;
          button.disabled = busy || !canWrite(key);
        });
      },
      rows: function (category) {
        if (category === 'quick') return toggle('rememberLive', 'Запоминать категорию и канал', 'Настройка эфира, общая с обычным интерфейсом');
        if (category === 'playback') return select('playerVolume') +
          toggle('autoNext', 'Следующая серия', 'Автоматически продолжать просмотр') +
          toggle('preview', 'Превью канала', 'Видео рядом со списком каналов') +
          toggle('previewSound', 'Звук превью', 'Общая настройка эфира в приложении');
        if (category === 'guide') return select('epgDays') + select('epgShift') +
          toggle('guideEmpty', 'Каналы без программы', 'Показывать в телегиде');
        if (category === 'sources') return select('playlistRefresh') +
          (values.playlistRefresh === 'EVERY_N_DAYS' ? select('refreshDays') : '') +
          toggle('autoLogos', 'Автоподбор логотипов', 'Общая настройка приложения');
        if (category === 'about') return !about ? ui.settingValue('Приложение', 'Fervo TV', 'Настройки сохраняются на устройстве') :
          ui.settingValue('Версия', about.version + ' (' + about.build + ')' + (about.debug ? ' debug' : ''), 'Установленная сборка Fervo TV') +
          ui.settingValue('Автор', about.author, 'Fervo TV') + ui.settingValue('Репозиторий', about.repository, 'Ссылка остаётся видна и без браузера') +
          button('repository', 'Открыть репозиторий') + button('changelog', 'Что нового') + button('licenses', 'Лицензии') +
          button('classic', 'Другие настройки / файл настроек');
        return '';
      },
      modal: function (layer) {
        if (layer.type === 'settings-document') return {label: layer.title, body: '<pre style="white-space:pre-wrap;overflow-wrap:anywhere">' + ui.esc(layer.text) + '</pre>'};
        if (layer.type !== 'settings-choice') return null;
        var c = choices[layer.key];
        return {label: c.name, body: c.options.map(function (row, index) {
          return ui.dialogOption('settings-option-' + index, 'settings-pick', String(index), ui.esc(row[1]), values[layer.key] === row[0]);
        }).join('')};
      },
      action: function (action, value, from) {
        if (action === 'setting-toggle') save(value, value === 'shadows' ? values[value] === false : values[value] !== true, from);
        else if (action === 'pick-theme') save('theme', value, from, true);
        else if (action === 'settings-choice' && choices[value]) ui.openLayer({type: 'settings-choice', key: value}, from);
        else if (action === 'settings-pick') {
          var layer = ui.topLayer(), option = layer && choices[layer.key] && choices[layer.key].options[Number(value)];
          if (option) save(layer.key, option[0], from, true);
        } else if (action === 'settings-action') {
          if (value === 'changelog' || value === 'licenses') {
            var page = ui.page();
            api.call('settings.get', {document: value}).then(function (result) {
              if (ui.page() === page && !ui.topLayer()) ui.openLayer({type: 'settings-document', title: value === 'changelog' ? 'Что нового' : 'Лицензии', text: result.text}, from);
            }).catch(function () { ui.tell('Не удалось открыть документ.'); });
          } else api.call('settings.action', {action: value}).catch(function () { ui.tell('Действие недоступно.'); });
        } else return false;
        return true;
      }
    };
  }
  return {create: create};
}));
