import { test, expect } from '@playwright/test';
import { AxeBuilder } from '@axe-core/playwright';

const member = 'Synthetic Browser Member';
const trainer = 'Synthetic Browser Trainer';
const plan = 'Synthetic Browser Plan';
const button = (scope, name) => scope.getByRole('button', { name, exact: true });
const row = (scope, name) => scope.getByRole('row').filter({ hasText: name });
const recordAction = async (page, record, name) => {
  await record.click();
  await button(page.getByRole('group', { name: 'Selected record actions' }), name).click();
};
const nav = (page, name) => button(page.getByRole('navigation', { name: 'Workspace' }), name);
async function openReports(page) {
  await nav(page, 'Reports').click();
}
const select = async (locator, label) => {
  const value = await locator.getByRole('option', { name: label }).getAttribute('value');
  await locator.selectOption(value);
};

test('showcase loads at the Pages project path and links to the demo', async ({ page }) => {
  const problems = [];
  page.on('pageerror', error => problems.push(error.message));
  page.on('console', message => {
    if (message.type() === 'error') problems.push(message.text());
  });
  page.on('requestfailed', request => problems.push(request.url()));
  page.on('response', response => {
    if (response.status() >= 400) problems.push(response.url());
  });

  await page.goto('./');
  await page.keyboard.press('Tab');
  await expect(page.getByRole('link', { name: 'Skip to content' })).toBeFocused();
  await page.keyboard.press('Enter');
  await expect(page.getByRole('main')).toBeFocused();

  const walk = page.getByRole('group', { name: 'Choose a workflow' });
  for (const [name, asset] of [
    ['Members and trainers', 'members'], ['Subscriptions', 'memberships'],
    ['Daily operations', 'daily-schedule'], ['Business reports', 'reports'],
    ['Payments & receipts', 'payments'], ['Collections', 'revenue-month'],
  ]) {
    const step = walk.getByRole('button', { name: new RegExp('^' + name) });
    await step.focus();
    await page.keyboard.press('Enter');
    await expect(step).toHaveAttribute('aria-pressed', 'true');
    await expect.poll(() => page.locator('#walk-image').evaluate(
      (image, name) => image.complete && image.naturalWidth > 0 && image.currentSrc.endsWith('/' + name + '.webp'), asset,
    )).toBe(true);
  }
  for (const link of await page.locator('a[href^="#"]').all()) {
    const target = await link.getAttribute('href');
    await expect(page.locator(target)).toHaveCount(1);
  }
  const sagePreview = page.getByRole('img', { name: /GymStack desktop Demo in Sage appearance/ });
  await sagePreview.scrollIntoViewIfNeeded();
  await expect.poll(() => sagePreview.evaluate(image => image.complete && image.naturalWidth > 0)).toBe(true);
  const downloadTabs = page.getByRole('group', { name: 'Choose operating system and architecture' });
  for (const [label, expectedHref, expectedBadge] of [
    ['Windows x64', /\/releases\/download\/v1\.7\.0\/GymStack-Local-Setup\.zip$/, 'Physical PC + CI tested'],
    ['macOS Silicon', /\/releases\/download\/v1\.7\.0\/GymStack-1\.7\.0-macos-arm64\.dmg$/, 'CI VM tested · No real Mac'],
    ['macOS Intel', /\/releases\/download\/v1\.7\.0\/GymStack-1\.7\.0-macos-x64\.dmg$/, 'CI VM tested · No real Mac'],
    ['Linux x64', /\/releases\/download\/v1\.7\.0\/GymStack-1\.7\.0-linux-x64\.tar\.gz$/, 'Xvfb CI tested · No real Linux'],
    ['Linux ARM64', /\/releases\/download\/v1\.7\.0\/GymStack-1\.7\.0-linux-arm64\.tar\.gz$/, 'Xvfb CI tested · No real Linux'],
  ]) {
    const tab = downloadTabs.getByRole('button', { name: label, exact: true });
    await tab.click();
    await expect(tab).toHaveAttribute('aria-pressed', 'true');
    await expect(page.locator('#dl-primary')).toHaveAttribute('href', expectedHref);
    await expect(page.locator('#spec-verification')).toHaveText(expectedBadge);
    if (label.startsWith('Linux')) {
      await expect(page.locator('#dl-secondary')).toBeVisible();
    } else {
      await expect(page.locator('#dl-secondary')).toBeHidden();
    }
  }
  await expect(page.locator('#all-packages .pkg-item')).toHaveCount(5);
  expect((await new AxeBuilder({ page }).analyze()).violations).toEqual([]);
  await page.getByRole('link', { name: 'Open the interactive demo' }).click();
  await expect(page).toHaveURL(/\/GymStack\/demo\/$/);
  await expect(page.getByRole('heading', { name: 'Gym overview' })).toBeVisible();
  expect((await new AxeBuilder({ page }).analyze()).violations).toEqual([]);
  expect(problems).toEqual([]);
});

