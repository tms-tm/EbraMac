'use strict';
/* PenReturn staff pages (spec 4.3-4.6; routes in docs/STAFF_API.md). Holds no business logic: Java checks
   every value and permission, and this file shows what it answers.
   The token lives only in the variable below. Nothing here asks the server for anything on a timer. */

const IDLE_MS = 5 * 60000, WARN_MS = 4 * 60000;
let token = null, staff = null, demo = false;
let sid = 0;        // bumped on login and logout so late replies are ignored
let view = 0;       // bumped on every screen change
let lastActive = 0, lastRequest = 0, idleDialog = null, lastSearch = null;

/* ---------- words for the codes Java sends ---------- */
const REASON = { SIDE_EFFECTS: 'Side effects', DOSE_CHANGE: 'Dose change', EXPIRED: 'Expired', NO_LONGER_NEEDED: 'No longer needed', OTHER: 'Other' };
const CONDITION = { EMPTY: 'Empty', PARTIAL: 'Partly used', UNOPENED: 'Unopened' };
const TYPE = { SHARPS: 'Sharps', PENBODY: 'Pen body' };
const STATUS = { ACTIVE: 'Active', SEALED: 'Sealed', COLLECTED: 'Collected', INACTIVE: 'Inactive' };
const ROLE = { PHARMACIST: 'Pharmacist', MANAGER: 'Manager', ADMIN: 'Administrator' };
const LEVEL = { OK: 'OK', NEARLY_FULL: 'Nearly full', FULL: 'Full' };
const CHECKS = {
  needlesRemoved: 'Needles removed from the pens',
  needlesInSharps: 'Needles in the rigid sharps container',
  penBodiesBagged: 'Pen bodies bagged and dry',
  wholePenInSharps: 'Whole pen, needle attached, placed in the rigid sharps container',
  visualInspection: 'Pharmacist visual inspection done'
};
const word = (map, v) => map[v] || v || '';
const yesNo = v => v ? 'Yes' : 'No';

/* ---------- DOM helpers (text nodes only, never innerHTML) ---------- */
function h(tag, attrs, ...kids) {
  const el = document.createElement(tag);
  for (const k in attrs || {}) {
    const v = attrs[k];
    if (v === false || v == null) continue;
    if (k.startsWith('on')) el.addEventListener(k.slice(2), v);
    else if (k === 'class') el.className = v;
    else if (k === 'value') el.value = v;
    else el.setAttribute(k, v === true ? '' : v);
  }
  for (const kid of kids.flat(Infinity)) if (kid != null && kid !== false) el.append(kid.nodeType ? kid : document.createTextNode(String(kid)));
  return el;
}
const button = (label, onclick, cls, extra) => h('button', Object.assign({ type: 'button', class: 'btn' + (cls ? ' ' + cls : ''), onclick }, extra), label);
let ids = 0;
function field(label, control, hint) {
  control.id = control.id || 'f' + (++ids);
  const note = hint ? h('span', { id: control.id + 'h' }, hint) : null;
  if (note) control.setAttribute('aria-describedby', note.id);
  return h('div', { class: 'field' }, h('label', { for: control.id }, label), control, note);
}
const input = (type, attrs) => h('input', Object.assign({ type, autocomplete: 'off' }, attrs));
const select = (options, value, attrs) => {
  const s = h('select', attrs, options.map(([v, label]) => h('option', { value: v }, label)));
  s.value = value;
  return s;
};
const option = (type, label, attrs) => h('label', { class: 'opt' }, input(type, attrs), h('span', null, label));
function radios(legend, options, value, onpick) {
  const name = 'r' + (++ids);
  return h('fieldset', null, h('legend', null, legend), h('div', { class: 'options' },
    options.map(([v, label]) => option('radio', label, { name, value: v, checked: v === value, onchange: () => onpick(v) }))));
}
const form = (onsubmit, ...kids) => h('form', { novalidate: true, onsubmit: e => { e.preventDefault(); onsubmit(e.submitter || e.target.querySelector('[type=submit]')); } }, kids);
const submit = (label, cls) => h('button', { type: 'submit', class: 'btn ' + (cls == null ? 'primary' : cls) }, label);

/* A table that turns into stacked cards on narrow screens. rows: arrays of cell contents. */
function table(caption, heads, rows) {
  return h('table', { class: 'stack-narrow' }, caption ? h('caption', null, caption) : null,
    h('thead', null, h('tr', null, heads.map(x => h('th', { scope: 'col' }, x)))),
    h('tbody', null, rows.map(r => h('tr', null, r.map((c, i) => h('td', { 'data-label': heads[i] }, h('div', null, c)))))));
}
const defs = pairs => h('dl', { class: 'defs' }, pairs.map(([k, v]) => [h('dt', null, k), h('dd', null, v)]));

const ICONS = { OK: 'M5 12.5l4.5 4.5L19 7.5', NEARLY_FULL: 'M12 3.5L22 20.5H2zM12 10v4.5M12 17.3v.2', FULL: 'M8 2.5h8L21.5 8v8L16 21.5H8L2.5 16V8zM7 12h10' };
function level(code) {
  const NS = 'http://www.w3.org/2000/svg';
  const s = document.createElementNS(NS, 'svg'), p = document.createElementNS(NS, 'path');
  for (const [k, v] of [['viewBox', '0 0 24 24'], ['width', '24'], ['height', '24'], ['aria-hidden', 'true']]) s.setAttribute(k, v);
  for (const [k, v] of [['d', ICONS[code] || ''], ['fill', 'none'], ['stroke', 'currentColor'], ['stroke-width', '2.5'], ['stroke-linecap', 'round'], ['stroke-linejoin', 'round']]) p.setAttribute(k, v);
  s.append(p);
  return h('span', { class: 'level ' + code }, s, word(LEVEL, code));
}
function gauges(list, action) {
  if (!list.length) return h('p', null, 'No active containers.');
  return h('ul', { class: 'bins' }, list.map(c => {
    const fill = h('span');
    fill.style.width = Math.max(0, Math.min(100, c.percent)) + '%';
    return h('li', { class: 'bin ' + c.warning },
      h('h3', null, word(TYPE, c.type) + ' ' + c.id),
      h('p', null, c.count + ' of ' + c.capacity + ' items (' + c.percent + '%)'),
      h('div', { class: 'meter', 'aria-hidden': 'true' }, fill),
      level(c.warning), action ? h('div', { class: 'actions' }, action(c)) : null);
  }));
}

/* ---------- screen and messages ---------- */
const say = text => { document.getElementById('live').textContent = text; };
/* focus() fails while busy() holds the page inert, so the wish is remembered and applied afterwards. */
let wanted = null;
const focusOn = el => { wanted = el; el.focus({ preventScroll: true }); };
/* A message slot: show('error'|'ok'|'note', text) fills it; errors take focus. */
function slot() {
  const el = h('div');
  el.show = (kind, text) => {
    if (!text) return el.replaceChildren();
    const m = h('p', { class: kind === 'error' ? 'alert' : kind === 'ok' ? 'ok' : 'note', tabindex: '-1', role: kind === 'error' ? 'alert' : 'status' }, text);
    el.replaceChildren(m);
    if (kind === 'error') { focusOn(m); m.scrollIntoView({ block: 'nearest' }); }
  };
  return el;
}
/* Replaces the page content and moves focus to the heading. Returns this screen's number. */
function screen(navKey, title, ...kids) {
  view++;
  const head = h('h1', { tabindex: '-1' }, title);
  document.getElementById('app').replaceChildren(h('main', { class: 'wrap' }, head, kids));
  document.title = title + ' | PenReturn staff';
  drawTop(navKey);
  focusOn(head);
  window.scrollTo(0, 0);
  return view;
}

