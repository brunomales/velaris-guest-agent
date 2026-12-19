// Staff dashboard for the Velaris guest agent.
// Reads /dashboard/api/overview every few seconds. All text from the server is inserted with
// textContent (never innerHTML), so nothing a guest or a model wrote can run as code here.
'use strict';

const REFRESH_MS = 5000;
const TZ = 'Europe/Zagreb';
let openRequestId = null;

// ---------- small helpers ----------

function el(tag, attrs, ...children) {
  const node = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v == null) continue;
    if (k === 'class') node.className = v;
    else if (k.startsWith('on')) node.addEventListener(k.slice(2), v);
    else node.setAttribute(k, v);
  }
  for (const c of children.flat()) {
    if (c == null) continue;
    node.append(c instanceof Node ? c : document.createTextNode(String(c)));
  }
  return node;
}

const $ = id => document.getElementById(id);
const time = iso => iso ? new Date(iso).toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit', timeZone: TZ }) : '';
const minutes = m => m < 1 ? 'just now' : m < 60 ? `${m} min` : `${Math.floor(m / 60)} h ${m % 60} min`;
const words = s => String(s || '').toLowerCase().replace(/_/g, ' ');

function fill(tbody, rows, colspan, emptyText) {
  tbody.replaceChildren(...(rows.length ? rows : [el('tr', {}, el('td', { colspan, class: 'empty' }, emptyText))]));
}

async function api(path, options) {
  const res = await fetch(path, Object.assign({ headers: { 'Content-Type': 'application/json' } }, options));
  if (res.status === 401) {                         // session ended -> back to the sign-in page
    location.replace('/dashboard/login.html');
    throw new Error('LOGIN_REQUIRED');
  }
  const body = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(body.error || `HTTP ${res.status}`);
  return body;
}

// ---------- labels ----------

const DECISIONS = {
  ANSWER_HANDBOOK: ['Answered from handbook', 'b-green'],
  ANSWER_RESERVATION: ['Answered from booking', 'b-green'],
  EXECUTE: ['Done by agent', 'b-green'],
  REQUEST_APPROVAL: ['Asked staff', 'b-amber'],
  ESCALATE: ['Passed to staff', 'b-amber'],
  ESCALATE_URGENT: ['Urgent to staff', 'b-red'],
  REFUSE: ['Refused', 'b-grey'],
  REFUSED_TOLD: ['Refused, staff told', 'b-amber'],
  ASK_IDENTITY: ['Asked for identity', 'b-grey'],
  IDENTITY_CONFIRMED: ['Identity confirmed', 'b-grey'],
  IDENTITY_FAILED: ['Identity not confirmed', 'b-amber'],
  LOCKED: ['Locked (2 failed checks)', 'b-red'],
  ASK_DETAILS: ['Asked for details', 'b-grey'],
  SUCCESS: ['Success', 'b-green'],
  APPROVED: ['Approved', 'b-green'],
  REJECTED: ['Rejected', 'b-grey'],
  PENDING_APPROVAL: ['Waiting for staff', 'b-amber'],
  REJECTED_BY_RULE: ['Refused by rule', 'b-grey'],
  DUPLICATE_IGNORED: ['Duplicate ignored', 'b-grey'],
  FAILED: ['Failed', 'b-amber'],
  SENT: ['Reply sent', 'b-green'],
  NOT_SENT: ['Reply not delivered', 'b-red'],
  HANDLED: ['Handled', 'b-green'],
  DONE: ['Done', 'b-green'],
};
const badge = code => {
  const [label, cls] = DECISIONS[code] || [words(code), 'b-grey'];
  return el('span', { class: `badge ${cls}` }, label);
};
const staffBadge = e => e.urgent ? badge('ESCALATE_URGENT')
  : e.staffAlert && e.outcome === 'REFUSE' ? badge('REFUSED_TOLD') : badge(e.outcome);
