// Browser test with the backend and map tiles mocked. Run: node tests/dashboard.e2e.js
const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert');
const { chromium } = require('playwright');

const web = path.join(__dirname, '..', 'web');
const types = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css' };
const server = http.createServer((req, res) => {
  const f = path.join(web, req.url.split('?')[0].replace(/\/$/, '/index.html'));
  if (!f.startsWith(web) || !fs.existsSync(f)) return res.writeHead(404).end();
  res.writeHead(200, { 'Content-Type': types[path.extname(f)] || 'text/plain' }).end(fs.readFileSync(f));
});

(async () => {
  await new Promise((r) => server.listen(0, '127.0.0.1', r));
  const base = `http://127.0.0.1:${server.address().port}/`;
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 390, height: 844 } });
  const errors = [];
  page.on('pageerror', (e) => errors.push(e.message));
  page.on('console', (m) => m.type() === 'error' && /Content Security|Refused/.test(m.text()) && errors.push(m.text()));
  let mode = 'live';
  const tile = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mN88x8AAsMB4mJ2f7UAAAAASUVORK5CYII=', 'base64');
  await page.route('https://tile.openstreetmap.org/**', (r) => r.fulfill({ body: tile, contentType: 'image/png' }));
  await page.route('**/rest/v1/rpc/get_location', (route) => {
    const cors = { 'access-control-allow-origin': '*', 'access-control-allow-headers': '*' };
    if (route.request().method() === 'OPTIONS') return route.fulfill({ status: 204, headers: cors });
    if (mode === 'down') return route.abort();
    if (route.request().postDataJSON().p_viewer_key !== 'good-key') return route.fulfill({ status: 403, headers: cors, body: '{}' });
    const age = mode === 'stale' ? 600 : 5;
    const t = new Date(Date.now() - age * 1000).toISOString();
    route.fulfill({ headers: cors, contentType: 'application/json', body: JSON.stringify({
      server_time: new Date().toISOString(), latitude: 30.0444, longitude: 31.2357,
      speed_mps: 10, accuracy_m: 8, recorded_at: t, received_at: t, gps_ok: true }) });
  });
  const text = (id) => page.textContent('#' + id);
  const badge = (re) => page.waitForFunction((s) => new RegExp(s).test(document.querySelector('#badge').textContent), re);
  const refresh = () => page.evaluate(() => window.dispatchEvent(new Event('online')));

  await page.goto(base);
  await page.fill('#key', 'bad-key');
  await page.click('#form button');
  await page.waitForFunction(() => /rejected/.test(document.querySelector('#login-error').textContent));
  assert(await page.isHidden('#app'), 'wrong key must not show data');

  await page.goto(base + '?signin#k=good-key');
  await badge('^Live$');
  assert(!page.url().includes('good-key'), 'key must be removed from the address bar');
  assert.equal(await text('lat'), '30.044400');
  assert.equal(await text('lon'), '31.235700');
  assert.equal(await text('speed'), '36 km/h');
  assert.equal(await page.getAttribute('#open', 'href'), 'https://www.google.com/maps/search/?api=1&query=30.0444,31.2357');
  assert.equal(await page.locator('#map path.leaflet-interactive').count(), 2);
  assert(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth), 'no sideways scroll');
  if (process.env.SCREENSHOT) await page.screenshot({ path: process.env.SCREENSHOT, fullPage: true });

  mode = 'stale';
  await refresh();
  await badge('STALE');
  assert.equal(await text('speed'), '—');

  mode = 'down';
  await refresh();
  await page.waitForFunction(() => /Cannot reach/.test(document.querySelector('#net').textContent));
  assert.equal(await text('lat'), '30.044400', 'last position stays visible');

  mode = 'live';
  await refresh();
  await badge('^Live$');
  assert.equal(await text('net'), '');
  assert.deepEqual(errors, []);
  console.log('dashboard e2e: all checks passed');
  await browser.close();
  server.close();
})().catch((e) => { console.error(e); process.exit(1); });
