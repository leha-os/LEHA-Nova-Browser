(function () {
  function score(el) {
    var text = el.innerText || '';
    var ps = el.querySelectorAll('p').length;
    var links = 0; el.querySelectorAll('a').forEach(function (a) { links += (a.innerText || '').length; });
    return text.length * (1 - Math.min(0.9, links / Math.max(1, text.length))) + ps * 120;
  }
  var candidates = document.querySelectorAll('article, main, [role=main], .post, .article, .entry-content, .content, #content, .story, .detail, .fck_detail, .article-content, .post-content, section, div');
  var best = document.body, bestScore = 0;
  candidates.forEach(function (el) {
    if (el.offsetHeight < 200) return;
    var s = score(el);
    if (el.tagName === 'DIV' || el.tagName === 'SECTION') s *= 0.85;
    if (s > bestScore) { bestScore = s; best = el; }
  });
  var clone = best.cloneNode(true);
  clone.querySelectorAll('script, style, noscript, iframe, form, nav, aside, footer, header, button, input, svg, [class*="share"], [class*="related"], [class*="comment"], [class*="advert"], [id*="ad-"], [class*="banner"]').forEach(function (n) { n.remove(); });
  clone.querySelectorAll('*').forEach(function (n) { n.removeAttribute('style'); n.removeAttribute('class'); n.removeAttribute('onclick'); });
  clone.querySelectorAll('img').forEach(function (img) {
    var src = img.getAttribute('data-src') || img.getAttribute('data-original') || img.src;
    if (src) img.src = src;
  });
  var title = (document.querySelector('h1') || {}).innerText || document.title;
  var text = (clone.innerText || '').replace(/\n{3,}/g, '\n\n').trim();
  return JSON.stringify({
    title: title, html: clone.innerHTML, text: text,
    lang: document.documentElement.lang || '', url: location.href
  });
})();