/* ---------- server ---------- */
const OFFLINE = 'Cannot reach the server. Check that PenReturn is running, then try again.';
/* Always resolves: {ok, status, j, message}. "gone" means the session changed: the caller must stop. */
async function api(method, path, body, quiet) {
  const mine = sid;
  const opts = { method, headers: {} };
  if (token) opts.headers.Authorization = 'Bearer ' + token;
  if (method === 'POST') { opts.headers['Content-Type'] = 'application/json'; opts.body = JSON.stringify(body || {}); }
  lastRequest = Date.now();
  let status = 0, j = null;
  try {
    const r = await fetch('/api/staff/' + path, opts);
    status = r.status;
    j = await r.json();
  } catch (_) { j = null; }
  if (mine !== sid) return { ok: false, gone: true };
  if (status === 401 && path !== 'login') { toLogin('Your session has ended. Log in again.'); return { ok: false, gone: true }; }
  if (j && j.ok === true) return { ok: true, status, j };
  let message = j && j.message;
  if (!message) message = method === 'POST' && path !== 'login' ? OFFLINE + ' The action is not confirmed: check the records before repeating it.' : OFFLINE;
  if (!quiet) say(message);
  return { ok: false, status, j: j || {}, message };
}
/* One action at a time: the page is inert while a change is being saved. */
async function busy(work) {
  const parts = ['top', 'app'].map(i => document.getElementById(i));
  if (parts[1].inert) return;
  const before = document.activeElement;
  wanted = null;
  parts.forEach(p => { p.inert = true; });
  document.body.style.cursor = 'progress';
  say('Working');
  try { await work(); }
  finally {
    parts.forEach(p => { p.inert = false; });
    document.body.style.cursor = '';
    const target = wanted && wanted.isConnected ? wanted : before;
    if (target && target.isConnected) { target.focus({ preventScroll: true }); if (target.getAttribute('role') === 'alert') target.scrollIntoView({ block: 'nearest' }); }
  }
}
/* GET for a screen: shows the title at once, then fills it, or shows the server's message with a retry. */
async function load(navKey, title, path, build, above) {
  const body = h('div', null, h('p', null, 'Loading…'));
  const mine = screen(navKey, title, above, body);
  const r = await api('GET', path);
  if (r.gone || mine !== view) return;
  if (!r.ok) {
    const m = slot();
    body.replaceChildren(m, button('Try again', () => load(navKey, title, path, build, above)));
    m.show('error', r.message);
  } else body.replaceChildren(...[build(r.j)].flat(Infinity).filter(Boolean));
}

/* ---------- dialogs ---------- */
function dialog(title, ...kids) {
  const d = h('dialog', { class: 'dialog', 'aria-labelledby': 'dt' + (++ids) }, h('h2', { id: 'dt' + ids }, title), kids);
  d.addEventListener('close', () => d.remove());
  d.shut = () => { d.close(); d.remove(); }; // the close event can lag behind (it waits for a repaint)
  document.body.append(d);
  d.showModal();
  return d;
}
/* Resolves true only when the yes button is pressed. Escape, "no" and logout resolve false. */
function confirmBox(title, text, yes, no) {
  return new Promise(resolve => {
    const answer = a => { resolve(a); d.shut(); }; // the first resolve wins
    const d = dialog(title, h('p', { class: 'prewrap' }, text), h('div', { class: 'actions' },
      button(no, () => answer(false), '', { autofocus: true }), button(yes, () => answer(true), 'primary')));
    d.addEventListener('close', () => resolve(false));
    d.querySelector('[autofocus]').focus();
  });
}
const closeDialogs = () => document.querySelectorAll('dialog').forEach(d => d.shut());

/* ---------- session ---------- */
function endSession() {
  sid++;
  token = null; staff = null; lastSearch = null; idleDialog = null;
  closeDialogs();
  for (const i of ['top', 'app']) { const p = document.getElementById(i); p.inert = false; p.replaceChildren(); }
  document.body.style.cursor = '';
  say('');
}
const serverLogout = () => fetch('/api/staff/logout', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: '{}', keepalive: true }).catch(() => {});
function toLogin(message) { endSession(); loginScreen(message); }
function logout(message) { serverLogout(); toLogin(message); }

function loginScreen(message) {
  const id = input('text', { name: 'staffId', autocapitalize: 'characters', spellcheck: 'false' });
  const pin = input('password', { name: 'pin', inputmode: 'numeric', maxlength: '4' });
  const msg = slot();
  const f = form(() => busy(async () => {
      const body = { staffId: id.value.trim(), pin: pin.value };
      pin.value = '';
      const r = await api('POST', 'login', body);
      body.pin = '';
      if (r.gone) return;
      if (!r.ok) { msg.show('error', r.message); return; }
      sid++;
      token = r.j.token; staff = r.j.staff; demo = r.j.demo === true;
      lastActive = lastRequest = Date.now();
      home();
    }), field('Staff ID', id), field('4-digit PIN', pin), h('div', { class: 'actions' }, submit('Log in'), h('a', { class: 'btn', href: '/' }, 'Patient screen')));
  screen(null, 'Staff login', msg, f);
  if (message) msg.show('note', message);
  focusOn(id);
  demoLogins(f, id, pin);
}
/* With DEMO_DATA=true only: the made-up accounts from docs/SETUP.md, one tap each. They fill the form and log in
   the normal way, so a changed PIN simply fails like any other wrong PIN. */
const DEMO_STAFF = [['Pharmacist', 'S101', '1234'], ['Manager', 'M201', '5678'], ['Administrator', 'A301', '9999']];
async function demoLogins(f, id, pin) {
  const mine = view;
  const r = await api('GET', 'demo', null, true);
  if (!r.ok || r.j.demo !== true || mine !== view || token) return; // the page moved on meanwhile
  f.after(h('section', { class: 'demo-logins', 'aria-labelledby': 'demo-h' },
    h('h2', { id: 'demo-h' }, 'Try a demo account'),
    h('p', null, 'Sample data is on, so these made-up accounts work. Each one logs straight in.'),
    h('div', { class: 'actions' }, DEMO_STAFF.map(([role, staffId, code]) =>
      button(role + ' (' + staffId + ')', () => { id.value = staffId; pin.value = code; f.requestSubmit(); })))));
}

