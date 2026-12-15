(function () {
  if (window.__novaScan) { window.__novaScan(); return; } window.__novaMedia = true;
  var seen = {};
  function report(el) {
    try {
      var src = el.currentSrc || el.src;
      if (!src || src.indexOf('blob:') === 0 || src.indexOf('data:') === 0) {
        var s = el.querySelector && el.querySelector('source[src]');
        if (s) src = s.src;
      }
      if (!src || src.indexOf('blob:') === 0 || src.indexOf('data:') === 0) return;
      var key = src + '|' + Math.round(el.duration || 0);
      if (seen[key]) return; seen[key] = 1;
      NovaBridge.onMedia(JSON.stringify({
        url: src, duration: el.duration || 0,
        width: el.videoWidth || el.clientWidth || 0, height: el.videoHeight || el.clientHeight || 0,
        poster: el.poster || '', title: document.title, tag: el.tagName.toLowerCase()
      }));
    } catch (e) {}
  }
  function scan() { document.querySelectorAll('video, audio').forEach(report); }
  window.__novaScan = function () {
    seen = {}; scan();
    document.querySelectorAll('source[src],a[href],meta[property="og:video"],meta[property="og:video:url"]').forEach(function (el) {
      try {
        var url = new URL(el.src || el.href || el.content, document.baseURI);
        if (!/^https?:$/.test(url.protocol)) return;
        if (el.tagName === 'A' && !/\.(mp4|m4v|m3u8|webm|mpd|mov)$/i.test(url.pathname)) return;
        if (el.tagName === 'SOURCE' && !el.closest('video,audio')) return;
        if (!Object.keys(seen).some(function(k){return k.indexOf(url.href+'|')===0;}))
          NovaBridge.onMedia(JSON.stringify({url:url.href,title:document.title,tag:'video'}));
      } catch(e) {}
    });
  };
  document.addEventListener('loadedmetadata' , function (e) { if (e.target.tagName) report(e.target); }, true);
  document.addEventListener('play', function (e) { if (e.target.tagName) report(e.target); }, true);
  setInterval(scan, 2500); window.__novaScan();
})();
