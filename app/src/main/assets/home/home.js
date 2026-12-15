(function () {
  'use strict';
  var state = null, arranging = false;
  var $ = function (id) { return document.getElementById(id); };
  function call(action, payload) { try { NovaBridge.home(action, payload == null ? '' : String(payload)); } catch (e) {} }
  function esc(s) { return String(s).replace(/[&<>"]/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]; }); }
  function host(u) { try { return new URL(u).hostname.replace(/^www\./, ''); } catch (e) { return u; } }
  function fmtDate(ms) { var d = new Date(ms); var p = function (n) { return (n < 10 ? '0' : '') + n; }; return p(d.getDate()) + '/' + p(d.getMonth() + 1) + '/' + d.getFullYear() + ' ' + p(d.getHours()) + ':' + p(d.getMinutes()); }

  var folder = '';
  function clock() {
    var now = new Date();
    $('clock').textContent = now.toLocaleTimeString('vi-VN',{hour:'2-digit',minute:'2-digit'});
    $('date').textContent = now.toLocaleDateString('vi-VN',{weekday:'long',day:'numeric',month:'long'});
  }
  clock(); setInterval(clock,15000);
  function button(box,label,fn) {
    var b=document.createElement('button'); b.textContent=label; b.onclick=fn; box.appendChild(b); return b;
  }
  document.querySelectorAll('[data-action]').forEach(function(b){ b.onclick=function(){call(b.dataset.action);} });
  $('signature').onclick=function(){call('signature');};
  function render(json) {
    state = typeof json === 'string' ? JSON.parse(json) : json;
    var s = state.strings;
    document.documentElement.classList.toggle('dark',state.dark);
    $('signature').textContent=state.signature || 'Chữ ký';
    if(state.folders.indexOf(folder)<0) folder='';
    $('collections').innerHTML='';
    $('shelf').classList.toggle('hidden',!state.collections.length);
    state.collections.forEach(function(c){
      button($('collections'),(c.folder || 'Chưa phân loại')+'  ·  '+c.count,function(){call('collection',c.folder);});
    });
    document.documentElement.style.setProperty('--primary', state.accent || '#106951');
    if (state.wallpaper) { document.body.classList.add('wall'); document.body.style.backgroundImage = 'url("' + state.wallpaper + '")'; }
    else { document.body.classList.remove('wall'); document.body.style.backgroundImage = ''; }
    $('ver').textContent = 'v' + state.version;
    $('subtitle').textContent = s.subtitle;
    $('q').placeholder = s.search;
    $('scTitle').textContent = s.shortcuts;
    $('notesTitle').textContent = s.notes;
    $('pairsTitle').textContent = s.pairs;
    $('arrange').textContent = arranging ? s.done : s.arrange;
    $('addNote').textContent = s.addNote;
    renderGrid(); renderPairs(); renderNotes(); renderCollapse();
  }

  function renderGrid() {
    var g = $('grid'); g.innerHTML = '';
    g.classList.toggle('arranging', arranging);
    var strip=$('folders'); strip.innerHTML='';
    if(state.folders.length && !arranging){
      [''].concat(state.folders).forEach(function(f){
        var b=button(strip,f || 'Trang chính',function(){folder=f;renderGrid();});
        b.classList.toggle('chosen',folder===f);
      });
      if(folder) button(strip,'Xóa thư mục',function(){call('deleteFolder',folder);});
    }
    state.shortcuts.forEach(function (sc) {
      if(!arranging && (sc.folder || '')!==folder)return;
      var t = document.createElement('div'); t.className = 'tile'; t.dataset.id = sc.id; t.draggable = arranging;
      var h = host(sc.url);
      t.innerHTML = '<div class="ic">' + esc((sc.title || h).charAt(0).toUpperCase()) +
        '</div><div class="t">' + esc(sc.title || h) + '</div>';
      bindTile(t, sc);
      g.appendChild(t);
    });
    var add = document.createElement('div'); add.className = 'tile add';
    add.innerHTML = '<div class="ic">+</div><div class="t">' + esc("Thêm") + '</div>';
    add.onclick = function () { call('addShortcut',folder); };
    g.appendChild(add);
  }

  function bindTile(t, sc) {
    var timer = null, long = false, sx = 0, sy = 0;
    t.addEventListener('touchstart', function (e) {
      if (arranging) return startDrag(e, t);
      long = false; sx = e.touches[0].clientX; sy = e.touches[0].clientY;
      timer = setTimeout(function () { long = true; showMenu(e.touches[0], [
        [state.strings.edit, function () { call('editShortcut', sc.id); }],
        [state.strings.arrange, function () { setArrange(true); }],
        [state.strings.delete, function () { call('deleteShortcut', sc.id); }]
      ]); }, 480);
    }, { passive: true });
    t.addEventListener('touchmove', function (e) {
      if (Math.abs(e.touches[0].clientX - sx) > 10 || Math.abs(e.touches[0].clientY - sy) > 10) clearTimeout(timer);
    }, { passive: true });
    t.addEventListener('touchend', function () { clearTimeout(timer); });
    t.addEventListener('click', function () { if (!long && !arranging) call('open', sc.url); });
    t.addEventListener('contextmenu', function (e) { e.preventDefault(); });
  }

  var dragEl = null;
  function startDrag(e, t) {
    dragEl = t; t.classList.add('drag');
    var move = function (ev) {
      var p = ev.touches[0]; var over = document.elementFromPoint(p.clientX, p.clientY);
      over = over && over.closest('.tile:not(.add)');
      if (over && over !== dragEl) {
        var g = $('grid'); var kids = Array.prototype.slice.call(g.children);
        if (kids.indexOf(over) > kids.indexOf(dragEl)) g.insertBefore(dragEl, over.nextSibling); else g.insertBefore(dragEl, over);
      }
      ev.preventDefault();
    };
    var end = function () {
      dragEl.classList.remove('drag'); dragEl = null;
      document.removeEventListener('touchmove', move); document.removeEventListener('touchend', end);
    };
    document.addEventListener('touchmove', move, { passive: false });
    document.addEventListener('touchend', end);
  }

  function setArrange(on) {
    if (!on && arranging) {
      var ids = Array.prototype.map.call(document.querySelectorAll('#grid .tile:not(.add)'), function (t) { return Number(t.dataset.id); });
      var map = {}; state.shortcuts.forEach(function (s) { map[s.id] = s; });
      state.shortcuts = ids.map(function (id) { return map[id]; });
      call('reorder', JSON.stringify(ids));
    }
    arranging = on; $('arrange').textContent = on ? state.strings.done : state.strings.arrange; renderGrid();
  }

  function renderPairs() {
    var box = $('pairs'); box.innerHTML = '';
    $('pairsSec').classList.toggle('hidden', !state.pairs.length);
    state.pairs.forEach(function (p) {
      var d = document.createElement('div'); d.className = 'pair';
      d.innerHTML = '<span class="pt">' + esc(p.title) + '</span><button class="x">Xóa</button>';
      d.onclick = function (e) { if (e.target.classList.contains('x')) call('deletePair', p.id); else call('openPair', p.id); };
      box.appendChild(d);
    });
  }

  function renderNotes() {
    var box = $('notes'); box.innerHTML = '';
    if(!state.notes.length)button(box,'Ghi lại ý tưởng đầu tiên',function(){call('addNote');});
    state.notes.forEach(function (n) {
      var d = document.createElement('div'); d.className = 'note';
      d.innerHTML = esc(n.text) + '<span class="d">' + fmtDate(n.time) + '</span>';
      var timer = null, long = false;
      d.addEventListener('touchstart', function (e) { long = false; timer = setTimeout(function () { long = true; showMenu(e.touches[0], [
        [state.strings.edit, function () { call('editNote', n.id); }],
        [state.strings.delete, function () { call('deleteNote', n.id); }]
      ]); }, 480); }, { passive: true });
      d.addEventListener('touchend', function () { clearTimeout(timer); });
      d.addEventListener('touchmove', function () { clearTimeout(timer); }, { passive: true });
      d.addEventListener('click', function () { if (!long) call('editNote', n.id); });
      box.appendChild(d);
    });
  }

  function renderCollapse() {
    var b = $('bubbles'); b.innerHTML = '';
    $('grid').classList.toggle('collapsed', state.collapsedShortcuts);
    $('arrange').classList.toggle('hidden', state.collapsedShortcuts);
    $('sc').classList.toggle('hidden', state.collapsedShortcuts);
    $('notesSec').classList.toggle('hidden', state.collapsedNotes);
    if (state.collapsedShortcuts) addBubble(state.strings.shortcuts, 'shortcuts');
    if (state.collapsedNotes) addBubble(state.strings.notes, 'notes');
  }

  function addBubble(icon, section) {
    var btn = document.createElement('button'); btn.className = 'bubble'; btn.textContent = icon;
    btn.onclick = function () { toggle(section); };
    $('bubbles').appendChild(btn);
  }

  function toggle(section) {
    var key = section === 'shortcuts' ? 'collapsedShortcuts' : 'collapsedNotes';
    state[key] = !state[key];
    call('collapse', JSON.stringify({ section: section, value: state[key] }));
    renderCollapse();
  }

  function showMenu(point, items) {
    var m = $('menu'); m.innerHTML = '';
    items.forEach(function (it) {
      var b = document.createElement('button'); b.textContent = it[0];
      b.onclick = function () { hideMenu(); it[1](); }; m.appendChild(b);
    });
    m.classList.remove('hidden');
    var x = Math.min(point.clientX, window.innerWidth - 180), y = Math.min(point.clientY, window.innerHeight - items.length * 48 - 10);
    m.style.left = Math.max(8, x) + 'px'; m.style.top = Math.max(8, y) + 'px';
  }
  function hideMenu() { $('menu').classList.add('hidden'); }
  document.addEventListener('click', function (e) { if (!e.target.closest('.menu')) hideMenu(); }, true);

  document.querySelectorAll('[data-toggle]').forEach(function (b) { b.onclick = function () { toggle(b.dataset.toggle); }; });
  $('arrange').onclick = function () { setArrange(!arranging); };
  $('addNote').onclick = function () { call('addNote'); };
  $('search').onsubmit = function (e) { e.preventDefault(); var v = $('q').value.trim(); if (v) call('search', v); };

  window.nova = { render: render };
  call('ready');
})();
