(function () {
  if (window.__novaBg) return; window.__novaBg = true;
  try {
    Object.defineProperty(document, 'hidden', { get: function () { return false; }, configurable: true });
    Object.defineProperty(document, 'visibilityState', { get: function () { return 'visible'; }, configurable: true });
    Object.defineProperty(document, 'webkitVisibilityState', { get: function () { return 'visible'; }, configurable: true });
    var stop = function (e) { e.stopImmediatePropagation(); };
    window.addEventListener('visibilitychange', stop, true);
    document.addEventListener('visibilitychange', stop, true);
    window.addEventListener('pagehide', stop, true);
    window.addEventListener('blur', stop, true);
  } catch (e) {}
})();
