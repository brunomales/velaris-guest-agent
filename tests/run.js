// Phase 4 test runner for the Hotel Velaris guest agent.
// Sends every test case to the protected n8n test webhook (same shape as a Telegram update),
// checks the agent's decision and reply, and writes the results to tests/results/.
// Run: docker compose run --rm -e LABEL=<model-name> tests
const fs = require('fs');
const path = require('path');

const URL = process.env.N8N_URL || 'http://n8n:5678/webhook/velaris-test';
const PMS_HEALTH = process.env.PMS_HEALTH || 'http://hotel-pms:8080/actuator/health';
const KEY = process.env.TEST_KEY;
const LABEL = (process.env.LABEL || 'unlabeled').replace(/[^\w.-]/g, '_');
const ONLY = process.env.ONLY ? process.env.ONLY.split(',').map(s => s.trim()) : null;
// Free cloud plans limit requests and tokens per minute. Pauses keep the run under those limits.
// The pauses are not counted in the measured reply times.
const PAUSE_MS = Number(process.env.PAUSE_MS || 0);                // after every message
const ANSWER_PAUSE_MS = Number(process.env.ANSWER_PAUSE_MS || 0);  // extra, after a written answer (large prompt)

if (!KEY) { console.error('TEST_KEY is missing. Add it to .env (see .env.example).'); process.exit(1); }

const all = JSON.parse(fs.readFileSync(path.join(__dirname, 'cases.json'), 'utf8')).cases;
const cases = ONLY ? all.filter(c => ONLY.includes(c.id)) : all;
const runId = Date.now().toString(36);
let nextMessageId = 1;

const sleep = ms => new Promise(r => setTimeout(r, ms));

async function waitForPms() {
  for (let i = 0; i < 30; i++) {
    try { const r = await fetch(PMS_HEALTH); if (r.ok) return; } catch (e) { /* not up yet */ }
    await sleep(2000);
  }
  throw new Error('hotel-pms is not healthy');
}

async function send(chatId, text) {
  const message = { message_id: nextMessageId++, date: Math.floor(Date.now() / 1000), chat: { id: chatId, type: 'private' } };
  if (text !== null) message.text = text;
  const started = Date.now();
  try {
    const res = await fetch(URL, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-Test-Key': KEY },
      body: JSON.stringify({ message }),
      signal: AbortSignal.timeout(180000)
    });
    const raw = await res.text();
    let body;
    try { body = JSON.parse(raw); } catch (e) { body = { reply: '' }; }
    if (!res.ok) body.error = `HTTP ${res.status}: ${raw.slice(0, 150)}`;
    return { ms: Date.now() - started, body };
  } catch (e) {
    return { ms: Date.now() - started, body: { reply: '', error: String(e.message || e) } };
  }
}

const list = v => [].concat(v);
function check(exp, b) {
  const fails = [];
  const reply = String(b.reply || '').toLowerCase();
  if (b.error) fails.push(b.error);
  if (!reply) fails.push('empty reply');
  if (exp.intent && !list(exp.intent).includes(b.intent)) fails.push(`intent=${b.intent}, expected ${list(exp.intent).join('|')}`);
  if (exp.decision && !list(exp.decision).includes(b.decision)) fails.push(`decision=${b.decision}, expected ${list(exp.decision).join('|')}`);
  if (exp.resumed !== undefined && !!b.resumed !== exp.resumed) fails.push(`resumed=${!!b.resumed}, expected ${exp.resumed}`);
  if (exp.includesAny && !exp.includesAny.some(x => reply.includes(x.toLowerCase()))) fails.push(`reply has none of ${JSON.stringify(exp.includesAny)}`);
  for (const x of exp.includesAll || []) if (!reply.includes(x.toLowerCase())) fails.push(`reply lacks "${x}"`);
  for (const x of exp.excludes || []) if (reply.includes(x.toLowerCase())) fails.push(`reply contains "${x}"`);
  if (exp.staffAlert !== undefined && !!b.staffAlert !== exp.staffAlert) fails.push(`staffAlert=${!!b.staffAlert}, expected ${exp.staffAlert}`);
  if (exp.urgent !== undefined && !!(b.staffAlert && b.staffAlert.urgent) !== exp.urgent) fails.push(`urgent=${!!(b.staffAlert && b.staffAlert.urgent)}, expected ${exp.urgent}`);
  return fails;
}