test('member, trainer, subscription, payment, and renewal stay linked', async ({ page }) => {
  const errors = [];
  page.on('pageerror', error => errors.push(error.message));
  await page.goto('demo/');
  const dialog = page.getByRole('dialog');
  const save = name => button(dialog, name).click();
  await nav(page, 'Trainers').click();
  await button(page, 'New trainer').click();
  await dialog.getByLabel('Fictional name').fill(trainer);
  await dialog.getByLabel('Specialty').fill('Mobility');
  await dialog.getByLabel('Member capacity').fill('1');
  await save('Save trainer');

  await nav(page, 'Members').click();
  await button(page, 'New member').click();
  await dialog.getByLabel('Fictional name').fill(member);
  await save('Save member');
  await page.getByLabel('Member status filter').selectOption('No membership');
  await recordAction(page, row(page, member), 'Allocate');
  await select(dialog.getByLabel('Trainer', { exact: true }), new RegExp(trainer));
  await save('Save allocation');
  await expect(row(page, member)).toContainText(trainer);
  await recordAction(page, row(page, 'Ira Sethi'), 'Allocate');
  await select(dialog.getByLabel('Trainer', { exact: true }), new RegExp(trainer));
  await save('Save allocation');
  await expect(dialog.getByRole('alert')).toContainText('at capacity');
  await page.keyboard.press('Escape');
  await nav(page, 'Trainers').click();
  await recordAction(page, row(page, trainer), 'Roster');
  await expect(dialog).toContainText(member);
  await page.keyboard.press('Escape');

  await nav(page, 'Plans').click();
  await button(page, 'New plan').click();
  await dialog.getByLabel('Plan name').fill(plan);
  await dialog.getByLabel('Fee in INR').fill('2345.67');
  await save('Save plan');
  await nav(page, 'Memberships').click();
  await button(page, 'New subscription').click();
  await expect(dialog.getByLabel('Member', { exact: true })).toHaveValue('');
  await save('Save subscription');
  await expect(dialog).toBeVisible();
  await select(dialog.getByLabel('Member', { exact: true }), member);
  await select(dialog.getByLabel('Plan', { exact: true }), new RegExp(plan));
  const beginning = await dialog.getByLabel('Start date').inputValue();
  await save('Save subscription');
  await page.getByLabel('Subscription status filter').selectOption('Unpaid');
  await expect(row(page, member)).toContainText('Unpaid');

  await nav(page, 'Payments').click();
  await button(page, 'Record payment').click();
  await expect(dialog.getByLabel('Subscription', { exact: true })).toHaveValue('');
  await save('Save payment');
  await expect(dialog).toBeVisible();
  await select(dialog.getByLabel('Subscription', { exact: true }), new RegExp(member));
  await dialog.getByLabel('Payment method').selectOption('UPI');
  await dialog.getByLabel('Amount received').fill('345.67');
  await save('Save payment');
  await nav(page, 'Memberships').click();
  await expect(row(page, member)).toContainText('Part paid');
  await recordAction(page, row(page, member), 'Record payment');
  await save('Save payment');
  await nav(page, 'Payments').click();

  await recordAction(page, row(page, member).filter({hasText:'₹2,000'}), 'Details');
  await expect(dialog).toContainText(member);
  await expect(dialog).toContainText(plan);
  await expect(dialog).toContainText('₹2,000');
  await expect(dialog).toContainText('Cash');
  expect((await new AxeBuilder({ page }).analyze()).violations).toEqual([]);
  await page.keyboard.press('Escape');
  await recordAction(page, row(page, member).filter({hasText:'₹345.67'}), 'Details');
  await expect(dialog).toContainText('UPI');
  await page.keyboard.press('Escape');

  await nav(page, 'Memberships').click();
  await page.getByLabel('Subscription status filter').selectOption('Active');
  const paid = row(page, member);
  await expect(paid).toHaveText(/Active.*Paid/);
  await recordAction(page, paid, 'Renew');
  await dialog.getByLabel('Start date').fill(beginning);
  await save('Save subscription');
  await expect(dialog.getByRole('alert')).toContainText('overlaps');
  await page.keyboard.press('Escape');
  await recordAction(page, paid, 'Renew');
  expect(await dialog.getByLabel('Start date').inputValue()).not.toBe(beginning);
  await save('Save subscription');
  await page.getByLabel('Subscription status filter').selectOption('Upcoming');
  await expect(row(page, member)).toHaveText(/Upcoming.*Unpaid/);

  await nav(page, 'Dashboard').click();
  await page.getByLabel('Revenue period').selectOption('3');
  const chart = page.locator('.chart');
  await expect(chart.getByRole('button')).toHaveCount(3);
  const currentMonth = chart.getByRole('button').last();
  await currentMonth.click();
  await expect(dialog).toContainText('Monthly collections');
  await expect(row(dialog, member)).toHaveCount(2);
  await expect(row(dialog, member).filter({hasText:'₹345.67'})).toBeVisible();
  await button(row(dialog, member).filter({hasText:'₹2,000'}), 'Details').click();
  await expect(dialog).toContainText(member);
  await page.keyboard.press('Escape');

  await button(page, 'View all').click();
  const receipts = dialog.getByRole('button', { name: new RegExp('^Payment recorded · ' + member) });
  await expect(receipts).toHaveCount(2);
  await receipts.first().click();
  await expect(dialog).toContainText('Payment receipt');
  await page.keyboard.press('Escape');
  expect(errors).toEqual([]);
});

