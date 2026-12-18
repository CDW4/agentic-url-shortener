// Section tabs. Desktop: sections slide left and right inside #deck. Mobile: the page scrolls down.
(() => {
  const deck = document.getElementById('deck'), nav = [...document.querySelectorAll('#steps a')];
  if (!deck || !nav.length) return;
  const wide = matchMedia('(min-width: 900px) and (min-height: 600px)');
  const motion = () => matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth';
  const slides = () => [...deck.querySelectorAll('.slide')].filter(s => s.getClientRects().length);
  const tab = s => nav.find(a => a.getAttribute('href') === '#' + s.id);
  const prev = document.getElementById('d-prev'), next = document.getElementById('d-next');
  const go = s => s && s.scrollIntoView({behavior: motion(), block: 'start', inline: 'start'});
  const current = () => {
    const v = slides();
    if (wide.matches) return v[Math.min(v.length - 1, Math.round(deck.scrollLeft / Math.max(1, deck.clientWidth)))];
    let best = v[0];
    for (const s of v) if (s.getBoundingClientRect().top <= 120) best = s;
    return best;
  };
  const mark = () => {
    const c = current(), v = slides(), i = v.indexOf(c);
    nav.forEach(a => a.setAttribute('aria-current', String(tab(c) === a)));
    if (prev) prev.disabled = i <= 0;
    if (next) next.disabled = i < 0 || i >= v.length - 1;
  };
  let raf = 0;
  const later = () => { cancelAnimationFrame(raf); raf = requestAnimationFrame(mark); };
  nav.forEach(a => a.addEventListener('click', e => {
    e.preventDefault();
    if (a.getAttribute('aria-disabled') === 'true') return;
    go(document.querySelector(a.getAttribute('href')));
  }));
  document.querySelector('.brand')?.addEventListener('click', e => { e.preventDefault(); go(document.getElementById('intro')); });
  const step = d => { const v = slides(); go(v[Math.max(0, Math.min(v.length - 1, v.indexOf(current()) + d))]); };
  prev?.addEventListener('click', () => step(-1));
  next?.addEventListener('click', () => step(1));
  addEventListener('keydown', e => {
    if (!wide.matches || e.altKey || e.ctrlKey || e.metaKey || e.target.closest('input,textarea,select,[contenteditable]')) return;
    if (e.key === 'ArrowRight') { e.preventDefault(); step(1); }
    if (e.key === 'ArrowLeft') { e.preventDefault(); step(-1); }
  });
  deck.addEventListener('scroll', later, {passive: true});
  addEventListener('scroll', later, {passive: true});
  addEventListener('resize', () => { const c = current(); later(); if (wide.matches && c) c.scrollIntoView({block: 'start', inline: 'start'}); });
  // The app tabs open once the app exists; the process tab shows how many decisions are waiting.
  const tryBox = document.getElementById('try'), count = document.getElementById('dcount');
  const sync = () => {
    const locked = !tryBox || tryBox.hidden;
    nav.slice(2).forEach(a => { a.setAttribute('aria-disabled', String(locked)); a.title = locked ? 'Build your app first' : ''; });
    const n = parseInt(count?.textContent || '', 10), t = tab(document.getElementById('play-area'));
    if (t) { if (n > 0) t.dataset.badge = n; else delete t.dataset.badge; }
    later();
  };
  const mo = new MutationObserver(sync);
  if (tryBox) mo.observe(tryBox, {attributes: true, attributeFilter: ['hidden']});
  if (count) mo.observe(count, {childList: true, characterData: true, subtree: true});
  sync();
})();
