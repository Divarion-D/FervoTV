(function (root) {
  'use strict';
  // The packaged entry always uses the TV layout, including narrow simulator windows.
  if (!/[?&]mode=tv(?:&|$)/.test(root.location.search)) {
    root.location.replace('index.html?mode=tv');
    return;
  }
  root.addEventListener('keydown', function (event) {
    if (event.keyCode !== 461 || event.defaultPrevented) return;
    event.preventDefault();
    // Shared document handler consumes layers/history first; root Back returns to webOS.
    if (root.webOS && root.webOS.platformBack) root.webOS.platformBack();
    else root.close();
  });
  root.document.addEventListener('mousemove', function (event) {
    var document = root.document;
    var scope = document.getElementById('overlay');
    if (scope.hidden) scope = document.getElementById('player');
    if (scope.hidden) scope = document.getElementById('shell');
    for (var node = event.target; node && node !== document; node = node.parentNode) {
      if ((node.tagName === 'BUTTON' || node.tagName === 'INPUT') && scope.contains(node)) {
        if (!node.disabled && node !== document.activeElement) node.focus();
        return;
      }
    }
  });
}(window));