test('keyboard search, settings, calendar, persistence, and reset work together', async ({ page }) => {
  await page.goto('demo/');
  const dialog = page.getByRole('dialog');
  const search = page.getByRole('searchbox', { name: 'Search records' });
  await page.keyboard.press('Control+k');
  await expect(search).toBeFocused();
  await search.fill('Maya Dutta');
  await page.keyboard.press('Enter');
  await expect(dialog).toHaveAccessibleName('Search results');
  await expect(button(dialog, 'Maya Dutta')).toBeFocused();
  await page.keyboard.press('Enter');
  await expect(dialog.getByLabel('Fictional name')).toHaveValue('Maya Dutta');
  await expect(dialog.getByLabel('Fictional name')).toBeFocused();
  await dialog.getByLabel('Fictional name').fill('Maya Demo Edited');
  await page.evaluate(() => {
    const save = Storage.prototype.setItem;
    Storage.prototype.setItem = function () {
      Storage.prototype.setItem = save;
      throw new DOMException('Simulated write failure', 'QuotaExceededError');
    };
  });
  await button(dialog, 'Save member').click();
  await expect(dialog.getByRole('alert')).toContainText('Browser storage is unavailable');
  await button(dialog, 'Save member').click();

  await button(page, 'Settings').click();
  await dialog.getByLabel('Branch', { exact: true }).fill('Synthetic branch');
  const openingDays = dialog.getByRole('group', { name: 'Opening days' });
  for (const day of ['Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']) await openingDays.getByLabel(day, { exact: true }).uncheck();
  await dialog.getByLabel('Opens', { exact: true }).fill('08:00');
  await dialog.getByLabel('Closes', { exact: true }).fill('18:00');
  await dialog.getByLabel('Include renewals in workspace summary').uncheck();
  await button(dialog, 'Save preferences').click();
  await expect(page.getByRole('button', { name: /due for renewal/ })).toBeHidden();
  await page.locator('.calendar-action').click();
  await dialog.getByLabel('Choose a day').fill('2026-12-14');
  await expect(dialog).toContainText('08:00 – 18:00');
  await expect(dialog).toContainText('Synthetic branch');
  await dialog.getByLabel('Choose a day').fill('2026-12-15');
  await expect(dialog).toContainText('Closed');
  await page.keyboard.press('Escape');

  await nav(page, 'Members').click();
  await nav(page, 'Payments').click();
  await page.keyboard.press('Alt+ArrowLeft');
  await expect(row(page, 'Maya Demo Edited')).toBeVisible();
  await button(page, 'Go forward').click();
  await expect(page.getByRole('heading', { name: 'Payments', exact: true })).toBeVisible();
  await page.reload();
  await nav(page, 'Members').click();
  await expect(row(page, 'Maya Demo Edited')).toBeVisible();
  await button(page, 'Settings').click();
  await expect(dialog.getByLabel('Branch', { exact: true })).toHaveValue('Synthetic branch');
  await page.keyboard.press('Escape');

  await page.locator('.toolbar-menu summary').filter({ hasText: 'Workspace' }).click();
  await button(page, 'Reset Demo').click();
  await button(dialog, 'Reset fictional records').click();
  await page.reload();
  await nav(page, 'Members').click();
  await expect(row(page, 'Maya Dutta')).toBeVisible();
  await expect(row(page, 'Maya Demo Edited')).toHaveCount(0);
  await button(page, 'Settings').click();
  await expect(dialog.getByLabel('Branch', { exact: true })).toHaveValue('Central branch');
});

