(function (root, factory) {
  'use strict';
  if (typeof module === 'object' && module.exports) module.exports = factory(require('./locales.js'));
  else root.FervoI18n = factory(root.FervoLocales, root);
}(this, function (strings, root) {
  'use strict';
  var listeners = [], selected = '', locale = 'en', language = 'en', direction = 'ltr';
  function t(key, args) {
    var entry = strings[key], text = entry ? entry[language === 'ru' ? 1 : 0] || entry[0] : key;
    return String(text).replace(/\{(\w+)\}/g, function (match, name) { return args && args[name] != null ? String(args[name]) : match; });
  }
  function number(value, options) { return new Intl.NumberFormat(locale, options).format(value); }
  function date(value, options) { return new Intl.DateTimeFormat(locale, options).format(new Date(value)); }
  function count(key, value) {
    var forms = strings['count_' + key][language === 'ru' ? 1 : 0], form = new Intl.PluralRules(language).select(value);
    return (forms[form] || forms.other).replace('{n}', number(value));
  }
  function text(node, key) {
    node.setAttribute('data-i18n', key);
    node.textContent = key ? t(key) : '';
  }
  function translate(document) {
    document.documentElement.lang = language;
    document.documentElement.dir = direction;
    Array.prototype.forEach.call(document.querySelectorAll('[data-i18n]'), function (node) { text(node, node.getAttribute('data-i18n')); });
    Array.prototype.forEach.call(document.querySelectorAll('[data-i18n-label]'), function (node) {
      node.setAttribute('aria-label', t(node.getAttribute('data-i18n-label')));
    });
  }
  function use(tag, system) {
    if (['', 'ru', 'en'].indexOf(tag) < 0) throw new Error('INVALID_LANGUAGE');
    var previous = [selected, locale, direction].join('|');
    system = system || root && root.navigator.language || 'en';
    var requested = tag || system;
    try { locale = Intl.getCanonicalLocales(requested)[0] || 'en'; } catch (error) { locale = 'en'; }
    var base = locale.toLowerCase().split('-')[0];
    language = base === 'ru' ? 'ru' : 'en';
    direction = /^(ar|fa|he|ur|ps|dv|yi)$/.test(base) ? 'rtl' : 'ltr';
    selected = tag;
    if (root) {
      try { root.localStorage.setItem('fervo-tv.language', tag); } catch (error) { /* Platform settings remain authoritative. */ }
      translate(root.document);
    }
    if (previous !== [selected, locale, direction].join('|')) listeners.slice().forEach(function (listener) { listener(); });
  }
  if (root) {
    try { selected = root.localStorage.getItem('fervo-tv.language') || ''; } catch (error) { /* System language is the default. */ }
    if (['', 'ru', 'en'].indexOf(selected) < 0) selected = '';
    use(selected);
  }
  return {t: t, use: use, text: text, translate: translate, count: count, number: number, date: date,
    selection: function () { return selected; }, locale: function () { return locale; },
    direction: function () { return direction; }, onChange: function (listener) { listeners.push(listener); }};
}));