/* Menus follow the permissions the server sent. Items: [key, label, open, group]. */
const can = p => !!staff && staff.permissions.includes(p);
function menu() {
  const items = [];
  if (can('complete')) items.push(['home', 'Dashboard', () => pharmacistHome(), 'Returns'], ['walkin', 'New walk-in', walkin, 'Returns'],
    ['search', 'Search returns', searchScreen, 'Returns'], ['containers', 'Containers', containersScreen, 'Containers']);
  else if (can('containers')) {
    items.push(['home', 'Dashboard', managerHome, 'Overview'], ['containers', 'Containers', containersScreen, 'Containers']);
    if (can('pickup')) items.push(['pickup', 'Record pickup', pickupScreen, 'Containers']);
    if (can('history')) items.push(['history', 'Pickup history', historyScreen, 'Containers']);
    if (can('search')) items.push(['search', 'Search returns', searchScreen, 'Returns']);
    if (can('report')) items.push(['impact', 'Impact', impactScreen, 'Reports'], ['report', 'Monthly report', reportScreen, 'Reports']);
    if (can('export')) items.push(['export', 'Export and consolidation', exportScreen, 'Reports']);
  }
  if (can('kpi')) items.push(['home', 'Key figures', kpiScreen, 'Overview']);
  if (can('staff')) items.push(['staff', 'Staff accounts', () => staffScreen(), 'Administration']);
  if (can('ailog')) items.push(['ailog', 'AI log', () => aiLogScreen(1), 'Administration']);
  if (can('integrity')) items.push(['integrity', 'File integrity', integrityScreen, 'Administration']);
  if (can('config')) items.push(['config', 'Configuration', configScreen, 'Administration']);
  return items;
}
/* Header across the top, menu down the side (a strip under the header on narrow screens), grouped by task. */
function drawTop(current) {
  const top = document.getElementById('top');
  document.body.classList.toggle('signed-in', !!staff);
  if (!staff) return top.replaceChildren();
  const groups = [];
  for (const it of menu()) {
    const g = groups.find(x => x.name === it[3]);
    if (g) g.items.push(it); else groups.push({ name: it[3], items: [it] });
  }
  top.replaceChildren(
    h('div', { class: 'band' }, h('div', { class: 'topline' },
      h('p', { class: 'brand' }, 'PenReturn', h('span', null, 'Staff')),
      h('p', { class: 'who' }, h('strong', null, staff.name), ' ' + word(ROLE, staff.role) + ', ' + staff.staffId),
      button('Log out', () => logout('You have logged out.'), 'quiet'))),
    demo ? h('p', { class: 'demo', role: 'note' }, 'Sample data: made up for demonstration. No real patients, staff or prices.') : null,
    h('nav', { 'aria-label': 'Staff menu' }, groups.map(g => h('div', { class: 'navgroup' },
      h('p', { class: 'navhead', 'aria-hidden': 'true' }, g.name),
      h('ul', null, g.items.map(([key, label, go]) =>
        h('li', null, h('button', { type: 'button', class: 'navitem', onclick: go, 'aria-current': key === current ? 'page' : null }, label))))))));
  const now = top.querySelector('.navitem[aria-current]'); // on narrow screens the menu is a strip that scrolls sideways
  if (now) now.scrollIntoView({ block: 'nearest', inline: 'nearest' });
}
const home = () => { const m = menu(); if (m.length) m[0][2](); else screen(null, 'No screens', h('p', null, 'This account has no staff screens.')); };

/* ---------- idle: logged out after 5 minutes without input; warned after 4 ---------- */
// the older of the two: the server counts from the last request, which can be up to 10 s before the last input
const idleFor = () => Date.now() - Math.min(lastActive, lastRequest);
function checkIdle() {
  if (!token) return;
  const idle = idleFor();
  if (idle >= IDLE_MS) logout('Logged out after 5 minutes without activity.');
  else if (idle >= WARN_MS && !idleDialog) {
    idleDialog = dialog('Still there?', h('p', null, 'You will be logged out in 1 minute. Unsaved entries will be lost.'),
      h('div', { class: 'actions' }, button('Stay logged in', () => {}, 'primary')));
    idleDialog.addEventListener('cancel', () => { idleDialog = null; });
  }
}
function activity() {
  if (!token) return;
  if (idleFor() >= IDLE_MS) return checkIdle();
  lastActive = Date.now();
  if (idleDialog) { const d = idleDialog; idleDialog = null; setTimeout(d.shut, 0); }
  // The server counts 5 minutes from the last request, so someone typing a long form must be reported.
  // Sent only because of the user's own input. "session" is no route: a live session answers 404, a dead one 401.
  if (Date.now() - lastRequest > 10000) api('GET', 'session', null, true);
}
['pointerdown', 'keydown', 'input', 'wheel'].forEach(e => document.addEventListener(e, activity, { capture: true, passive: true }));
setInterval(checkIdle, 1000); // reads the local clock only
document.addEventListener('visibilitychange', checkIdle);
window.addEventListener('pagehide', () => { if (token) { serverLogout(); endSession(); } });
window.addEventListener('pageshow', e => { if (e.persisted) toLogin(); });

/* =================================================================== pharmacist */

const visitSummary = v => (v.groups.length ? v.groups.reduce((n, g) => n + g.penCount, 0) + ' pens in ' + v.groups.length + (v.groups.length === 1 ? ' group' : ' groups') : 'Needles only')
  + ', ' + v.looseNeedles + ' loose needles';

/* P1. done: the node describing the visit just completed. */
function pharmacistHome(done) {
  load('home', 'Dashboard', 'dashboard', d => {
    const msg = slot();
    const no = input('text', { autocapitalize: 'characters', spellcheck: 'false' });
    const open = (value) => busy(async () => {
      const r = await api('GET', 'visits/' + encodeURIComponent(value));
      if (r.gone) return;
      if (!r.ok) return msg.show('error', r.message);
      visitScreen(r.j.visit);
    });
    const pending = d.pending || [];
    return [
      h('h2', null, 'Containers in use'),
      d.warning ? h('p', { class: 'note', role: 'status' }, d.warning) : null,
      gauges(d.containers),
      h('h2', null, 'Pending visits today'),
      msg,
      pending.length ? table(null, ['Visit', 'Returning', 'Action'], pending.map(v => [h('strong', null, v.visitNo), visitSummary(v), button('Open ' + v.visitNo, () => open(v.visitNo))]))
        : h('p', null, 'No visits are waiting.'),
      form(() => { const v = no.value.trim(); if (!v) return msg.show('error', 'Enter a visit number.'); open(v); },
        h('div', { class: 'fields' }, field('Visit number', no, 'Such as V-001'), submit('Open visit', ''))),
      h('div', { class: 'actions' }, button('New walk-in', walkin, 'primary'), button('Search returns', searchScreen),
        button('Containers', containersScreen), button('Reload dashboard', () => pharmacistHome()))
    ];
  }, done);
}

const blankGroup = () => ({ needle: '', penCount: 1, condition: '', expiryMonth: '', reason: '' });
function walkin() { visitScreen({ visitNo: '', language: 'en', looseNeedles: 0, groups: [blankGroup()] }); }