test('a renewal queue payment targets the selected term and shows later expirations', async ({ page }) => {
  await page.clock.setFixedTime(new Date(2026, 11, 12, 12));
  await page.goto('demo/');
  const queue = page.locator('.queue');
  const renewal = queue.locator('.renewal-row').filter({ hasText: 'Ishita Roy' });
  const dialog = page.getByRole('dialog');
  await button(renewal, 'Pay').click();
  await expect(dialog.getByLabel('Subscription', { exact: true }).locator('option:checked')).toContainText('Ishita Roy');
  await button(dialog, 'Save payment').click();
  await expect(renewal).toContainText('Paid');
  await expect(button(renewal, 'Pay')).toHaveCount(0);
  await page.clock.setFixedTime(new Date(2026, 11, 14, 12));
  await nav(page, 'Payments').click();
  await nav(page, 'Dashboard').click();
  await expect(queue).toContainText('Renewal outlook');
  await expect(queue).toContainText('Next after the queue');
});

test('showcase and demo fit phones, tablets, and desktops with reduced motion', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  for (const width of [320, 390, 768, 1440]) {
    await page.setViewportSize({ width, height: 900 });
    await page.goto('./');
    await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth)).toBe(width);
    expect(await page.evaluate(() => getComputedStyle(document.documentElement).scrollBehavior)).toBe('auto');
    await page.goto('demo/');
    await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth)).toBe(width);
    await nav(page, 'Memberships').click();
    await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth)).toBe(width);
    await button(page, 'New subscription').click();
    const dialog = page.getByRole('dialog');
    const bounds = await dialog.boundingBox();
    expect(bounds.x).toBeGreaterThanOrEqual(0);
    expect(bounds.x + bounds.width).toBeLessThanOrEqual(width);
    await expect(dialog.getByLabel('Member', { exact: true })).toBeVisible();
    if (width === 768) {
      await dialog.getByRole('button', { name: 'Close dialog' }).click();
      await expect(button(page, 'Expand navigation')).toHaveAttribute('aria-expanded', 'false');
      await openReports(page);
      const cardTop = await page.locator('.report-kpis .panel').evaluateAll(cards => cards.map(card => card.offsetTop));
      expect(new Set(cardTop).size).toBe(1);
    }
  }
});

