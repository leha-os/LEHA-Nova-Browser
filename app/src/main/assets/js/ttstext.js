(function () {
  var out = [];
  window.__novaTtsBlocks = [];
  document.querySelectorAll('h1,h2,h3,p,li,blockquote').forEach(function (el) {
    var t = (el.innerText || '').trim();
    if (t.length > 20 && el.offsetHeight > 0) { window.__novaTtsBlocks.push(el); out.push(t); }
  });
  if (out.length === 0) out = (document.body.innerText || '').split(/\n+/).filter(function (t) { return t.trim().length > 20; });
  return JSON.stringify({ lang: document.documentElement.lang || '', blocks: out });
})();
