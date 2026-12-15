(function () {
  if (window.__novaYt) return; window.__novaYt = true;
  var css = document.createElement('style');
  css.textContent = [
    'ytd-ad-slot-renderer','ytd-promoted-sparkles-web-renderer','ytd-display-ad-renderer',
    'ytd-companion-slot-renderer','ytd-player-legacy-desktop-watch-ads-renderer','#player-ads',
    'ytm-promoted-sparkles-web-renderer','ytm-companion-ad-renderer','ad-slot-renderer',
    'ytm-promoted-video-renderer','.ytp-ad-overlay-container','.ytp-ad-image-overlay',
    'ytd-in-feed-ad-layout-renderer','ytm-ad-slot-renderer','#masthead-ad','.ytd-banner-promo-renderer'
  ].join(',') + '{display:none!important}';
  (document.head || document.documentElement).appendChild(css);
  function tick() {
    try {
      var player = document.querySelector('.html5-video-player, #movie_player');
      var video = document.querySelector('video');
      var ad = player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'));
      if (ad && video) {
        video.muted = true;
        if (isFinite(video.duration) && video.duration > 0) video.currentTime = video.duration;
        video.playbackRate = 16;
      }
      document.querySelectorAll('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button, button[class*="skip"]').forEach(function (b) { b.click(); });
      document.querySelectorAll('.ytp-ad-overlay-close-button').forEach(function (b) { b.click(); });
      var sponsor = document.querySelector('.ytp-paid-content-overlay, ytm-paid-content-overlay-renderer');
      if (sponsor) sponsor.style.display = 'none';
    } catch (e) {}
  }
  setInterval(tick, 300);
})();
