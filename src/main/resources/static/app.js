{
// Web client for the Java orchestrator. Every decision is made by the Spring Boot engine;
// this script only shows its state and sends the person's answers and approvals.
const $ = id => document.getElementById(id);
const esc = s => String(s).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const NAMES = {requirements:'requirements', codebase_analysis:'code analysis', risk_assessment:'risk', design:'design', integrate:'integrate', tests:'tests', security_scan:'security scan', api_contract:'API contract', docs:'docs', release_readiness:'release'};
const nm = id => NAMES[id] || id.replace('impl:', '').replace(/_/g, ' ');

const PQ = {
  traffic: ['What should "handle more traffic" mean?', {rate_limiting: 'Stop any one user from flooding it', horizontal_scale: 'Run more servers (bigger job, not in this release)'}],
  analytics: ['Which numbers do you want first?', {unique_visitors: 'How many different people clicked', utm_campaigns: 'Which campaign each click came from'}],
  security: ['Anything extra for security?', {security_headers: 'Yes, add standard browser protections', baseline_only: "No, what's there is fine"}],
};
const PR = {core_scaffold: 'Set up the project', core_domain: 'Add the rules for links and short codes', core_storage: 'Create the database', core_api: 'Add the web API and access keys',
  link_expiration: 'Let links expire', bot_filtering: 'Stop bots counting as clicks', rate_limiting: 'Limit how fast one user can send requests',
  unique_visitors: 'Count different people', utm_analytics: 'Track which campaign a click came from', security_headers: 'Add browser protections'};
const PW = {'Database schema migration (Flyway)': 'changes the database', 'Authentication or credential configuration change': 'changes who can access the app',
  'Build or dependency change (supply chain)': 'adds outside software libraries', 'High-impact change (schema, public API or core behaviour)': 'changes how the app works for users'};
const why = rs => [...new Set(rs.map(r => PW[r]).filter(Boolean))].join(', and ');
const qText = q => PQ[q.id]?.[0] || q.q;
const oText = (q, o) => PQ[q.id]?.[1][o.id] || o.label;

// ---------- talking to the Java engine (Spring Boot REST API) ----------
const reasons = n => (R && R.waiting[n.id]) || [];
const EXAMPLES = [
  ['Basic', 'Build a URL shortener: paste a long link, get a short one, with an optional custom ending and click counts.', []],
  ['Busy and secure', 'Build a URL shortener that can handle lots of traffic, has better analytics, and is secure.', []],
  ['Expiring links', 'Build a URL shortener where links can expire, and link preview bots don\'t count as clicks.', []],
  ['Something breaks', 'Build a URL shortener where links can expire.', ['bad_change', 'transient', 'unavailable']],
];
let R = null, faults = [], timer = null, booted = false;
const ME = 'you';

async function api(path, body) {
  const res = await fetch('/api/runs' + path, body ? {method: 'POST', headers: {'Content-Type': 'application/json'}, body: JSON.stringify(body)} : {});
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data.error || res.statusText);
  return data;
}

function show(v) {
  R = v;
  render();
  if (R.status === 'done' && !booted) { booted = true; window.SVC?.boot(R); }
  clearTimeout(timer);
  if (R.status === 'running') timer = setTimeout(poll, 700);
}

async function poll() {
  try { show(await api('/' + R.id)); } catch (e) { $('say').textContent = e.message; timer = setTimeout(poll, 2000); }
}