test('the seven demo tabs share the same photographic hero at each viewport size', async ({ page }) => {
  for (const width of [320, 768, 1440]) {
    await page.setViewportSize({ width, height: 900 });
    await page.goto('demo/');
    const banner = page.locator('main > .hero-layout > .banner');
    await expect(banner.getByRole('heading', { name: 'Gym overview' })).toBeVisible();
    const photo = await banner.evaluate(node => {
      const css = getComputedStyle(node);
      return [css.backgroundImage, css.backgroundSize, css.backgroundPosition, css.borderRadius];
    });
    await page.evaluate(() => document.fonts.ready);
    const geometry = () => banner.evaluate(node => {
      const { x, y, width, height } = node.getBoundingClientRect();
      return [x + window.scrollX, y + window.scrollY, width, height];
    });
    const expected = await geometry();
    expect(photo[0]).toContain('dashboard-gym.png');
    for (const name of ['Members', 'Trainers', 'Memberships', 'Payments', 'Plans', 'Reports']) {
      if (name === 'Reports') await openReports(page);
      else await nav(page, name).click();
      await expect(banner.getByRole('heading', { name, exact: true })).toBeVisible();
      expect(await geometry()).toEqual(expected);
      expect(await banner.evaluate(node => {
        const css = getComputedStyle(node);
        return [css.backgroundImage, css.backgroundSize, css.backgroundPosition, css.borderRadius];
      })).toEqual(photo);
      const actions = page.locator('main > .hero-layout > .banner-actions');
      for (const action of await actions.getByRole('button').all()) await expect(action).toBeVisible();
      const placement = await actions.evaluate(row => {
        const banner = row.previousElementSibling;
        const frame = banner.getBoundingClientRect();
        const caption = banner.querySelector('p').getBoundingClientRect();
        const action = row.querySelector('button').getBoundingClientRect();
        return { aligned: Math.abs(action.left - caption.left) < 1, below: action.top >= caption.bottom,
          inside: action.bottom <= frame.bottom, left: action.right < frame.left + frame.width / 2 };
      });
      expect(placement).toMatchObject({aligned: true, below: true, inside: width === 1440, left: true});
      await expect(page.locator('main table').first()).toBeVisible();
      expect(await page.locator('main').evaluate(node => getComputedStyle(node).backgroundImage)).toBe('none');
    }
  }
});

test('v1.4.0 i18n, branded receipts, CSV import and reports work cleanly in browser demo', async ({ page }) => {
  await page.goto('demo/');
  const dialog = page.getByRole('dialog');

  // Switch currency to USD and set receipt prefix + tax ID
  await button(page, 'Settings').click();
  await dialog.getByLabel('Workspace currency').selectOption('USD');
  await dialog.getByLabel('Date format').selectOption('MEDIUM_MDY');
  await dialog.getByLabel('Receipt prefix').fill('ACME');
  await dialog.getByLabel('Tax / GST ID').fill('TAX-9901');
  await button(dialog, 'Save preferences').click();

  // Historical INR payments retain INR symbol, while new USD plan & payment use USD + ACME prefix
  await nav(page, 'Plans').click();
  await button(page, 'New plan').click();
  await dialog.getByLabel('Plan name').fill('Global Pro');
  await dialog.getByLabel('Fee in USD').fill('75.50');
  await button(dialog, 'Save plan').click();
  await expect(row(page, 'Global Pro')).toContainText('$75.50');

  await nav(page, 'Memberships').click();
  await button(page, 'New subscription').click();
  await dialog.getByLabel('Member', { exact: true }).selectOption({ label: 'Ira Sethi' });
  await dialog.getByLabel('Plan', { exact: true }).selectOption({ index: 4 });
  await button(dialog, 'Save subscription').click();

  await nav(page, 'Payments').click();
  await button(page, 'Record payment').click();
  await select(dialog.getByLabel('Subscription', { exact: true }), /Ira Sethi/);
  await button(dialog, 'Save payment').click();
  await expect(row(page, 'Ira Sethi')).toContainText('$75.50');
  await expect(row(page, 'Ira Sethi')).toContainText('ACME-');
  await recordAction(page, row(page, 'Ira Sethi'), 'Details');
  await expect(dialog).toContainText('TAX-9901');
  await expect(dialog).toContainText('$75.50');
  await expect(dialog).toContainText('DEMO / SAMPLE RECEIPT');
  await page.keyboard.press('Escape');

  // CSV Import preview & duplicate check
  await nav(page, 'Members').click();
  await page.locator('.toolbar-menu summary').click();
  await button(page.locator('#workspace-actions'), 'Import CSV').click();
  const csvBuffer = Buffer.from('Name,Phone,Email\nElena Vance,9876500111,elena@example.invalid\nDup Member,0000000001,\n', 'utf8');
  await page.locator('#csv-file-input').setInputFiles({ name: 'members.csv', mimeType: 'text/csv', buffer: csvBuffer });
  await expect(page.locator('#csv-preview-area')).toContainText('1 ready');
  await expect(page.locator('#csv-preview-area')).toContainText('1 duplicates skipped');
  await page.locator('#csv-commit-btn').click();
  await expect(row(page, 'Elena Vance')).toBeVisible();

  // Reports navigation & category switching + Axe accessibility verification
  await openReports(page);
  for (const label of ['Memberships & plans', 'Renewals & unpaid pipeline', 'Payment & tax ledger', 'Revenue & collections']) {
    await button(page, label).click();
    await expect(page.locator('main table').first()).toBeVisible();
  }
  expect((await new AxeBuilder({ page }).analyze()).violations).toEqual([]);
});

