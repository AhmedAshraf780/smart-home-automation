const puppeteer = require('puppeteer');
(async () => {
  const email = process.env.TEST_OWNER_EMAIL;
  const password = process.env.TEST_OWNER_PASSWORD;
  if (!email || !password) throw new Error('Owner credentials were not supplied locally.');
  const browser = await puppeteer.launch({ headless: true });
  const page = await browser.newPage();
  const errors = [];
  page.on('pageerror', e => errors.push(e.message));
  try {
    const login = await page.goto('http://localhost:8081/login', { waitUntil: 'networkidle2' });
    console.log('LOGIN_PAGE_HTTP=' + login.status());
    await page.type('form[action="/login"] input[name="email"]', email);
    await page.type('form[action="/login"] input[name="password"]', password);
    await Promise.all([
      page.waitForNavigation({ waitUntil: 'networkidle2' }),
      page.click('form[action="/login"] button')
    ]);
    console.log('AFTER_LOGIN_URL=' + page.url());
    console.log('DASHBOARD_HTTP=' + (await page.evaluate(() => document.readyState)));
    console.log('DASHBOARD_TITLE=' + await page.title());
    console.log('DASHBOARD_HEADER=' + (await page.$eval('header h1', e => e.textContent.trim()).catch(() => 'MISSING')));
    console.log('OWNER_BADGE=' + await page.$eval('.userbox b', e => e.textContent.trim()).catch(() => 'MISSING'));
    const sections = await page.$$eval('main section.panel h2', els => els.map(e => e.textContent.trim()));
    console.log('DASHBOARD_SECTIONS=' + JSON.stringify(sections));
    const forms = await page.$$eval('main section.panel form', els => els.map(f => ({ action:f.getAttribute('action'), method:f.method })));
    console.log('DASHBOARD_FORMS=' + forms.length);
    console.log('FORM_ACTIONS=' + JSON.stringify([...new Set(forms.map(f => f.action))]));
    console.log('PAGE_ERRORS=' + JSON.stringify(errors));
    console.log('DASHBOARD_CHECK=' + (page.url().endsWith('/') && sections.length >= 7 ? 'PASS' : 'FAIL'));
  } finally {
    await browser.close();
  }
})().catch(e => { console.error('BROWSER_TEST_ERROR=' + e.message); process.exit(1); });
