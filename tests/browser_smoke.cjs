const { chromium } = require('playwright');
const assert = require('node:assert/strict');
(async () => {
  const browser = await chromium.launch({ channel: 'chrome', headless: true });
  try {
    const page = await browser.newPage();
    const errors = [];
    page.on('pageerror', error => errors.push(error.message));
    await page.goto('http://127.0.0.1:' + (process.env.VOICEGUARD_TEST_PORT || '8080'));
    await page.locator('#cards .card').first().waitFor();
    const total = await page.evaluate(async () => (await (await fetch('/api/v1/metrics')).json()).total);
    assert.equal(await page.locator('#cards strong').first().textContent(),total.toLocaleString('en-US'));
    await page.locator('#open-submit').click();
    await page.locator('#sample').selectOption('1');
    await page.locator('#file').setInputFiles({ name:'oversized.json', mimeType:'application/json', buffer:Buffer.alloc(1048577) });
    await page.getByText('Maximum upload is 1 MiB.').waitFor();
    assert.equal(await page.locator('#input').inputValue(),'');
    await page.locator('#sample').selectOption('1');
    await page.locator('#send').click();
    await page.locator('#submission-result').getByText('FAIL',{exact:true}).waitFor();
    await page.locator('#submit [data-close]').click();
    await page.getByRole('link',{name:'Audit ledger'}).click();
    await page.locator('#query').fill('demo-followup');
    await page.locator('#ledger').getByRole('button',{name:'demo-followup'}).click();
    assert.match(await page.locator('#evidence').innerText(),/turns 1, 2/);
    await page.locator('#detail [data-close]').click();
    await page.getByRole('link',{name:'Policy catalog'}).click();
    await page.locator('#catalog').getByText('CREDENTIAL',{exact:true}).waitFor();
    await page.getByRole('link',{name:'Benchmarks'}).click();
    await page.locator('#runs tbody tr').first().waitFor();
    const runs = await page.evaluate(async () => (await (await fetch('/api/v1/benchmarks')).json()).runs.length);
    assert.equal(await page.locator('#runs tbody tr').count(),runs);
    await page.setViewportSize({width:390,height:844});
    await page.getByRole('link',{name:'Overview'}).click();
    assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth));
    assert.deepEqual(errors,[]);
    console.log('Browser passed: real totals, sample submission, search, highlighted evidence, catalog, recorded benchmark rows, mobile bounds.');
  } finally {await browser.close();}
})().catch(error => {console.error(error);process.exitCode=1;});
