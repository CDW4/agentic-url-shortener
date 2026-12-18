{
// In-browser stand-in for the generated service: only features the run built appear.
const $ = id => document.getElementById(id);
const esc = s => String(s).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
let S = null;
const NAMES = {core_service: 'Short links', link_expiration: 'Expiring links', bot_filtering: 'Bots ignored', rate_limiting: 'Traffic limits', unique_visitors: 'Unique visitors', utm_analytics: 'Campaign tracking', security_headers: 'Security'};
function boot(r) {
  const c = new Set(r.spec.recipes);
  S = {c, links: [], now: Date.now()};
  $('t-exp').hidden = $('t-clock').hidden = !c.has('link_expiration');
  $('t-ver').textContent = 'v' + r.plan.version;
  const f = [...new Set(r.spec.recipes.map(x => Object.keys(NAMES).find(k => x === k || x.startsWith(k.split('_')[0] + '_')) || x))];
  $('t-feats').textContent = 'Built: ' + f.map(k => NAMES[k] || k.replace(/_/g, ' ')).join(' · ');
  $('t-err').textContent = '';
  $('try').hidden = false;
  const reduce = matchMedia('(prefers-reduced-motion: reduce)').matches;
  $('app-slide').scrollIntoView({behavior: reduce ? 'auto' : 'smooth', block: 'start', inline: 'start'});
  $('t-url').focus({preventScroll: true});
  draw();
}
function draw() {
  const f = S.links[0], ready = $('t-ready');
  ready.hidden = !f;
  if (f) {
    const host = f.url.replace(/^https?:\/\//, '').split('/')[0];
    ready.innerHTML = `<div class="r-head"><span class="r-ok" aria-hidden="true"><svg viewBox="0 0 24 24" width="18" height="18"><path d="M5 12.5l4.5 4.5L19 7.5" fill="none" stroke="#1a0f1f" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/></svg></span><div><b>Your short link is ready</b><span>Click it to try it. It takes you to ${esc(host)}.</span></div></div>` +
      `<div class="r-row"><a class="r-link" href="${esc(f.url)}" target="_blank" rel="noopener" data-i="0" data-a="open">go.example/${esc(f.code)}</a>` +
      `<a class="r-btn primary" href="${esc(f.url)}" target="_blank" rel="noopener" data-i="0" data-a="open">Open it</a>` +
      `<button type="button" class="r-btn" data-i="0" data-a="copy">${S.copied === f.code ? 'Copied' : 'Copy'}</button></div>` +
      `<small>Each click is counted in Your links and Analytics below.</small>`;
  }
  $('t-links').innerHTML = S.links.length ? S.links.map((l, i) => {
    const gone = l.exp && S.now >= l.exp, n = l.clicks.length;
    const extra = [];
    if (l.exp) extra.push(gone ? 'expired' : 'expires ' + new Date(l.exp).toLocaleTimeString([], {hour: '2-digit', minute: '2-digit'}));
    return `<div class="lk"><a href="${esc(l.url)}" target="_blank" rel="noopener" data-i="${i}" data-a="open">go.example/${esc(l.code)}</a>` +
      `<small>${esc(l.url)}<br>${n} click${n === 1 ? '' : 's'}${extra.length ? ' · ' + esc(extra.join(' · ')) : ''}${l.msg ? ' · ' + esc(l.msg) : ''}</small>` +
      `<div class="acts">${S.c.has('utm_analytics') ? `<a class="btn" href="${esc(l.url)}" target="_blank" rel="noopener" data-i="${i}" data-a="camp">Open from newsletter</a>` : ''}${S.c.has('bot_filtering') ? `<button data-i="${i}" data-a="bot">Open as bot</button>` : ''}<button data-i="${i}" data-a="del">Delete</button></div></div>`;
  }).join('') : '<p class="empty">No links yet. Shorten one and it shows up here.</p>';
  stats();
}
function stats() {
  const all = S.links.flatMap(l => l.clicks), k = [['Links', S.links.length], ['Clicks', all.length]];
  if (S.c.has('unique_visitors')) k.push(['Different people', new Set(all.map(x => x.v)).size]);
  if (S.c.has('utm_analytics')) k.push(['From newsletter', all.filter(x => x.camp === 'newsletter').length]);
  if (S.c.has('bot_filtering')) k.push(['Bot visits ignored', S.links.reduce((a, l) => a + (l.bots || 0), 0)]);
  $('t-kpis').innerHTML = k.map(([t, v]) => `<div><b>${v}</b><span>${t}</span></div>`).join('');
  const max = Math.max(1, ...S.links.map(l => l.clicks.length)), camp = S.c.has('utm_analytics');
  $('t-chart').innerHTML = S.links.length ? `<div class="bars">${S.links.map(l => {
    const c = l.clicks.filter(x => x.camp === 'newsletter').length, d = l.clicks.length - c;
    return `<div class="hb"><span>/${esc(l.code)}</span><div class="track" role="img" aria-label="${l.clicks.length} clicks"><i class="d" style="width:${d / max * 100}%"></i><i class="c" style="width:${c / max * 100}%"></i></div><b>${l.clicks.length}</b></div>`;
  }).join('')}</div>${camp ? '<div class="leg"><span><i style="background:var(--rose)"></i>Direct</span><span><i style="background:#8fd3ff"></i>Newsletter</span></div>' : ''}` : '<p class="empty">Clicks per link show here.</p>';
}
function visit(l, how) {
  l.msg = '';
  if (l.exp && S.now >= l.exp) { l.msg = 'link expired (410)'; return; }
  if (how === 'bot' && S.c.has('bot_filtering')) { l.bots = (l.bots || 0) + 1; l.msg = 'bot ignored, not counted'; return; }
  if (S.c.has('rate_limiting')) {
    l.hits = (l.hits || []).filter(t => Date.now() - t < 2000); l.hits.push(Date.now());
    if (l.hits.length > 8) { l.msg = 'too many clicks too fast, slowed down (429)'; return; }
  }
  l.clicks.push({v: how === 'camp' ? 'reader' : 'you', camp: how === 'camp' ? 'newsletter' : 'direct'});
  l.msg = '';
  return true;
}
$('t-form').addEventListener('submit', e => {
  e.preventDefault(); if (!S) return;
  let url = $('t-url').value.trim(); if (url && !/^https?:\/\//i.test(url)) url = 'https://' + url;
  const alias = $('t-alias').value.trim(), err = $('t-err');
  if (!/^https?:\/\/\S+\.\S+/i.test(url)) { err.textContent = 'That doesn\'t look like a web link.'; return; }
  if (alias && !/^[A-Za-z0-9-]{3,32}$/.test(alias)) { err.textContent = 'Custom endings use 3 to 32 letters, numbers or dashes.'; return; }
  if (alias && S.links.some(l => l.code === alias)) { err.textContent = `go.example/${alias} is taken. Try another.`; return; }
  const abc = 'abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  const code = alias || Array.from(crypto.getRandomValues(new Uint8Array(7)), b => abc[b % abc.length]).join('');
  const ttl = +$('t-exp').value;
  S.links.unshift({code, url, clicks: [], exp: ttl ? S.now + ttl * 1000 : null});
  err.textContent = ''; $('t-url').value = ''; $('t-alias').value = '';
  draw();
});
function act(e) {
  const b = e.target.closest('[data-a]'); if (!b) return;
  const l = S.links[+b.dataset.i], a = b.dataset.a;
  if (a === 'copy') {
    navigator.clipboard?.writeText('https://go.example/' + l.code).then(() => { S.copied = l.code; draw(); }, () => {});
    return;
  }
  if (a === 'del') S.links.splice(+b.dataset.i, 1); else if (visit(l, a) !== true || b.tagName !== 'A') e.preventDefault();
  draw();
}
$('t-links').addEventListener('click', act);
$('t-ready').addEventListener('click', act);
$('t-clock').addEventListener('click', () => { if (S) { S.now += 3600e3; draw(); } });
window.SVC = {boot};
}