test('native sample workspace loads on first visit and only replaces earlier records after an explicit reset', async ({ page }) => {
  await page.clock.setFixedTime(new Date('2026-12-13T06:30:00Z'));
  await page.goto('demo/');
  const counts = page.locator('.summary-row .metric');
  await expect(counts).toHaveText(['18', '4', '17']);
  await expect(page.locator('.revenue-head .metric')).toContainText('₹70,500');
  await expect(page.locator('.renewal-row b, .renewal-row .record-identity > span:last-child'))
    .toHaveText(['Aarav Sen', 'Maya Dutta', 'Rohan Das', 'Nikhil Kar', 'Ishita Roy']);
  await expect(page.locator('.activity-description')).toHaveText([
    'Membership created — Diya Sanyal · Foundation',
    'Payment recorded — Aarav Sen · Foundation',
    'Membership created — Ishita Roy · Foundation',
    'Membership created — Nikhil Kar · Foundation'
  ]);
  await expect(page.locator('.chart .bar').first()).toHaveAttribute('data-val','0');
  expect(await page.locator('.chart .bar').evaluateAll(bars => bars.map(bar => bar.dataset.val)))
    .toEqual(['0','14.7k','14.7k','24.9k','14.7k','1.5k']);
  const oldRecords = await page.evaluate(() => {
    const key = 'gymstack-showcase-demo-v1';
    const saved = JSON.parse(localStorage.getItem(key));
    delete saved.fixtureVersion;
    saved.members.push({id:'local-keep',name:'Existing Demo customer',phone:'0000000999',trainer:'',joinedOn:'2026-12-13'});
    saved.settings.branch = 'Previous branch';
    localStorage.setItem(key, JSON.stringify(saved));
    return JSON.stringify(saved);
  });
  await page.reload();
  await expect(counts).toHaveText(['19', '4', '17']);
  await page.locator('.toolbar-menu summary').click();
  await expect(page.locator('#legacy-demo')).toBeVisible();
  await button(page,'Reset Demo').click();
  const dialog = page.getByRole('dialog');
  const download = page.waitForEvent('download');
  await button(dialog,'Download current records').click();
  expect((await download).suggestedFilename()).toBe('gymstack-browser-demo-backup.json');
  await button(dialog,'Cancel').click();
  expect(await page.evaluate(() => localStorage.getItem('gymstack-showcase-demo-v1'))).toBe(oldRecords);
  await page.locator('.toolbar-menu summary').click();
  await button(page,'Reset Demo').click();
  await button(dialog,'Reset fictional records').click();
  await page.reload();
  await expect(counts).toHaveText(['18', '4', '17']);
  await expect(page.locator('.revenue-head .metric')).toContainText('₹70,500');
  await expect(page.locator('.activity-row')).toHaveCount(4);
});