async function start() {
  const text = $('req').value.trim();
  if (!text) { $('pstatus').textContent = 'Type a requirement first.'; return; }
  const tr = document.getElementById('try'); if (tr) tr.hidden = true;
  booted = false; clearTimeout(timer);
  $('go').disabled = true;
  if (R && R.status === 'running') { try { await api('/' + R.id + '/stop', {by: ME}); } catch (e) { /* already finished */ } }
  try { show(await api('', {text, mode: 'greenfield', faults})); }
  catch (e) { $('pstatus').textContent = e.message; $('pstatus').className = 'pill bad'; }
  finally { $('go').disabled = false; faults = []; }
  document.getElementById('play-area').scrollIntoView({behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth', block: 'start', inline: 'start'});
}

async function send(path, body) {
  try { show(await api('/' + R.id + path, body)); } catch (e) { $('say').textContent = e.message; }
}
const answer = (qid, option) => send('/answers', {question: qid, option, by: ME});
const decide = (node, approve) => send('/approvals/' + encodeURIComponent(node), {approve, by: ME});
const resume = () => send('/resume', {by: ME});
const stopRun = () => send('/stop', {by: ME});

// ---------- rendering ----------
function layout(order, nodes) {
  const d = {};
  const depth = v => d[v] ?? (d[v] = Math.max(0, ...nodes[v].deps.map(x => depth(x) + 1)));
  order.forEach(depth);
  const cols = [];
  for (const v of order) (cols[d[v]] ||= []).push(v);
  const W = 118, H = 48, CX = 138, GY = 62, TOP = 30, tall = Math.max(...cols.map(c => c.length)), ht = tall * GY + TOP, pos = {};
  cols.forEach((c, i) => c.forEach((v, j) => pos[v] = {x: 10 + i * CX, y: ht / 2 + (j - (c.length - 1) / 2) * GY - H / 2 + 4}));
  return {pos, W, H, w: cols.length * CX - 10, h: ht + 8};
}

// Drop an edge a->b when b already reaches a through another dependency.
function edges(order, nodes) {
  const reach = (from, to, seen = new Set()) => from === to || (!seen.has(from) && (seen.add(from), nodes[from].deps.some(x => reach(x, to, seen))));
  const out = [];
  for (const b of order) for (const a of nodes[b].deps) if (!nodes[b].deps.some(c => c !== a && reach(c, a))) out.push([a, b]);
  return out;
}

const STY = {
  idle: {f: 'none', s: '#8f7aa8', d: '', t: '#c9bdd6'},
  ok: {f: '#4a3558', s: '#8f7aa8', d: '', t: '#fff'},
  run: {f: 'rgba(255,143,163,.18)', s: '#ff8fa3', d: '', t: '#fff'},
  wait: {f: 'rgba(255,255,255,.08)', s: '#fff', d: '5 4', t: '#fff'},
  fail: {f: 'rgba(255,107,107,.2)', s: '#ff6b6b', d: '', t: '#fff'},
  stale: {f: 'none', s: '#8f7aa8', d: '4 4', t: '#c9bdd6', o: .75},
};

const mmss = t => `${Math.floor(t / 60)}:${String(t % 60).padStart(2, '0')}`;
function drawGraph() {
  const svg = $('psvg');
  if (!R) { svg.setAttribute('viewBox', '0 0 600 60'); svg.innerHTML = '<text x="300" y="34" text-anchor="middle" font-size="14" fill="#c9bdd6">Graph appears here.</text>'; svg.style.minWidth = ''; return; }
  const L = layout(R.order, R.nodes);
  svg.setAttribute('viewBox', `0 0 ${L.w} ${L.h}`);
  svg.style.width = '100%'; svg.style.minWidth = Math.round(L.w * .74) + 'px';
  let out = '<defs><marker id="par" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto"><path d="M0,0L10,5L0,10z" fill="#8f7aa8"/></marker></defs>';
  for (const [a, b] of edges(R.order, R.nodes)) {
    const p = L.pos[a], q = L.pos[b], x1 = p.x + L.W, y1 = p.y + L.H / 2, x2 = q.x - 3, y2 = q.y + L.H / 2, m = (x1 + x2) / 2;
    out += `<path d="M${x1},${y1}C${m},${y1} ${m},${y2} ${x2},${y2}" fill="none" stroke="#8f7aa8" stroke-opacity=".55" stroke-width="1.5" marker-end="url(#par)"/>`;
  }
  for (const v of R.order) {
    const n = R.nodes[v], S = STY[n.st], p = L.pos[v], cx = p.x + L.W / 2, lab = n.st === 'run' && n.secs >= 2 ? mmss(n.secs) : n.lab;
    out += `<g class="n-${n.st}" opacity="${S.o || 1}"><title>${esc(nm(v) + (lab ? ': ' + lab : ''))}</title>` +
      `<rect x="${p.x}" y="${p.y}" width="${L.W}" height="${L.H}" rx="10" fill="${S.f}" stroke="${v.startsWith('impl:') && (n.st === 'idle' || n.st === 'ok') ? '#8fd3ff' : S.s}" stroke-width="${n.st === 'run' || n.st === 'fail' ? 2.5 : 1.5}" stroke-dasharray="${S.d}"/>` +
      `<text x="${cx}" y="${p.y + (lab ? 20 : 29)}" text-anchor="middle" font-size="13" font-weight="600" fill="${S.t}">${esc(nm(v))}</text>` +
      (lab ? `<text x="${cx}" y="${p.y + 37}" text-anchor="middle" font-size="11.5" fill="${n.st === 'fail' ? '#ff9b9b' : n.st === 'run' ? '#ff8fa3' : '#c9bdd6'}">${esc(lab)}</text>` : '') + '</g>';
  }
  svg.innerHTML = out;
  const box = svg.parentElement, sc = svg.clientWidth / L.w;
  const xs = R.order.filter(v => /^(run|wait|fail)$/.test(R.nodes[v].st)).map(v => L.pos[v].x);
  if (xs.length && box.scrollWidth > box.clientWidth + 4) {
    const x = (Math.min(...xs) + Math.max(...xs) + L.W) / 2 * sc;
    box.scrollTo({left: Math.max(0, x - box.clientWidth / 2), behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth'});
  }
}

function todo() {
  if (!R) return '';
  let h = '';
  if (R.status === 'running' && R.nodes.requirements.st === 'wait' && R.needs) {
    for (const q of R.needs) {
      const a = R.answers[q.id];
      h += `<div class="card"><h3>${esc(qText(q))}</h3><div class="opts">` +
        q.options.map(o => `<button data-q="${esc(q.id)}" data-v="${esc(o.id)}" aria-pressed="${a?.option === o.id}">${esc(oText(q, o))}</button>`).join('') +
        `</div>${R.err?.['q:' + q.id] ? `<div class="err">${esc(R.err['q:' + q.id])}</div>` : ''}</div>`;
    }
  }
  for (const id of R.order) {
    const n = R.nodes[id];
    if (n.st !== 'wait' || id === 'requirements' || R.status !== 'running') continue;
    const rel = id === 'release_readiness', m = R.metrics, inc = m.retries + m.fallbacks + m.rollbacks.automatic;
    const title = rel ? `Release version ${esc(R.plan.version)}?` : esc(PR[id.slice(5)] || nm(id)) + '?';
    const text = rel ? `All checks passed${inc ? `, after fixing ${inc} problem${inc > 1 ? 's' : ''} on its own` : ''}.` : `This step ${esc(why(reasons(n)))}. Go ahead?`;
    h += `<div class="card"><h3>${title}</h3><p>${text}</p><div class="opts"><button class="primary" data-ok="${esc(id)}">${rel ? 'Approve release' : 'Approve'}</button><button data-no="${esc(id)}">${rel ? 'Reject release' : 'Reject'}</button></div>${R.err?.['a:' + id] ? `<div class="err">${esc(R.err['a:' + id])}</div>` : ''}</div>`;
  }
  if (R.status === 'failed') {
    const rej = R.order.find(id => R.nodes[id].st === 'fail' && R.nodes[id].lab === 'rejected');
    const what = rej === 'release_readiness' ? `the v${esc(R.plan.version)} release` : rej ? esc(PR[rej.slice(5)] || nm(rej)) : '';
    const mine = !rej && /^Stopped by/.test(R.msg || '');
    const head = rej ? `You rejected: ${what}` : mine ? 'You stopped the process' : 'Paused safely: a check did not pass';
    const tech = rej || mine ? '' : `<details class="tech"><summary>Technical details</summary><p>${esc(R.msg)}</p></details>`;
    h += `<div class="card stopped"><h3>${head}</h3><p>Nothing was released and the code is back at the last checkpoint. Continue from this step (your earlier approvals still count), or start over with the same request.</p>${tech}<div class="opts"><button class="primary" data-resume="1">Continue from this step</button><button data-restart="1">Start over</button></div></div>`;
  }
  return h;
}

let lastTodo = '';
function render() {
  drawGraph();
  const td = todo(); if (td !== lastTodo) { $('todo').innerHTML = td; lastTodo = td; }
  const st = $('pstatus'), waiting = R ? Object.values(R.nodes).filter(n => n.st === 'wait').length : 0;
  const [txt, cls] = !R ? ['Not started', ''] : R.status === 'done' ? [`Done · v${R.plan.version}`, 'good'] : R.status === 'failed' ? ['Paused', 'bad'] : waiting ? ['Needs you', 'wait'] : ['Running', 'run'];
  st.textContent = txt; st.className = 'pill ' + cls;
  const sb = document.getElementById('pstop'); if (sb) sb.hidden = !(R && R.status === 'running');
  const items = $('todo').children.length;
  $('dcount').textContent = R && R.status === 'running' && waiting ? `${waiting} waiting` : '';
  document.querySelector('.decide').classList.toggle('active', !!items);
  $('todo-empty').hidden = !!items;
  $('todo-empty').textContent = !R ? 'Questions and approvals appear here when the process needs a person.' : R.status === 'done' ? 'All decisions made. Your app is ready: open Try your app.' : 'Nothing needs you right now. The agents are working.';
  const busy = R && R.status === 'running' ? R.order.filter(id => R.nodes[id].st === 'run' && R.nodes[id].secs >= 3) : [];
  const now = busy.map(id => `${nm(id)} ${mmss(R.nodes[id].secs)}${R.nodes[id].detail ? ': ' + R.nodes[id].detail : ''}`).join(' · ');
  $('say').textContent = (now ? `Working on ${now}. ` : '') + (R && R.say ? R.say : '');

}


// ---------- wiring ----------
$('chips').innerHTML = EXAMPLES.map((e, i) => `<button type="button" data-ex="${i}" aria-pressed="false">${esc(e[0])}</button>`).join('');
$('chips').addEventListener('click', e => {
  const b = e.target.closest('button'); if (!b) return;
  const ex = EXAMPLES[+b.dataset.ex];
  [...$('chips').children].forEach(x => x.setAttribute('aria-pressed', x === b));
  $('req').value = ex[1]; faults = ex[2];
});
$('req').addEventListener('input', () => { faults = []; });
$('req').addEventListener('input', () => [...$('chips').children].forEach(x => x.setAttribute('aria-pressed', false)));
$('form').addEventListener('submit', e => { e.preventDefault(); start(); });
$('todo').addEventListener('click', e => {
  const b = e.target.closest('button'); if (!b || !R) return;
  if (b.dataset.q) answer(b.dataset.q, b.dataset.v);
  else if (b.dataset.ok) decide(b.dataset.ok, true);
  else if (b.dataset.no) decide(b.dataset.no, false);
  else if (b.dataset.resume) resume();
  else if (b.dataset.restart) start();
});
const sbtn = document.getElementById('pstop'); if (sbtn) sbtn.addEventListener('click', () => R && stopRun());
render();
}
