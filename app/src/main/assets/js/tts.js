(function (idx) {
  var marks = document.querySelectorAll('.__nova_tts');
  marks.forEach(function (m) { m.classList.remove('__nova_tts'); });
  if (idx < 0) return;
  if (!document.getElementById('__nova_tts_style')) {
    var s = document.createElement('style'); s.id = '__nova_tts_style';
    s.textContent = '.__nova_tts{background:rgba(255,214,10,.45)!important;border-radius:4px}';
    document.documentElement.appendChild(s);
  }
  var blocks = window.__novaTtsBlocks;
  if (!blocks) {
    blocks = [];
    document.querySelectorAll('h1,h2,h3,p,li,blockquote').forEach(function (el) {
      if ((el.innerText || '').trim().length > 20 && el.offsetHeight > 0) blocks.push(el);
    });
    window.__novaTtsBlocks = blocks;
  }
  var el = blocks[idx];
  if (el) { el.classList.add('__nova_tts'); el.scrollIntoView({ behavior: 'smooth', block: 'center' }); }
})