const TYPES = { LATE_CHECKOUT: 'Late check-out', HOUSEKEEPING: 'Housekeeping', PET: 'Dog registration',
  EARLY_CHECKIN: 'Early check-in', AIRPORT_TRANSFER: 'Airport transfer', TABLE_OR_SPA_BOOKING: 'Table or spa booking' };
// Test labels as written by tests/run.js -> the setups in tests/results/COMPARISON.md
const setupName = label => /^C-/.test(label) ? 'C · DeepSeek triage and answers'
  : /^B-/.test(label) ? 'B · local triage, DeepSeek answers'
  : /^qwen/.test(label) ? 'A · local qwen3 4B' : label;
const booking = e => [e.reservationId || 'not verified', e.conversation ? ` · ${e.conversation}` : ''].join('');

// ---------- overview ----------

function renderOverview(o) {
  $('subtitle').textContent = `Hotel Velaris · ${new Date(o.today + 'T12:00:00').toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' })} · updates every ${REFRESH_MS / 1000} s`;
  $('kpi-inhouse').textContent = o.inHouse;
  $('kpi-rooms').textContent = `of ${o.rooms} rooms`;
  $('kpi-pending').textContent = o.pendingCount;
  $('kpi-oldest').textContent = o.pending.length ? `oldest ${minutes(o.pending[0].waitingMinutes)}` : 'nothing waiting';
  $('kpi-housekeeping').textContent = o.openHousekeeping;
  $('kpi-staff').textContent = o.passedToStaffToday;
  $('kpi-staff').className = o.passedToStaffToday > 0 ? 'kpi-value redtext' : 'kpi-value';
  // Colour only where someone has to act: the sections turn yellow / red when they hold items.
  attention('approvals', 'pending-chip', o.pending.length);
  attention('staff', 'staff-chip', o.passedToStaff.length);

  fill($('pending-body'), o.pending.map(q => el('tr', { class: 'clickable', onclick: () => openDetail(q.id) },
    el('td', {}, el('strong', {}, TYPES[q.type] || words(q.type)), q.source === 'mcp' ? el('span', { class: 'src' }, 'via MCP') : null),
    el('td', {}, `${q.guestName} · room ${q.roomNumber}`, q.vip ? el('span', { class: 'vip' }, 'VIP') : null),
    el('td', {}, q.type === 'LATE_CHECKOUT' ? q.details : `${q.requestedTime ? `at ${q.requestedTime} · ` : ''}${(q.details || '').slice(0, 70)}${(q.details || '').length > 70 ? '…' : ''}`),
    el('td', {}, minutes(q.waitingMinutes)),
    el('td', {}, el('button', { type: 'button', class: 'review', onclick: e => { e.stopPropagation(); openDetail(q.id); }, 'aria-label': `Review request ${q.id}` }, 'Review')),
  )), 5, 'Nothing is waiting for approval.');

  $('hk-chip').hidden = o.housekeeping.length === 0;
  $('hk-chip').textContent = o.housekeeping.length;
  fill($('hk-body'), o.housekeeping.map(q => el('tr', {},
    el('td', {}, q.roomNumber),
    el('td', {}, q.guestName, q.vip ? el('span', { class: 'vip' }, 'VIP') : null),
    el('td', {}, words(q.details)),
    el('td', {}, minutes(q.waitingMinutes)),
    el('td', {}, el('button', { type: 'button', class: 'done-btn', onclick: ev => markDone(q.id, ev.currentTarget), 'aria-label': `Mark housekeeping for room ${q.roomNumber} as done` }, 'Mark done')),
  )), 5, 'No open housekeeping requests.');

  fill($('staff-body'), o.passedToStaff.map(e => el('tr', { class: 'clickable-red', onclick: () => openEscalation(e.id) },
    el('td', {}, time(e.time)),
    el('td', {}, booking(e)),
    el('td', { class: 'mono' }, e.intent || ''),
    el('td', {}, staffBadge(e)),
    el('td', {}, el('button', { type: 'button', class: 'respond', onclick: ev => { ev.stopPropagation(); openEscalation(e.id); }, 'aria-label': `Respond to item ${e.id}` }, 'Respond')),
  )), 5, 'Nothing open. Everything passed to staff has been handled.');

  fill($('log-body'), o.log.map(e => {
    const agent = e.action === 'AGENT_DECISION';
    return el('tr', {},
      el('td', { class: 'mono' }, time(e.time)),
      el('td', {}, booking(e)),
      el('td', { class: 'mono' }, agent ? (e.intent || '') : words(e.action)),
      el('td', {}, agent ? staffBadge(e) : badge(e.outcome)),
      el('td', {}, agent ? (e.category || '') : e.actor),
    );
  }), 5, 'No agent activity yet.');

  fill($('guests-body'), o.guests.map(g => el('tr', {},
    el('td', {}, g.room),
    el('td', {}, g.name, g.vip ? el('span', { class: 'vip' }, 'VIP') : null),
    el('td', {}, g.departureRelative),
    el('td', {}, g.checkoutTime),
  )), 4, 'No guests in house.');

  renderTests(o.tests);
}