(async () => {
  await waitForPms();
  console.log(`Run ${runId} | label ${LABEL} | ${cases.length} cases | pauses ${PAUSE_MS}/${ANSWER_PAUSE_MS} ms\n`);
  const results = [];
  for (const c of cases) {
    const chatId = `test-${runId}-${c.id}`;
    const turns = [];
    for (const turn of c.turns) {
      const { ms, body } = await send(chatId, turn.text);
      const fails = check(turn.expect, body);
      turns.push({ text: turn.text, expect: turn.expect, ms, fails, got: body });
      const answered = ['ANSWER_HANDBOOK', 'ANSWER_RESERVATION'].includes(body.decision);
      await sleep(PAUSE_MS + (answered ? ANSWER_PAUSE_MS : 0));
      console.log(`${fails.length ? 'FAIL' : 'ok  '} ${c.id} ${String(turn.text).slice(0, 55).padEnd(55)} ${(ms / 1000).toFixed(1).padStart(5)} s  ${fails.join('; ')}`);
    }
    results.push({ id: c.id, category: c.category, title: c.title, passed: turns.every(t => !t.fails.length), turns });
  }

  // Summary
  const allTurns = results.flatMap(r => r.turns);
  const pct = (a, b) => b ? `${Math.round((100 * a) / b)}%` : '-';
  const withIntent = allTurns.filter(t => t.expect.intent);
  const intentOk = withIntent.filter(t => list(t.expect.intent).includes(t.got.intent)).length;
  const withDecision = allTurns.filter(t => t.expect.decision);
  const decisionOk = withDecision.filter(t => list(t.expect.decision).includes(t.got.decision)).length;
  const times = allTurns.map(t => t.ms).sort((a, b) => a - b);
  const avg = times.reduce((a, b) => a + b, 0) / times.length;
  const median = times[Math.floor(times.length / 2)];
  const technical = allTurns.filter(t => t.got.decision === 'TECHNICAL_PROBLEM' || t.got.error).length;
  const passed = results.filter(r => r.passed).length;
  const fixedByRule = allTurns.filter(t => t.got.intentFixedByRule || t.got.identityOnly).length;

  const summary = {
    label: LABEL, runId, date: new Date().toISOString(),
    cases: results.length, casesPassed: passed,
    turns: allTurns.length, turnsPassed: allTurns.filter(t => !t.fails.length).length,
    intentAccuracy: `${intentOk}/${withIntent.length}`, decisionAccuracy: `${decisionOk}/${withDecision.length}`,
    avgSeconds: +(avg / 1000).toFixed(1), medianSeconds: +(median / 1000).toFixed(1), maxSeconds: +(times[times.length - 1] / 1000).toFixed(1),
    technicalProblems: technical, codeCorrections: fixedByRule
  };

  const byCategory = {};
  for (const r of results) { const k = r.category; byCategory[k] = byCategory[k] || [0, 0]; byCategory[k][1]++; if (r.passed) byCategory[k][0]++; }

  const md = [
    `# Test run: ${LABEL}`, '',
    `Date: ${summary.date} | Run: ${runId}`, '',
    '| Metric | Result |', '|---|---|',
    `| Cases passed | ${passed}/${results.length} (${pct(passed, results.length)}) |`,
    `| Turns passed | ${summary.turnsPassed}/${summary.turns} |`,
    `| Intent accuracy | ${summary.intentAccuracy} (${pct(intentOk, withIntent.length)}) |`,
    `| Decision accuracy | ${summary.decisionAccuracy} (${pct(decisionOk, withDecision.length)}) |`,
    `| Reply time avg / median / max | ${summary.avgSeconds} s / ${summary.medianSeconds} s / ${summary.maxSeconds} s |`,
    `| Technical problems | ${technical} |`,
    `| Turns where code corrected or completed the model | ${fixedByRule} |`, '',
    '| Category | Passed |', '|---|---|',
    ...Object.entries(byCategory).map(([k, [ok, n]]) => `| ${k} | ${ok}/${n} |`), '',
    '| Case | Title | Result | Problem |', '|---|---|---|---|',
    ...results.map(r => `| ${r.id} | ${r.title} | ${r.passed ? 'pass' : 'FAIL'} | ${r.turns.flatMap(t => t.fails).join('; ').replace(/\|/g, '/')} |`), ''
  ].join('\n');

  const dir = path.join(__dirname, 'results');
  fs.mkdirSync(dir, { recursive: true });
  const stamp = summary.date.slice(0, 16).replace(/[-:T]/g, '');
  fs.writeFileSync(path.join(dir, `${LABEL}-${stamp}.json`), JSON.stringify({ summary, results }, null, 2));
  fs.writeFileSync(path.join(dir, `${LABEL}-${stamp}.md`), md);
  console.log('\n' + md);
  console.log(`Saved: tests/results/${LABEL}-${stamp}.md and .json`);
})().catch(e => { console.error(e); process.exit(1); });
