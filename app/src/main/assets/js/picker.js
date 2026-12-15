(function () {
  if (window.__novaPicker) { window.__novaPicker.close(); }
  var st = document.createElement('style');
  st.id = '__nova_picker_style';
  st.textContent = '.__nova_hl{outline:3px solid #ff3b30!important;outline-offset:-3px!important;background:rgba(255,59,48,.18)!important}' +
    '#__nova_bar{position:fixed;left:8px;right:8px;bottom:12px;z-index:2147483647;background:#fff;color:#111;border-radius:16px;box-shadow:0 8px 30px rgba(0,0,0,.35);font:14px system-ui,sans-serif;padding:10px}' +
    '#__nova_bar .sel{font:12px monospace;color:#2B6BEA;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;margin-bottom:8px}' +
    '#__nova_bar .row{display:grid;grid-template-columns:repeat(3,1fr);gap:6px}' +
    '#__nova_bar button{border:0;border-radius:10px;padding:10px 4px;background:#eef2f8;color:#111;font:600 14px system-ui}' +
    '#__nova_bar button.p{background:#2B6BEA;color:#fff}' +
    '#__nova_bar .cnt{font-size:12px;color:#666;margin:6px 2px 0}';
  document.documentElement.appendChild(st);
  var bar = document.createElement('div'); bar.id = '__nova_bar';
  bar.innerHTML = '<div class="sel">' + (window.__novaPickerHint || 'Tap an element') + '</div>' +
    '<div class="row"><button data-a="up">↑</button><button data-a="down">↓</button><button data-a="try">○</button>' +
    '<button data-a="add">+</button><button data-a="undo">↶</button><button data-a="done" class="p">✓</button></div><div class="cnt"></div>';
  document.documentElement.appendChild(bar);
  var labels = window.__novaPickerLabels || {};
  bar.querySelectorAll('button').forEach(function (b) { if (labels[b.dataset.a]) b.textContent = labels[b.dataset.a]; });
  var current = null, hidden = [], picked = [];
  function shortId(id) {
    var m = id.match(/^([A-Za-z_-]*?[A-Za-z])[-_]?[0-9a-f]{4,}$/i) || id.match(/^(.*?)[0-9]{3,}.*$/);
    if (m && m[1] && m[1].length >= 2) return '[id^="' + m[1] + '"]';
    return '#' + CSS.escape(id);
  }
  function selectorFor(el) {
    if (!el || el === document.body) return 'body';
    if (el.id) return el.tagName.toLowerCase() + shortId(el.id);
    var cls = Array.prototype.filter.call(el.classList, function (c) { return c.indexOf('__nova') !== 0 && !/[0-9]{3,}/.test(c); }).slice(0, 3);
    var base = el.tagName.toLowerCase() + cls.map(function (c) { return '.' + CSS.escape(c); }).join('');
    if (cls.length === 0 && el.parentElement) {
      var idx = Array.prototype.indexOf.call(el.parentElement.children, el) + 1;
      return selectorFor(el.parentElement) + ' > ' + base + ':nth-child(' + idx + ')';
    }
    return base;
  }
  function highlight(el) {
    if (current) current.classList.remove('__nova_hl');
    current = el;
    if (el) { el.classList.add('__nova_hl'); bar.querySelector('.sel').textContent = selectorFor(el); }
  }
  function onTap(e) {
    if (bar.contains(e.target)) return;
    e.preventDefault(); e.stopPropagation();
    highlight(e.target);
  }
  function onBar(e) {
    var a = e.target.dataset && e.target.dataset.a; if (!a) return;
    e.preventDefault(); e.stopPropagation();
    if (a === 'up' && current && current.parentElement && current.parentElement !== document.documentElement) highlight(current.parentElement);
    else if (a === 'down' && current && current.firstElementChild) highlight(current.firstElementChild);
    else if (a === 'try' && current) { current.classList.remove('__nova_hl'); current.style.setProperty('display', 'none', 'important'); hidden.push(current); current = null; }
    else if (a === 'add' && current) { var s = selectorFor(current); picked.push(s); current.classList.remove('__nova_hl'); current.style.setProperty('display', 'none', 'important'); hidden.push(current); current = null; bar.querySelector('.cnt').textContent = picked.length + ' ✓'; }
    else if (a === 'undo') { var h = hidden.pop(); if (h) { h.style.removeProperty('display'); picked.pop(); bar.querySelector('.cnt').textContent = picked.length ? picked.length + ' ✓' : ''; } }
    else if (a === 'done') {
      if (current && picked.length === 0) picked.push(selectorFor(current));
      NovaBridge.onPicked(location.hostname, JSON.stringify(picked));
      api.close();
    }
  }
  document.addEventListener('click', onTap, true);
  bar.addEventListener('click', onBar, true);
  var api = {
    close: function () {
      document.removeEventListener('click', onTap, true);
      if (current) current.classList.remove('__nova_hl');
      bar.remove(); st.remove(); window.__novaPicker = null;
    }
  };
  window.__novaPicker = api;
})();