/* P2-P6: correct the visit, check it with Java, tick, counsel, complete. */
function visitScreen(source) {
  const no = source.visitNo;
  const v = { language: source.language, looseNeedles: source.looseNeedles, groups: source.groups.map(g => Object.assign({}, g)) };
  const payload = () => ({
    language: v.language, looseNeedles: v.looseNeedles,
    groups: v.groups.map(g => ({ needle: g.needle, penCount: g.penCount, condition: g.condition, expiryMonth: g.condition === 'EMPTY' ? 'NONE' : g.expiryMonth, reason: g.reason }))
  });
  const base = no ? 'visits/' + encodeURIComponent(no) : 'walkin';
  // names this walk-in, so counselling and completion get one visit number from the server
  const walkInRef = no ? undefined : Date.now().toString(36) + '-' + Math.random().toString(36).slice(2);
  const editor = h('div'), review = h('div'), msg = slot();
  let version = 0; // bumped on every edit: a review belongs to exactly one version of the details

  function changed() {
    version++;
    if (!review.firstChild) return;
    review.replaceChildren();
    msg.show('note', 'Details changed. Check the visit again before completing.');
  }

  function groupBox(g, i) {
    const count = input('number', { min: '1', max: '20', inputmode: 'numeric', value: g.penCount, oninput: e => { g.penCount = Number(e.target.value); changed(); } });
    const month = input('month', { value: /^\d{4}-\d{2}$/.test(g.expiryMonth) ? g.expiryMonth : '', placeholder: 'YYYY-MM', oninput: e => { g.expiryMonth = e.target.value; changed(); } });
    const unreadable = option('checkbox', 'Date cannot be read', { checked: g.expiryMonth === 'UNREADABLE', onchange: e => { g.expiryMonth = e.target.checked ? 'UNREADABLE' : month.value; sync(); changed(); } });
    const box = unreadable.querySelector('input');
    const expiryNote = h('p', null, 'Empty pens: expiry is not asked.');
    function sync() {
      const empty = g.condition === 'EMPTY';
      month.disabled = empty || box.checked;
      box.disabled = empty;
      expiryNote.hidden = !empty;
    }
    const unsure = h('p', { class: 'note', hidden: g.needle !== 'UNSURE' }, 'Check the pen and choose Yes or No.');
    sync();
    return h('fieldset', { tabindex: '-1' }, h('legend', null, 'Pen group ' + (i + 1)),
      radios('Needle attached?', [['YES', 'Yes'], ['NO', 'No'], ['UNSURE', 'Not sure']], g.needle, x => { g.needle = x; unsure.hidden = x !== 'UNSURE'; changed(); }),
      unsure,
      h('div', { class: 'fields' }, field('Number of pens', count),
        field('Reason', select([['', 'Choose a reason']].concat(Object.entries(REASON)), g.reason, { onchange: e => { g.reason = e.target.value; changed(); } }))),
      radios('Pen state', Object.entries(CONDITION), g.condition, x => {
        g.condition = x;
        if (x === 'EMPTY') { g.expiryMonth = 'NONE'; month.value = ''; box.checked = false; }
        else if (g.expiryMonth === 'NONE') g.expiryMonth = '';
        sync(); changed();
      }),
      h('div', { class: 'fields' }, field('Expiry month', month), h('div', { class: 'field' }, unreadable)),
      expiryNote,
      h('div', { class: 'actions' }, button('Remove group ' + (i + 1), () => { v.groups.splice(i, 1); changed(); drawEditor(); editor.querySelector('#add').focus(); }, 'danger')));
  }

  function drawEditor() {
    editor.replaceChildren(
      ...v.groups.map(groupBox),
      v.groups.length ? '' : h('p', null, 'No pens: this is a needles-only visit.'),
      h('div', { class: 'actions' }, button('Add a group of pens', () => {
        v.groups.push(blankGroup()); changed(); drawEditor();
        editor.querySelectorAll('fieldset[tabindex]')[v.groups.length - 1].focus();
      }, '', { id: 'add', disabled: v.groups.length >= 5 })),
      field('Loose needles', input('number', { min: '0', max: '100', inputmode: 'numeric', value: v.looseNeedles, oninput: e => { v.looseNeedles = Number(e.target.value); changed(); } })));
  }

  function fail(r) {
    editor.querySelectorAll('.invalid').forEach(x => x.classList.remove('invalid'));
    const g = r.j && Number.isInteger(r.j.group) ? editor.querySelectorAll('fieldset[tabindex]')[r.j.group] : null;
    msg.show('error', (g ? 'Pen group ' + (r.j.group + 1) + ': ' : '') + r.message);
    if (g) g.classList.add('invalid');
  }

  const check = () => busy(async () => {
    msg.show('note', '');
    const r = await api('POST', base + '/preview', { visit: payload() });
    if (r.gone || !editor.isConnected) return;
    if (!r.ok) { review.replaceChildren(); return fail(r); }
    editor.querySelectorAll('.invalid').forEach(x => x.classList.remove('invalid'));
    drawReview(r.j);
  });

  function drawReview(p) {
    const checks = {}, answers = { counselled: null, ai: false, ack: false, note: '' };
    const done = slot(), questions = h('div'), counselArea = h('div', { hidden: true });
    const attached = p.requiredChecks.wholePenInSharps;
    const ask = button('Get 3 questions', async () => {
      const mine = version;
      ask.disabled = true;
      questions.replaceChildren(h('p', { class: 'note', role: 'status' }, 'Waiting for the questions. This can take about 15 seconds.'));
      const body = { visit: payload(), walkInRef };
      if (no) body.visitNo = no;
      const r = await api('POST', 'counselling/questions', body);
      if (r.gone || mine !== version || !questions.isConnected) return;
      ask.disabled = false;
      if (!r.ok) { const m = slot(); questions.replaceChildren(m); return m.show('error', r.message); }
      answers.ai = r.j.source === 'ai';
      questions.replaceChildren(...[
        h('h3', { tabindex: '-1' }, answers.ai ? 'Questions suggested by the AI' : body.visit.groups.length ? 'AI not available: use this checklist' : 'Needles only: use this checklist'),
        h('ol', { class: 'questions' }, r.j.questions.map(q => h('li', null, String(q).replace(/^\s*\d+[.)]\s*/, '')))),
        r.j.warning ? h('p', { class: 'note' }, r.j.warning) : null].filter(Boolean));
      focusOn(questions.querySelector('h3'));
    });
    counselArea.append(h('div', { class: 'actions' }, ask), questions);

    const complete = () => busy(async () => {
      done.show('note', '');
      const body = { visit: payload(), walkInRef, checks, aiQuestionsShown: answers.ai, sideEffectsNoticeAcknowledged: answers.ack, incidentNote: answers.note, confirmReplace: [] };
      if (answers.counselled !== null) body.counselled = answers.counselled;
      for (;;) {
        const r = await api('POST', base + '/complete', body);
        if (r.gone) return;
        if (r.ok) return pharmacistHome(completed(r.j));
        // a walk-in has no pending visit to refuse a repeat: without a definite rejection it may be saved
        if (!no && !(r.status >= 400 && r.status < 500)) return outcomeUnknown(r.message);
        if (!(r.status === 409 && r.j.error === 'needs_replacement')) {
          if (Number.isInteger(r.j.group)) return fail(r);
          return done.show('error', r.message);
        }
        const list = r.j.replacements.map(x => word(TYPE, x.type) + ': ' + (x.oldId ? 'seal ' + x.oldId + ', start ' : 'start ') + x.newId + ' (capacity ' + x.capacity + ')').join('\n');
        const yes = await confirmBox('Replace the container first', r.message + '\n\n' + list, 'Replaced: complete visit', 'Not yet');
        if (!token) return;
        if (!yes) return done.show('note', 'Nothing was saved.' + (no ? ' The visit stays pending.' : ''));
        body.confirmReplace = r.j.confirmReplace;
      }
    });

    review.replaceChildren(...[
      h('h2', { tabindex: '-1' }, 'Records to be saved'),
      table(null, ['Reason', 'State', 'Expiry', 'Wastage category', 'Needle attached', 'Needles', 'Pens', 'Sharps container', 'Pen-body container'],
        p.records.map(x => [word(REASON, x.reason), word(CONDITION, x.condition), x.expiry, x.wastageCategory, yesNo(x.needleAttached), x.needleCount, x.penBodyCount, x.sharpsContainerId || 'N/A', x.penBodyContainerId || 'N/A'])),
      h('h2', null, 'Safety checks'),
      h('div', { class: 'checks' }, Object.keys(CHECKS).filter(k => p.requiredChecks[k]).map(k => option('checkbox', CHECKS[k], { onchange: e => { checks[k] = e.target.checked; } }))),
      attached ? h('p', null, 'Never refuse a pen with its needle attached.') : null,
      attached ? field('Incident note (optional, up to 140 characters)', h('textarea', { maxlength: '140', oninput: e => { answers.note = e.target.value; } }), 'Do not enter names or personal details.') : null,
      h('h2', null, 'Counselling'),
      p.noticeRequired ? h('div', null,
        h('p', { class: 'note' }, 'Side effects reported. Tell the patient: do not stop or change the medicine on your own. Ask your prescriber.'),
        h('div', { class: 'checks' }, option('checkbox', 'Referral notice given and acknowledged', { onchange: e => { answers.ack = e.target.checked; } }))) : null,
      radios('Was the patient counselled?', [['Y', 'Yes'], ['N', 'No']], null, x => { answers.counselled = x === 'Y'; counselArea.hidden = x !== 'Y'; }),
      counselArea,
      h('h2', null, 'Containers for these items'),
      p.replacements.length ? h('p', { class: 'note' }, p.replacements.map(x => x.oldId ? 'Container ' + x.oldId + " can't fit these items. Replace it with " + x.newId + ', then confirm.' : 'There is no active container. Start ' + x.newId + ', then confirm.').join('\n')) : null,
      h('ul', { class: 'bins' }, p.binCards.map(c => h('li', { class: 'bincard' }, h('strong', null, c.containerId), c.text))),
      done,
      h('div', { class: 'actions' }, button('Complete visit', complete, 'primary'))
    ].filter(Boolean));
    focusOn(review.querySelector('h2'));
  }

  function outcomeUnknown(message) {
    version++;
    editor.inert = true;
    checkButton.remove();
    leave.remove();
    review.replaceChildren(h('div', { class: 'actions' }, button('Search returns', searchScreen, 'primary')));
    msg.show('error', message + '\nCheck Search returns before entering this walk-in again.');
  }

  const checkButton = button('Check visit', check, 'primary');
  const leave = button(no ? 'Cancel this visit' : 'Discard walk-in', async () => {
    const yes = await confirmBox(no ? 'Cancel visit ' + no + '?' : 'Discard this walk-in?',
      no ? 'The pending visit will be deleted. This cannot be undone.' : 'Nothing has been saved. Your entries will be cleared.',
      no ? 'Delete visit' : 'Discard', 'Keep it');
    if (!yes || !token) return;
    if (!no) return pharmacistHome();
    busy(async () => {
      const r = await api('POST', base + '/cancel');
      if (r.gone) return;
      if (!r.ok) return msg.show('error', r.message);
      pharmacistHome(h('p', { class: 'ok', role: 'status' }, 'Visit ' + no + ' was cancelled.'));
    });
  }, 'danger');

  drawEditor();
  screen(no ? 'home' : 'walkin', no ? 'Visit ' + no : 'New walk-in return', editor,
    h('div', { class: 'actions' }, checkButton, leave, button('Back to dashboard', () => pharmacistHome())),
    msg, review);
}

