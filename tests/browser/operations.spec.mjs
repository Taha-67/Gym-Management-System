import { test, expect } from '@playwright/test';

const date = new Date('2026-12-13T06:30:00Z');

test('operations mirror attendance, schedules, staff and renewals in a separate Demo workspace', async ({ page }) => {
  await page.clock.setFixedTime(date);
  await page.goto('demo/');
  await page.locator('.toolbar-menu summary').click();
  await page.getByRole('button', { name: 'Gym operations…', exact: true }).click();
  const dialog = page.getByRole('dialog', { name: 'Gym operations' });
  const action = name => dialog.getByRole('button', { name, exact: true });
  await action('Continue as Owner').click();
  await expect(dialog.getByRole('row').filter({ hasText:'Maya Dutta' })).toContainText('Checked in');
  await dialog.getByLabel('Member', { exact:true }).selectOption({label:'Aarav Sen'});
  await action('Check in').click();
  await expect(dialog.getByRole('row').filter({ hasText:'Aarav Sen' })).toContainText('Checked in');
  await dialog.getByLabel('Member', { exact:true }).selectOption({label:'Aarav Sen'});
  await action('Check in').click();
  await expect(dialog.getByRole('alert')).toContainText('already checked in');
  await dialog.getByRole('row').filter({hasText:'Aarav Sen'}).getByRole('button',{name:'Check out'}).click();
  await action('Attendance history').click();
  await expect(dialog.getByText('2 completed', {exact:true})).toBeVisible();
  const download = page.waitForEvent('download');
  await action('Export CSV').click();
  expect((await download).suggestedFilename()).toBe('gymstack-attendance.csv');

  await action('Trainer schedules').click();
  await expect(dialog.getByRole('row').filter({hasText:'Vikram Rao'})).toHaveCount(2);
  await dialog.getByLabel('Trainer',{exact:true}).selectOption({label:'Vikram Rao'});
  await action('Add schedule').click();
  await expect(dialog.getByRole('alert')).toContainText('already has a schedule entry');
  await dialog.getByLabel('Trainer',{exact:true}).selectOption({label:'Naina Mukherjee'});
  await action('Add schedule').click();
  await expect(dialog.getByRole('row').filter({hasText:'Naina Mukherjee'})).toHaveCount(1);

  await action('Renewals').click();
  await dialog.getByLabel('Subscription',{exact:true}).selectOption({label:'Ishita Roy'});
  const renewalPlan = dialog.getByLabel('Renewal plan',{exact:true});
  await renewalPlan.selectOption(await renewalPlan.getByRole('option',{name:/^Foundation/}).getAttribute('value'));
  await action('Renew').click();
  await action('Audit history').click();
  await expect(dialog.getByText(/Membership renewed — Ishita Roy.*Demo owner/)).toBeVisible();
  await expect(dialog.getByRole('cell',{name:'Member checked in',exact:true})).toBeVisible();

  await action('Staff').click();
  await dialog.getByLabel('Username').fill('desk.test');
  await dialog.getByLabel('Display name').fill('Synthetic desk account');
  await dialog.getByLabel('Password').fill('sample account password');
  await action('Add staff account').click();
  await expect(dialog.getByRole('row').filter({hasText:'desk.test'})).toContainText('Enabled');
  await action('Sign out').click();
  await dialog.getByLabel('Username').fill('desk.test');
  await dialog.getByLabel('Password').fill('sample account password');
  await action('Sign in').click();
  await expect(dialog.getByText('Synthetic desk account · Front desk')).toBeVisible();
  await expect(action('Staff')).toHaveCount(0);
  await expect(action('Audit history')).toHaveCount(0);
  await action('Sign out').click();
  await action('Continue as Trainer').click();
  await expect(action('Attendance')).toHaveCount(0);
  await expect(action('Add schedule')).toHaveCount(0);
  await expect(dialog.getByRole('row').filter({hasText:'Vikram Rao'})).toHaveCount(2);
  await expect(dialog.getByRole('row').filter({hasText:'Naina Mukherjee'})).toHaveCount(0);
});