async function markDone(id, button) {
  button.disabled = true;
  try {
    await api(`/dashboard/api/requests/${id}/done`, { method: 'POST' });
    refresh();
  } catch (e) {
    button.disabled = false;
    alertStatus(`Could not mark as done: ${e.message}`);
  }
}

function attention(sectionId, chipId, count) {
  $(sectionId).classList.toggle('attention', count > 0);
  $(chipId).hidden = count === 0;
  $(chipId).textContent = count;
}

function renderTests(runs) {
  if (!runs.length) {
    $('tests-list').replaceChildren(el('p', { class: 'muted small' }, 'No test results found.'));
    return;
  }
  const latest = runs[0];
  const perLabel = new Map();
  for (const r of runs) if (!perLabel.has(r.label)) perLabel.set(r.label, r);   // newest first
  $('tests-list').replaceChildren(...[...perLabel.values()].map(r => {
    const pct = r.cases ? Math.round(100 * r.casesPassed / r.cases) : 0;
    return el('div', {},
      el('div', { class: 'bar-line' }, el('span', {}, setupName(r.label), r === latest ? ' (in use)' : ''), el('strong', {}, `${r.casesPassed}/${r.cases} · median ${r.medianSeconds} s`)),
      el('div', { class: `bar${r === latest ? ' best' : ''}`, role: 'img', 'aria-label': `${pct}% passed` }, el('div', { style: `width:${pct}%` })),
    );
  }));
}

async function refresh() {
  try {
    renderOverview(await api('/dashboard/api/overview'));
    $('status').className = 'status ok';
    $('status-text').textContent = `Hotel system online · ${time(new Date().toISOString())}`;
  } catch (e) {
    $('status').className = 'status err';
    $('status-text').textContent = `Hotel system not reachable (${e.message})`;
  }
}

// ---------- request detail (drawer) ----------

const CHECK_OK = '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="#1E6B3A" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M5 12l5 5L20 7"/></svg>';
const CHECK_NO = '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="#A12B2B" stroke-width="2.4" stroke-linecap="round" aria-hidden="true"><path d="M6 6l12 12M18 6L6 18"/></svg>';

function icon(ok) {
  const span = el('span', {});
  span.innerHTML = ok ? CHECK_OK : CHECK_NO;   // fixed markup, no server data
  return span.firstChild;
}

async function openDetail(id) {
  openRequestId = id;
  $('d-result').textContent = '';
  $('d-result').className = 'result';
  $('d-note').value = '';
  try {
    renderDetail(await api(`/dashboard/api/requests/${id}`));
    $('backdrop').hidden = false;
    $('drawer').hidden = false;
    $('d-close').focus();
  } catch (e) {
    alertStatus(`Could not open request: ${e.message}`);
  }
}