function completed(j) {
  return h('section', { 'aria-label': 'Completed visit' },
    h('p', { class: 'ok', role: 'status' }, (j.visitNo ? 'Visit ' + j.visitNo : 'Walk-in return') + ' completed and saved.'),
    table(null, ['Slip ID', 'Wastage category', 'Sharps container', 'Pen-body container'],
      j.records.map(r => [h('strong', null, r.slipId), r.wastageCategory, r.sharpsContainerId, r.penBodyContainerId])),
    j.incidents.length ? h('p', null, 'Incidents recorded: ' + j.incidents.map(i => i.incidentId + ' (' + i.type + ')').join(', ')) : null,
    j.replacements.length ? h('p', null, 'Containers replaced: ' + j.replacements.map(x => (x.oldId ? x.oldId + ' by ' : '') + x.newId).join(', ')) : null);
}

/* ============================================================== search and void (P7, P8, M5) */

function searchScreen() {
  const s = lastSearch || { slip: '', from: '', to: '', reason: '', page: 1, ran: false };
  const slip = input('text', { value: s.slip, spellcheck: 'false' });
  const from = input('date', { value: s.from }), to = input('date', { value: s.to });
  const reason = select([['', 'Any reason']].concat(Object.entries(REASON)), s.reason);
  const msg = slot(), results = h('div');
  let latest = 0;

  async function run(page = lastSearch.page) {
    const mine = ++latest;
    const q = new URLSearchParams({ slip: lastSearch.slip, from: lastSearch.from, to: lastSearch.to, reason: lastSearch.reason, page });
    msg.show('note', '');
    results.replaceChildren(h('p', null, 'Searching…'));
    const r = await api('GET', 'returns?' + q);
    if (r.gone || mine !== latest || !results.isConnected) return;
    if (!r.ok) { results.replaceChildren(); return msg.show('error', r.message); }
    lastSearch.page = r.j.page;
    if (!r.j.total) return results.replaceChildren(h('p', { class: 'note plain', role: 'status' }, r.j.message || 'No returns found.'));
    const pager = (label, d, off) => button(label, () => run(r.j.page + d), '', { disabled: off });
    results.replaceChildren(
      h('h2', { tabindex: '-1' }, r.j.total + (r.j.total === 1 ? ' return' : ' returns')),
      table(null, ['Slip ID', 'Date', 'Reason', 'State', 'Expiry', 'Needles', 'Pens', 'Status', 'Action'],
        r.j.rows.map(x => [h('strong', null, x.slipId), x.date, word(REASON, x.reason), word(CONDITION, x.condition), x.expiry, x.needleCount, x.penBodyCount,
          x.action === 'VOIDED' ? h('strong', null, 'Voided') : 'Recorded', button('Details', () => detailScreen(x.slipId), '', { 'aria-label': 'Details of ' + x.slipId })])),
      h('div', { class: 'actions' }, pager('Previous page', -1, r.j.page <= 1), h('p', null, 'Page ' + r.j.page + ' of ' + r.j.pageCount), pager('Next page', 1, r.j.page >= r.j.pageCount)));
    results.querySelector('h2').focus({ preventScroll: true });
  }

  screen('search', 'Search returns',
    form(() => {
      // a half-typed date reads as empty in the browser, which would silently widen the search
      if (from.validity.badInput || to.validity.badInput) { results.replaceChildren(); return msg.show('error', 'Finish typing the date, or clear it.'); }
      lastSearch = { slip: slip.value.trim(), from: from.value, to: to.value, reason: reason.value, page: 1, ran: true }; run();
    },
      h('div', { class: 'fields' }, field('Slip ID or last number', slip, 'Such as 15'), field('From date (or a single day)', from), field('To date', to), field('Reason', reason)),
      h('div', { class: 'actions' }, submit('Search'), button('Clear', () => { lastSearch = null; searchScreen(); }))),
    msg, results);
  if (s.ran) run();
}

function detailScreen(slipId, notice) {
  load('search', 'Return ' + slipId, 'returns/' + encodeURIComponent(slipId), j => {
    const r = j.record, msg = slot();
    const cause = select([['', 'Choose a cause']].concat(['Wrong count', 'Wrong details', 'Duplicate', 'Other'].map(c => [c, c])), '');
    const voidIt = () => busy(async () => {
      if (!cause.value) return msg.show('error', 'Choose a cause.');
      const yes = await confirmBox('Void ' + slipId + '?', 'Cause: ' + cause.value + '. The items are taken off their containers. This cannot be undone.', 'Void return', 'Keep it');
      if (!yes || !token) return;
      const x = await api('POST', 'returns/' + encodeURIComponent(slipId) + '/void', { cause: cause.value });
      if (x.gone) return;
      if (!x.ok) return msg.show('error', x.message);
      detailScreen(slipId, slipId + ' was voided.');
    });
    return [
      notice ? h('p', { class: 'ok', role: 'status' }, notice) : null,
      r.action === 'VOIDED' ? h('p', { class: 'note' }, 'Voided') : null,
      defs([['Slip ID', r.slipId], ['Date', r.date], ['Staff ID', r.staffId], ['Reason', word(REASON, r.reason)], ['State', word(CONDITION, r.condition)],
        ['Expiry', r.expiry], ['Wastage category', r.wastageCategory], ['Needles', r.needleCount], ['Pen bodies', r.penBodyCount],
        ['Needle attached', yesNo(r.needleAttached)], ['Sharps container', r.sharpsContainerId], ['Pen-body container', r.penBodyContainerId],
        ['Counselled', yesNo(r.counselled)], ['Action', r.action], ['AI used', yesNo(r.aiUsed)]]),
      h('h2', null, 'Linked incidents'),
      j.incidents.length ? table(null, ['Incident ID', 'Date', 'Type', 'Staff ID', 'Note'], j.incidents.map(i => [i.incidentId, i.date, i.type, i.staffId, i.note]))
        : h('p', null, 'No incidents.'),
      can('void') && r.action !== 'VOIDED' ? [h('h2', null, 'Void this return'), h('div', { class: 'fields' }, field('Cause', cause), button('Void return', voidIt, 'danger'))] : null,
      msg,
      h('div', { class: 'actions' }, button('Back to search', searchScreen))
    ];
  });
}

