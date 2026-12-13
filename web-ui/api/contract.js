(function (root, factory) {
  'use strict';
  var api = factory();
  if (typeof module === 'object' && module.exports) module.exports = api;
  else root.FervoApiContract = api;
}(this, function () {
  'use strict';
  return {
    version: 1,
    maxRequest: 8192,
    maxPage: 100,
    operations: [
      'hello', 'capabilities', 'request.cancel',
      'source.list', 'source.select', 'source.add', 'source.update', 'source.remove', 'source.refresh',
      'catalog.list', 'catalog.categories', 'catalog.episodes',
      'epg.window', 'epg.refresh', 'search.list',
      'favorite.list', 'favorite.set', 'history.list', 'history.remove',
      'position.get', 'position.set', 'settings.get', 'settings.set', 'settings.action',
      'player.open', 'player.close', 'player.state', 'player.present', 'player.seek', 'player.setPaused',
      'player.retry', 'player.setMuted', 'player.tracks', 'player.selectTrack', 'player.subscribe', 'player.unsubscribe'
    ],
    events: ['player.state', 'player.tracks', 'player.error']
  };
}));
