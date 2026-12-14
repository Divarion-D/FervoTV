(function (root, factory) {
  'use strict';
  if (typeof module === 'object' && module.exports) module.exports = factory(require('./locales.js'));
  else root.FervoI18n = factory(root.FervoLocales, root);
}(this, function (resources, root) {
  'use strict';
  var strings = resources.dictionaries, codes = resources.languages.map(function (item) { return item.code; });
  function supports(tag) { return tag === '' || codes.indexOf(tag) >= 0; }
  function languages() { return [['', t('system_language')]].concat(resources.languages.map(function (item) { return [item.code, item.name]; })); }
  var listeners = [], selected = '', locale = 'en', language = 'en', direction = 'ltr';
  function t(key, args) {
    var text = strings[language][key] || strings.en[key] || key;
    return String(text).replace(/\{(\w+)\}/g, function (match, name) { return args && args[name] != null ? String(args[name]) : match; });
  }
  function number(value, options) { return new Intl.NumberFormat(locale, options).format(value); }
  function date(value, options) {
    var date = new Date(value);
    return isFinite(date.getTime()) ? new Intl.DateTimeFormat(locale, options).format(date) : '—';
  }
  function count(key, value) {
    key = 'count_' + key;
    var forms = strings[language][key] || strings.en[key], n = Math.abs(value), form;
    if (typeof Intl.PluralRules === 'function') form = new Intl.PluralRules(language).select(value);
    else if (language === 'ru') {
      form = Math.floor(n) !== n ? 'other' : n % 10 === 1 && n % 100 !== 11 ? 'one' :
        n % 10 >= 2 && n % 10 <= 4 && (n % 100 < 12 || n % 100 > 14) ? 'few' : 'many';
    } else form = n === 1 ? 'one' : 'other';
    return (forms[form] || forms.other || strings.en[key].other).replace('{n}', number(value));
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
    if (!supports(tag)) throw new Error('INVALID_LANGUAGE');
    var previous = [selected, locale, direction].join('|');
    system = system || root && root.navigator.language || 'en';
    var requested = tag || system;
    try {
      locale = typeof Intl.getCanonicalLocales === 'function' ? Intl.getCanonicalLocales(requested)[0] || 'en' :
        requested.replace(/^iw(?=-|$)/i, 'he').replace(/^ji(?=-|$)/i, 'yi');
      new Intl.NumberFormat(locale);
    } catch (error) { locale = 'en'; }
    var base = locale.toLowerCase().split('-')[0];
    language = codes.filter(function (code) { return code.toLowerCase() === locale.toLowerCase(); })[0] ||
      (codes.indexOf(base) >= 0 ? base : 'en');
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
    if (!supports(selected)) selected = '';
    use(selected);
  }
  return {languages: languages, supports: supports, t: t, use: use, text: text, translate: translate, count: count, number: number, date: date,
    selection: function () { return selected; }, locale: function () { return locale; },
    direction: function () { return direction; }, onChange: function (listener) { listeners.push(listener); }};
}));