/* ============================================================== containers (P9, M1, M2) */

function containersScreen(notice) {
  load('containers', 'Containers', 'containers', j => {
    const msg = slot();
    const seal = c => button('Seal ' + c.id, async () => {
      const yes = await confirmBox('Seal ' + c.id + '?', 'A sealed container takes no more items and a new one is started. This cannot be undone.', 'Seal container', 'Keep open');
      if (!yes || !token) return;
      busy(async () => {
        const r = await api('POST', 'containers/' + encodeURIComponent(c.id) + '/seal');
        if (r.gone) return;
        if (!r.ok) return msg.show('error', r.message);
        containersScreen(c.id + ' was sealed. Now in use: ' + r.j.replacement.id + '.');
      });
    });
    const rest = j.containers.filter(c => c.status !== 'ACTIVE');
    return [
      typeof notice === 'string' ? h('p', { class: 'ok', role: 'status' }, notice) : null,
      msg,
      h('h2', null, 'In use'),
      gauges(j.containers.filter(c => c.status === 'ACTIVE'), seal),
      h('h2', null, 'Sealed and collected'),
      rest.length ? table(null, ['Container', 'Type', 'Status', 'Items', 'Fill level', 'Sealed on'],
        rest.map(c => [h('strong', null, c.id), word(TYPE, c.type), word(STATUS, c.status), c.count + ' of ' + c.capacity + ' (' + c.percent + '%)', level(c.warning), c.sealedDate]))
        : h('p', null, 'None yet.')
    ];
  });
}

/* =================================================================== manager */

function managerHome() {
  load('home', 'Dashboard', 'dashboard', d => [
    d.warning ? h('p', { class: 'note', role: 'status' }, d.warning) : null,
    h('h2', null, 'Containers in use'),
    gauges(d.containers),
    h('div', { class: 'actions' }, button('All containers', containersScreen), can('pickup') ? button('Record pickup', pickupScreen, 'primary') : null,
      button('Reload dashboard', managerHome))
  ]);
}

const today = () => { const d = new Date(); return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 10); };

async function pickupScreen() {
  const body = h('div', null, h('p', null, 'Loading…'));
  const mine = screen('pickup', 'Record pickup', body);
  const [c, n] = await Promise.all([api('GET', 'containers'), api('GET', 'contractors')]);
  if (c.gone || n.gone || mine !== view) return;
  if (!c.ok || !n.ok) {
    const m = slot();
    body.replaceChildren(m, button('Try again', pickupScreen));
    return m.show('error', (c.ok ? n : c).message);
  }
  const sealed = c.j.containers.filter(x => x.status === 'SEALED');
  if (!sealed.length) return body.replaceChildren(h('p', { class: 'note plain' }, 'No sealed containers are waiting for pickup. Seal a container first.'), button('Containers', containersScreen));
  const chosen = new Set(), msg = slot();
  const date = input('date', { value: today(), max: today() });
  const list = h('datalist', { id: 'contractors' }, n.j.contractors.map(x => h('option', { value: x })));
  const contractor = input('text', { list: 'contractors', maxlength: '60' });
  body.replaceChildren(form(() => busy(async () => {
    if (date.validity.badInput) return msg.show('error', 'Finish typing the pickup date.');
    const req = { containerIds: Array.from(chosen), date: date.value, contractor: contractor.value };
    if (!req.containerIds.length) return msg.show('error', 'Select at least one sealed container.');
    const yes = await confirmBox('Record this pickup?', 'Containers: ' + req.containerIds.join(', ') + '\nDate: ' + (req.date || 'today') + '\nContractor: ' + req.contractor + '\n\nThe containers become Collected. This cannot be undone.', 'Record pickup', 'Go back');
    if (!yes || !token) return;
    const r = await api('POST', 'pickups', req);
    if (r.gone) return;
    if (!r.ok) return msg.show('error', r.message);
    screen('pickup', 'Pickup recorded',
      h('p', { class: 'ok', role: 'status' }, r.j.manifestId + ': ' + r.j.total + ' items. Saved to reports/manifest_' + r.j.manifestId + '.txt.'),
      h('pre', null, r.j.text),
      h('div', { class: 'actions' }, button('Pickup history', historyScreen), button('Dashboard', managerHome)));
  }),
    h('fieldset', null, h('legend', null, 'Sealed containers (one type per pickup)'), h('div', { class: 'checks' },
      sealed.map(x => option('checkbox', x.id + ', ' + word(TYPE, x.type) + ', ' + x.count + ' items, sealed ' + x.sealedDate,
        { onchange: e => { e.target.checked ? chosen.add(x.id) : chosen.delete(x.id); } })))),
    h('div', { class: 'fields' }, field('Pickup date', date), field('Contractor', contractor, 'Type a name or pick an earlier one.')), list,
    msg, h('div', { class: 'actions' }, submit('Record pickup'))));
}

function historyScreen() {
  load('history', 'Pickup history', 'pickups', j => j.manifests.length
    ? table(null, ['Manifest', 'Date', 'Type', 'Contractor', 'Staff ID', 'Containers (items)', 'Total', 'Action'], j.manifests.map(m => [
      h('strong', null, m.manifestId), m.date, word(TYPE, m.type), m.contractor, m.staffId, m.containers.map(c => c.containerId + ' (' + c.itemCount + ')').join(', '), m.total,
      button('View', () => manifestScreen(m.manifestId), '', { 'aria-label': 'View manifest ' + m.manifestId })]))
    : h('p', null, 'No pickups recorded yet.'));
}
function manifestScreen(id) {
  load('history', 'Manifest ' + id, 'pickups/' + encodeURIComponent(id), j => [h('pre', null, j.text), h('div', { class: 'actions' }, button('Back to pickup history', historyScreen))]);
}

/* The AI summary of the report or figures above it: asked for by a tap only; a reply for a screen that is gone is dropped. */
function summaryBox(path, req, label) {
  const out = h('div', { role: 'status' });
  const ask = button('Get AI summary', async () => {
    ask.disabled = true;
    out.replaceChildren(h('p', null, 'Waiting for the summary. This can take about 15 seconds.'));
    const r = await api('POST', path, req, true);
    if (r.gone || !out.isConnected) return;
    ask.disabled = false;
    out.replaceChildren(...[r.ok && r.j.summary
      ? h('div', { class: 'note plain' }, h('p', null, h('strong', null, label)), h('p', null, r.j.summary))
      : h('p', { class: 'note' }, 'Summary unavailable'),
      r.ok && r.j.figures ? h('h3', null, 'Figures the AI was given') : null,
      r.ok && r.j.figures ? h('pre', { tabindex: '0', 'aria-label': 'Figures the AI was given' }, r.j.figures) : null,
      r.ok && r.j.warning ? h('p', { class: 'note' }, r.j.warning) : null].filter(Boolean));
  });
  return h('div', null, h('div', { class: 'actions' }, ask), out);
}

