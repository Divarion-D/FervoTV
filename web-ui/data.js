(function (root) {
  'use strict';
  var catalogs = {channels: [], movies: [], series: []};
  root.FervoData = {
    catalogs: catalogs, home: {feature: null, picks: []}, minute: 60000,
    item: function (kind, id) { return (catalogs[kind] || []).filter(function (row) { return row.id === id; })[0]; }
  };
}(window));