function renderDetail(d) {
  const q = d.request;
  const waiting = q.status === 'PENDING_APPROVAL';
  $('d-eyebrow').textContent = `${TYPES[q.type] || words(q.type)} · ${waiting ? `waiting ${minutes(q.waitingMinutes)}` : words(q.status)}`;
  $('d-title').textContent = q.type === 'LATE_CHECKOUT'
    ? `${q.guestName} asks to check out at ${q.requestedTime}`
    : q.type === 'HOUSEKEEPING' ? `${q.guestName}: ${words(q.details)}`
    : `${TYPES[q.type]} for ${q.guestName}${q.requestedTime ? ` at ${q.requestedTime}` : ''}`;
  $('d-words').hidden = q.type === 'LATE_CHECKOUT' || q.type === 'HOUSEKEEPING' || !q.details;
  $('d-words-text').textContent = q.details || '';
  $('d-meta').textContent = [`Room ${q.roomNumber}`, d.roomType, `departure ${d.departureRelative}`,
    d.breakfastIncluded ? 'breakfast included' : 'no breakfast', d.channel, d.ratePlan,
    d.price ? `price ${d.price}` : null, q.vip ? 'VIP' : null,
    q.source === 'mcp' ? 'requested by another AI agent through MCP' : null].filter(Boolean).join(' · ');
  $('d-checks').replaceChildren(...d.checks.map(c => c.info
    ? el('li', { class: 'info' }, el('span', { class: 'info-icon', 'aria-hidden': 'true' }, 'i'), c.label)
    : el('li', {}, icon(c.ok), c.label)));
  $('d-rule').textContent = `Rule: ${d.rule} · request #${q.id}`;
  $('d-actions').hidden = !waiting;
  if (!waiting) {
    $('d-result').textContent = q.decidedBy ? `${words(q.status)} by ${q.decidedBy}${q.decisionNote ? ` · note: ${q.decisionNote}` : ''}` : '';
  }
  $('d-history').replaceChildren(...d.history.map(e => el('li', {},
    `${time(e.time)} · ${e.action === 'AGENT_DECISION' ? (e.intent || 'agent') : words(e.action)} → ${(DECISIONS[e.outcome] || [words(e.outcome)])[0]}`)));
}

async function decide(action) {
  const id = openRequestId;
  const buttons = [$('d-approve'), $('d-reject')];
  buttons.forEach(b => { b.disabled = true; });
  try {
    const r = await api(`/dashboard/api/requests/${id}/${action}`, {
      method: 'POST', body: JSON.stringify({ note: $('d-note').value.trim() || null }),
    });
    const d = await api(`/dashboard/api/requests/${id}`);
    renderDetail(d);
    const viaMcp = d && d.request && d.request.source === 'mcp';
    $('d-result').className = r.guestNotified || viaMcp ? 'result ok' : 'result err';
    $('d-result').textContent = `${words(r.status)}. ${r.guestNotified ? 'The guest was told in Telegram.'
      : viaMcp ? "The guest's agent sees the decision when it checks the request (MCP)."
      : 'The guest could NOT be told automatically: please contact them.'}`;
    refresh();
  } catch (e) {
    $('d-result').className = 'result err';
    $('d-result').textContent = e.message === 'ROOM_BOOKED_ON_DEPARTURE_DAY'
      ? 'Not possible any more: the room has been booked for the departure day.'
      : `Not possible: ${e.message}`;
  } finally {
    buttons.forEach(b => { b.disabled = false; });
  }
}

function closeDetail() {
  $('drawer').hidden = true;
  $('esc-drawer').hidden = true;
  $('backdrop').hidden = true;
  openRequestId = null;
  openEscalationId = null;
}

// ---------- items passed to staff (drawer) ----------

let openEscalationId = null;

async function openEscalation(id) {
  openEscalationId = id;
  $('e-result').textContent = '';
  $('e-result').className = 'result';
  $('e-text').value = '';
  try {
    renderEscalation(await api(`/dashboard/api/escalations/${id}`));
    $('backdrop').hidden = false;
    $('esc-drawer').hidden = false;
    $('e-text').focus();
  } catch (e) {
    alertStatus(`Could not open item: ${e.message}`);
  }
}