/* Saves a report; on "exists" shows the new text and asks before overwriting. */
async function saveReport(path, req, out, name) {
  out.replaceChildren(h('p', { role: 'status' }, 'Working…'));
  let r = await api('POST', path, req);
  if (r.gone || !out.isConnected) return;
  let kept = false;
  const show = (kind, text, report) => {
    const m = slot();
    out.replaceChildren(...[m, report ? h('pre', { tabindex: '0', 'aria-label': name }, report) : null,
      report && path !== 'reports/export' ? summaryBox('reports/summary', req, 'AI summary - check against the figures above') : null].filter(Boolean));
    m.show(kind, text);
  };
  if (r.status === 409 && r.j.error === 'exists') {
    const preview = r.j.text;
    show('note', r.message, preview);
    const yes = await confirmBox('Replace the saved file?', r.message, 'Overwrite file', 'Keep old file');
    if (!token || !out.isConnected) return;
    if (!yes) { kept = true; return show('note', 'Not saved: the existing file was kept. The new ' + name + ' is shown below.', preview); }
    r = await api('POST', path, Object.assign({ overwrite: true }, req));
    if (r.gone || !out.isConnected) return;
  }
  if (!r.ok) return show('error', r.message, r.j.text);
  if (!kept) show('ok', 'Saved to ' + r.j.file, r.j.text);
}
function monthField() { const m = input('month', { value: today().slice(0, 7), placeholder: 'YYYY-MM' }); return [m, field('Month', m)]; }
/* A half-typed month reads as empty, which the server takes as "this month". */
function monthReady(m, out) {
  if (!m.validity.badInput) return true;
  const s = slot(); out.replaceChildren(s); s.show('error', 'Finish typing the month.'); return false;
}

/* ---------- Impact: what the returns say about avoidable medicine loss. Java works out every figure and checks
   that the lines add up to the month's pen total; this page only lays them out. Branch totals only: no person. ---------- */
