// Captures real, authenticated screenshots of the running app for the in-app Guide.
// Drives the installed Google Chrome (channel: 'chrome'); injects a valid session
// (token + user) into localStorage before the app loads, then screenshots each page.
//
// Usage (dev stack running + the `example` seeder applied): node capture.mjs
// Env overrides: APP_BASE, API_BASE, SHOTS_DIR (the same variable build-guide.mjs
// reads), GUIDE_ADMIN_USER / GUIDE_ADMIN_PASS, GUIDE_READER_PASS, GUIDE_EDITOR_PASS.
// The PNGs feed build-guide.mjs (repo root), which assembles the guide seed packages.
import { chromium } from 'playwright';
import fs from 'node:fs';

const BASE = process.env.APP_BASE || 'http://localhost:5173';
const API = process.env.API_BASE || 'http://localhost:3001/api';
const OUT = process.env.SHOTS_DIR || '/tmp/guide-shots';
fs.mkdirSync(OUT, { recursive: true });

async function login(username, password) {
  const r = await fetch(`${API}/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  });
  const d = await r.json();
  return {
    token: d.token,
    user: { id: d.id, username: d.username, email: d.email, role: d.role, parent: d.parent },
  };
}

// Resolve the ids to screenshot from the live (example-seeded) data so the script stays
// valid across re-seeds — ids are random UUIDs that change on every seed. Prefer a
// content-rich regular post; the HABIT and QUIZ errands are picked by kind.
async function listItems(path, token) {
  const r = await fetch(`${API}${path}`, { headers: { Authorization: `Bearer ${token}` } });
  const d = await r.json();
  return d.items || d || [];
}
const admin = await login(
  process.env.GUIDE_ADMIN_USER || 'admin',
  process.env.GUIDE_ADMIN_PASS || 'changeme',
);
const posts = (await listItems('/post?size=100', admin.token)).filter(
  (p) => !/How to Study/i.test(p.title || ''),
);
const richest = [...posts].sort(
  (a, b) => (b.body || b.content || '').length - (a.body || a.content || '').length,
);
const POST = posts.find((p) => /why does the sky/i.test(p.title || '')) || richest[0] || posts[0];
const errands = await listItems('/errand?size=100', admin.token);
const HABIT = errands.find((e) => (e.kind || e.type) === 'HABIT') || errands[0];
const QUIZ = errands.find((e) => (e.kind || e.type) === 'QUIZ') || errands[0];
if (!POST || !HABIT || !QUIZ)
  throw new Error('Could not resolve POST/HABIT/QUIZ ids from the live data');
const POST_ID = POST.id;
const HABIT_ID = HABIT.id;
const QUIZ_ID = QUIZ.id;
console.log('screenshot targets ->', { POST_ID, HABIT_ID, QUIZ_ID });

const plans = [
  {
    name: 'reader',
    user: 'reader',
    pass: process.env.GUIDE_READER_PASS || 'changeme',
    pages: [
      ['home', '/'],
      ['post', `/posts/${POST_ID}`],
      ['schedule', '/schedule'],
      ['favorites', '/favorites'],
      ['search', '/search'],
      ['settings', '/settings'],
    ],
  },
  {
    name: 'editor',
    user: 'parent1',
    pass: process.env.GUIDE_EDITOR_PASS || 'changeme',
    pages: [
      ['errands', '/errands'],
      ['errand-habit', `/errands/${HABIT_ID}`],
      ['errand-quiz', `/errands/${QUIZ_ID}`],
      ['quiz-list', '/quiz'],
      ['new-post', '/posts/new'],
    ],
  },
  {
    name: 'admin',
    user: process.env.GUIDE_ADMIN_USER || 'admin',
    pass: process.env.GUIDE_ADMIN_PASS || 'changeme',
    pages: [
      ['admin', '/admin'],
      ['users', '/admin/users'],
      ['logs', '/admin/logs'],
      ['seeds', '/admin/seeds'],
      ['subjects', '/admin/subjects'],
    ],
  },
];

const browser = await chromium.launch({ channel: 'chrome', headless: true });

// 1) The unauthenticated login screen (fresh context, no session).
{
  const ctx = await browser.newContext({
    viewport: { width: 1280, height: 860 },
    deviceScaleFactor: 2,
  });
  const page = await ctx.newPage();
  await page.goto(BASE + '/', { waitUntil: 'networkidle', timeout: 30000 }).catch(() => {});
  await page.waitForTimeout(600);
  await page.screenshot({ path: `${OUT}/login.png` });
  console.log('OK  login');
  await ctx.close();
}

for (const plan of plans) {
  const { token, user } = await login(plan.user, plan.pass);
  const ctx = await browser.newContext({
    viewport: { width: 1360, height: 900 },
    deviceScaleFactor: 2,
  });
  await ctx.addInitScript(
    ({ t, u }) => {
      localStorage.setItem('token', t);
      localStorage.setItem('user', u);
    },
    { t: token, u: JSON.stringify(user) },
  );
  const page = await ctx.newPage();
  for (const [label, path] of plan.pages) {
    try {
      await page.goto(BASE + path, { waitUntil: 'networkidle', timeout: 30000 }).catch(() => {});
      await page.waitForTimeout(900); // let client-side rendering (diagrams, lists) settle
      const file = `${OUT}/${plan.name}__${label}.png`;
      await page.screenshot({ path: file });
      const kb = Math.round(fs.statSync(file).size / 1024);
      console.log(`OK  ${plan.name}/${label}  (${kb} kB)`);
    } catch (e) {
      console.log(`ERR ${plan.name}/${label}: ${String(e.message).slice(0, 90)}`);
    }
  }
  await ctx.close();
}

await browser.close();
console.log('DONE ->', OUT);
