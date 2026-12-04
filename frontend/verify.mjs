// Quick role-based smoke check: loads key pages as READER / EDITOR / ADMIN and
// prints each page's title + first text. Run against the dev stack with dev
// credentials; the matrix below is environment-specific (adjust freely).
import { chromium } from 'playwright';
const BASE = process.env.APP_BASE || 'http://localhost:5173';
const API = process.env.API_BASE || 'http://localhost:3001/api';
async function login(u, p) {
  const d = await (
    await fetch(`${API}/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username: u, password: p }),
    })
  ).json();
  return {
    token: d.token,
    user: { id: d.id, username: d.username, email: d.email, role: d.role, parent: d.parent },
  };
}
const checks = [
  ['reader', 'reader', process.env.GUIDE_READER_PASS || 'changeme', '/'],
  // The post id below is a placeholder — swap it for one that exists in your dev DB:
  [
    'reader',
    'reader',
    process.env.GUIDE_READER_PASS || 'changeme',
    '/posts/00000000-0000-4000-8000-000000000000',
  ],
  ['editor', 'parent1', process.env.GUIDE_EDITOR_PASS || 'changeme', '/errands'],
  [
    'admin',
    process.env.GUIDE_ADMIN_USER || 'admin',
    process.env.GUIDE_ADMIN_PASS || 'changeme',
    '/admin',
  ],
];
const browser = await chromium.launch({ channel: 'chrome', headless: true });
for (const [tag, u, p, path] of checks) {
  const { token, user } = await login(u, p);
  const ctx = await browser.newContext({ viewport: { width: 1360, height: 900 } });
  await ctx.addInitScript(
    ({ t, us }) => {
      localStorage.setItem('token', t);
      localStorage.setItem('user', us);
    },
    { t: token, us: JSON.stringify(user) },
  );
  const page = await ctx.newPage();
  await page.goto(BASE + path, { waitUntil: 'networkidle', timeout: 30000 }).catch(() => {});
  await page.waitForTimeout(700);
  const title = await page.title();
  const text = (
    await page.evaluate(() => document.body.innerText.replace(/\s+/g, ' ').trim())
  ).slice(0, 150);
  console.log(`${tag} ${path}\n  title="${title}"\n  text="${text}"\n`);
  await ctx.close();
}
await browser.close();