const IMPACT = {
  PREVENTABLE: ['Preventable', 'Partly used or unopened, in date, no longer needed or another reason', true],
  NEEDS_REVIEW: ['Needs review', 'Partly used or unopened, expiry date unreadable', true],
  CLINICIAN: ['Clinician-related', 'Side effects or a dose change: excluded from the estimate', false],
  OTHER_REASON: ['Other reason codes', 'For example marked expired with a date not yet passed', false],
  EXPIRED_UNUSED: ['Expired before use', 'Cause not recorded (stock, prescribing or patient): not priced', false],
  USED_UP: ['Used up', 'Empty pens: expected, not a loss', false],
  OTHER: ['Other', 'Records outside these groups', false]
};
const monthName = m => new Date(m + '-01T00:00:00').toLocaleDateString('en-GB', { month: 'long', year: 'numeric' });
const lastDay = m => new Date(+m.slice(0, 4), +m.slice(5, 7), 0).getDate();
const rmText = v => 'RM ' + Number(v).toLocaleString('en-MY', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const pensText = n => n + (n === 1 ? ' pen' : ' pens');

function impactScreen() {
  const [month, wrap] = monthField(), out = h('div');
  const show = () => busy(async () => {
    if (!monthReady(month, out)) return;
    out.replaceChildren(h('p', { role: 'status' }, 'Working…'));
    const r = await api('POST', 'reports/impact', { month: month.value });
    if (r.gone || !out.isConnected) return;
    if (!r.ok) { const m = slot(); out.replaceChildren(m); return m.show('error', r.message); }
    out.replaceChildren(...impactBody(r.j));
  });
  screen('impact', 'Impact', form(show, h('div', { class: 'fields no-print' }, wrap, h('div', { class: 'field' }, submit('Show figures', '')))), out);
  show();
}

function impactBody(j) {
  const by = {};
  j.lines.forEach(l => { by[l.id] = l.pens; });
  const total = j.totalPens, period = '1 to ' + lastDay(j.month) + ' ' + monthName(j.month);
  const share = n => total ? Math.round(n * 100 / total) : 0;
  const rows = j.lines.map(l => {
    const [name, what, priced] = IMPACT[l.id] || [l.id, '', false];
    const rm = l.id === 'PREVENTABLE' ? rmText(j.preventableRm) : l.id === 'NEEDS_REVIEW' ? rmText(j.reviewRm) + ' (upper bound)' : 'Not priced';
    return [h('span', null, h('strong', null, name), h('br'), h('span', { class: 'sub' }, what)), String(l.pens), share(l.pens) + '%', priced ? rm : 'Not priced'];
  });
  rows.push([h('strong', null, 'All pens returned'), h('strong', null, String(total)), '100%', h('strong', null, rmText(j.preventableRm) + ' estimated preventable')]);
  return [
    h('section', { class: 'hero', 'aria-labelledby': 'hero-h' },
      h('h2', { id: 'hero-h' }, 'Estimated preventable medicine loss, ' + monthName(j.month)),
      h('p', { class: 'hero-rm' }, rmText(j.preventableRm)),
      h('p', { class: 'hero-pens' }, 'From ' + pensText(by.PREVENTABLE || 0) + ' still in date, returned as no longer needed or for another reason'),
      h('p', null, 'Needs review: ' + pensText(by.NEEDS_REVIEW || 0) + ' with an unreadable expiry date, up to ' + rmText(j.reviewRm) + ' more if all were in date.'),
      h('p', { class: 'exclude' }, 'Not counted: ' + pensText(by.CLINICIAN || 0) + ' returned for side effects or a dose change. These are clinical decisions, not avoidable loss.')),
    h('section', { class: 'basis', 'aria-labelledby': 'basis-h' },
      h('h2', { id: 'basis-h' }, 'How this is worked out'),
      h('ul', null,
        h('li', null, 'Pens multiplied by ' + rmText(j.costPerPen) + ' each. Assumption: a flat placeholder price' + (j.costIsDefault ? ' (the program default, because COST_PER_PEN is missing)' : ' set in config.txt') + ', not a hospital, MOH or supplier price. Partly used pens count at the full price.'),
        h('li', null, 'Expired pens that were never used are shown but not priced: the app does not record whether stock, prescribing or the patient caused it.'),
        h('li', null, 'An estimate of medicine that left the pharmacy and came back unused. It is not money saved or recovered: returned medicine is never reissued.'),
        h('li', null, 'Branch ' + j.branch + ', ' + period + '. Generated ' + j.generated + '. Voided records are left out.'))),
    h('h2', null, 'Where the pens went'),
    h('ul', { class: 'bars', 'aria-label': 'Pens by group, ' + total + ' in all' }, j.lines.filter(l => l.pens > 0).map(l =>
      h('li', { class: 'barrow ' + l.id }, h('span', { class: 'barlabel' }, (IMPACT[l.id] || [l.id])[0]),
        h('span', { class: 'bartrack', 'aria-hidden': 'true' }, Object.assign(h('span', { class: 'barfill' }), { style: 'width:' + share(l.pens) + '%' })),
        h('span', { class: 'barnum' }, l.pens + ' (' + share(l.pens) + '%)')))),
    table('Every pen returned in ' + monthName(j.month) + ' is in exactly one line. The lines add up to ' + total + '.', ['Group', 'Pens', 'Share', 'Estimate'], rows),
    h('p', { class: 'sub' }, 'Branch totals only. This page never shows figures per pharmacist or per prescriber.'),
    h('div', { class: 'actions no-print' }, button('Print summary', () => window.print(), 'primary'))
  ];
}

function reportScreen() {
  const [month, wrap] = monthField(), out = h('div');
  screen('report', 'Monthly report',
    form(() => busy(async () => { if (monthReady(month, out)) await saveReport('reports/monthly', { month: month.value }, out, 'report'); }),
      h('div', { class: 'fields' }, wrap, h('div', { class: 'field' }, submit('Generate report')))), out);
}

async function exportScreen() {
  const [month, wrap] = monthField(), out = h('div'), files = h('div', null, h('p', null, 'Loading file list…'));
  const chosen = new Set();
  async function listFiles() {
    chosen.clear();
    const r = await api('GET', 'reports/imports');
    if (r.gone || !files.isConnected) return;
    if (!r.ok) { const m = slot(); files.replaceChildren(m); return m.show('error', r.message); }
    files.replaceChildren(r.j.files.length
      ? h('div', { class: 'checks' }, r.j.files.map(f => option('checkbox', f, { onchange: e => { e.target.checked ? chosen.add(f) : chosen.delete(f); } })))
      : h('p', null, 'No files in the imports folder. Copy other branches’ export files there, then reload the list.'));
  }
  const act = (path, req, name) => busy(async () => { if (monthReady(month, out)) await saveReport(path, req(), out, name); });
  screen('export', 'Export and consolidation', wrap,
    h('h2', null, 'Export this branch'),
    h('div', { class: 'actions' }, button('Export month', () => act('reports/export', () => ({ month: month.value }), 'export'), 'primary')),
    h('h2', null, 'Consolidate with other branches'),
    h('fieldset', null, h('legend', null, 'Files from the imports folder (up to 5)'), files),
    h('p', null, 'A report only: this branch’s records do not change.'),
    h('div', { class: 'actions' }, button('Create consolidated report', () => act('reports/consolidate', () => ({ month: month.value, files: Array.from(chosen) }), 'consolidated report'), 'primary'),
      button('Reload file list', listFiles)),
    out);
  listFiles();
}

/* ============================================================== administrator */

function kpiScreen() {
  load('home', 'Key figures', 'kpis', k => [
    h('h2', null, 'Month ' + k.month),
    defs([['Records', k.records], ['Pens', k.pens], ['Loose needles', k.looseNeedles], ['Incidents', k.incidents], ['Voided records', k.voided],
      ['AI replies shown', k.aiReplies], ['AI failures', k.aiFailures]]),
    h('h2', null, 'Now'),
    defs([['Pending visits', k.pendingVisits]]),
    gauges(k.containers),
    h('div', { class: 'actions' }, button('Reload figures', kpiScreen)),
    summaryBox('kpis/summary', {}, 'AI summary - check against the figures the AI was given, below')
  ]);
}

function pinFields() {
  const make = () => input('password', { inputmode: 'numeric', maxlength: '4', autocomplete: 'new-password' });
  const a = make(), b = make();
  return { nodes: [field('New 4-digit PIN', a), field('PIN again', b)], take() { const v = { pin: a.value, pinAgain: b.value }; a.value = ''; b.value = ''; return v; } };
}

function staffScreen(notice) {
  load('staff', 'Staff accounts', 'users', j => {
    const msg = slot(), addMsg = slot();
    const setActive = async (u, on) => {
      const yes = await confirmBox((on ? 'Reactivate ' : 'Deactivate ') + u.staffId + '?', u.name + (on ? ' will be able to log in again.' : ' will not be able to log in.'), on ? 'Reactivate' : 'Deactivate', 'Go back');
      if (!yes || !token) return;
      busy(async () => {
        const r = await api('POST', 'users/' + encodeURIComponent(u.staffId) + (on ? '/reactivate' : '/deactivate'));
        if (r.gone) return;
        if (!r.ok) return msg.show('error', r.message);
        staffScreen(u.staffId + (on ? ' was reactivated.' : ' was deactivated.'));
      });
    };
    const resetPin = u => {
      const pins = pinFields(), m = slot();
      let sending = false;
      const d = dialog('Reset PIN for ' + u.staffId, h('p', null, u.name), form(async () => {
        if (sending) return;
        sending = true;
        const r = await api('POST', 'users/' + encodeURIComponent(u.staffId) + '/reset-pin', pins.take());
        sending = false;
        if (r.gone || !d.isConnected) return;
        if (!r.ok) return m.show('error', r.message);
        d.shut();
        staffScreen('The PIN of ' + u.staffId + ' was reset.');
      }, pins.nodes, m, h('div', { class: 'actions' }, button('Go back', () => d.shut()), submit('Reset PIN'))));
      d.querySelector('input').focus();
    };

    const name = input('text', { maxlength: '40' });
    const role = select([['', 'Choose a role']].concat(Object.entries(ROLE)), '');
    const pins = pinFields();
    return [
      typeof notice === 'string' ? h('p', { class: 'ok', role: 'status' }, notice) : null,
      msg,
      table(null, ['ID', 'Name', 'Role', 'Status', 'Actions'], j.users.map(u => [
        h('strong', null, u.staffId), u.name, word(ROLE, u.role), word(STATUS, u.status),
        h('div', { class: 'actions' },
          button(u.status === 'ACTIVE' ? 'Deactivate' : 'Reactivate', () => setActive(u, u.status !== 'ACTIVE'), '', { 'aria-label': (u.status === 'ACTIVE' ? 'Deactivate ' : 'Reactivate ') + u.staffId }),
          button('Reset PIN', () => resetPin(u), '', { 'aria-label': 'Reset PIN for ' + u.staffId }))])),
      h('h2', null, 'Add an account'),
      form(() => busy(async () => {
        const r = await api('POST', 'users', Object.assign({ name: name.value, role: role.value }, pins.take()));
        if (r.gone) return;
        if (!r.ok) return addMsg.show('error', r.message);
        staffScreen('Account ' + r.j.staffId + ' was added.');
      }), h('div', { class: 'fields' }, field('Name', name), field('Role', role), pins.nodes), addMsg, h('div', { class: 'actions' }, submit('Add account')))
    ];
  });
}

function aiLogScreen(page) {
  load('ailog', 'AI log', 'ai-log?page=' + page, j => j.total ? [
    table(null, ['Time', 'Reference', 'Input', 'Reply'], j.entries.map(e => [e.timestamp.replace('T', ' ').slice(0, 19), e.slipId, e.inputSummary,
      h('span', { style: 'white-space:pre-wrap' }, e.reply.split(';;').join('\n'))])),
    h('div', { class: 'actions' }, button('Newer entries', () => aiLogScreen(j.page - 1), '', { disabled: j.page <= 1 }),
      h('p', null, 'Page ' + j.page + ' of ' + j.pageCount + ' (' + j.total + ' entries)'),
      button('Older entries', () => aiLogScreen(j.page + 1), '', { disabled: j.page >= j.pageCount }))
  ] : h('p', null, 'The AI log is empty.'));
}

function integrityScreen() {
  load('integrity', 'File integrity', 'integrity', j => table(null, ['Data file', 'Valid lines', 'Skipped lines'], j.files.map(f => [h('strong', null, f.file), f.valid, f.skipped])));
}

function configScreen() {
  load('config', 'Configuration', 'config', j => [
    h('p', null, 'Read only. Secret values are hidden.'),
    j.settings.length ? defs(j.settings.map(s => [s.key, s.value])) : h('p', null, 'config.txt has no settings.')
  ]);
}

loginScreen();