function renderEscalation(d) {
  const e = d.item;
  $('e-eyebrow').textContent = `${staffBadge(e).textContent} · ${time(e.time)}${d.handled ? ' · handled' : ''}`;
  const topic = words(e.intent) || 'message';
  $('e-title').textContent = `${topic.charAt(0).toUpperCase()}${topic.slice(1)} · ${d.guestName ? `${d.guestName}, room ${d.roomNumber}` : 'guest not verified'}`;
  $('e-meta').textContent = [e.reservationId, d.vip ? 'VIP' : null, `conversation ${e.conversation || ''}`, `rule ${e.category || ''}`]
    .filter(Boolean).join(' · ');
  $('e-actions').hidden = d.handled;
  const hasMessage = Boolean(d.guestMessage);
  $('e-message-box').hidden = !hasMessage;
  $('e-no-message').hidden = hasMessage;
  if (hasMessage) {
    $('e-message').textContent = d.guestMessage;
    $('e-message-note').textContent = `Card and IBAN numbers are masked. Kept until ${new Date(d.messageExpiresAt)
      .toLocaleDateString('en-GB', { day: 'numeric', month: 'long', year: 'numeric', timeZone: TZ })}, then deleted automatically.`;
  }
  $('e-replies').replaceChildren(...(d.replies.length
    ? d.replies.map(r => el('li', {}, `${time(r.time)} · ${String(r.by).replace(/^staff:/, '')}: ${r.text}${r.delivered ? '' : ' (not delivered)'}`))
    : [el('li', {}, 'No replies yet.')]));
}

async function escalationAction(path, body) {
  const id = openEscalationId;
  const buttons = [$('e-send-close'), $('e-send'), $('e-handled')];
  buttons.forEach(b => { b.disabled = true; });
  try {
    const r = await api(`/dashboard/api/escalations/${id}/${path}`, { method: 'POST', body: body ? JSON.stringify(body) : null });
    renderEscalation(await api(`/dashboard/api/escalations/${id}`));
    $('e-text').value = '';
    const sentText = body ? (r.guestNotified ? 'Reply sent to the guest in Telegram. ' : 'The reply could NOT be delivered: please contact the guest. ') : '';
    $('e-result').className = body && !r.guestNotified ? 'result err' : 'result ok';
    $('e-result').textContent = sentText + (r.handled ? 'Marked as handled.' : 'Still open.');
    refresh();
  } catch (e) {
    $('e-result').className = 'result err';
    $('e-result').textContent = e.message === 'EMPTY_REPLY' ? 'Please write a reply first.' : `Not possible: ${e.message}`;
  } finally {
    buttons.forEach(b => { b.disabled = false; });
  }
}

function alertStatus(text) {
  $('status').className = 'status err';
  $('status-text').textContent = text;
}

$('d-approve').addEventListener('click', () => decide('approve'));
$('d-reject').addEventListener('click', () => decide('reject'));
$('d-close').addEventListener('click', closeDetail);
$('e-close').addEventListener('click', closeDetail);
$('e-send-close').addEventListener('click', () => escalationAction('reply', { text: $('e-text').value, markHandled: true }));
$('e-send').addEventListener('click', () => escalationAction('reply', { text: $('e-text').value, markHandled: false }));
$('e-handled').addEventListener('click', () => escalationAction('handled', null));
$('backdrop').addEventListener('click', closeDetail);
document.addEventListener('keydown', e => { if (e.key === 'Escape' && (!$('drawer').hidden || !$('esc-drawer').hidden)) closeDetail(); });

$('signout').addEventListener('click', async () => {
  await fetch('/dashboard/api/logout', { method: 'POST' }).catch(() => {});
  location.replace('/dashboard/login.html');
});

api('/dashboard/api/me').then(me => {
  $('me').textContent = me.user;
  $('signout').hidden = !me.loginEnabled;
}).catch(() => {});

refresh();
setInterval(refresh, REFRESH_MS);
