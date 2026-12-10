// Settings, Trash and Administration. Only looks (the Pair a device dialog is closed), so it runs on any step from 06-users on.
import {CONTENT, closeDialog, dialog, fill, idle, login, main, openTab, press, section, sleep, snap, snapDialog, snapElement} from '../lib/shot.mjs';

await main(async ({ page }) => {
  await login(page);
  await openTab(page, 'Settings');
  const tab = async name => { await page.locator('vaadin-tabs').filter({ hasText: 'General Settings' }).getByRole('tab', { name, exact: true }).first().click(); await idle(page, 900); };
  await section(page, 'settings-general', async () => {
    await tab('General Settings');
    await snap(page, 'settings-general', { clip: CONTENT });
  });
  await section(page, 'settings-energy', async () => {
    await page.getByText('Energy', { exact: true }).first().evaluate(el => el.scrollIntoView({ block: 'start' }));
    await idle(page, 800);
    await snap(page, 'settings-energy', { clip: CONTENT });
  });
  await section(page, 'settings-labels', async () => {
    await tab('Nutrition labels');
    await snap(page, 'settings-labels', { clip: CONTENT });
  });
  await section(page, 'settings-diary', async () => {
    await tab('Diary');
    await snap(page, 'settings-diary', { clip: CONTENT });
  });
  await section(page, 'settings-diary-assistant', async () => {
    await page.getByText('Language model', { exact: true }).first().evaluate(el => el.scrollIntoView({ block: 'start' }));
    await idle(page, 800);
    await snap(page, 'settings-diary-assistant', { clip: { ...CONTENT, height: 560 } });
  });
  await section(page, 'settings-targets', async () => {
    await tab('Nutrient targets');
    // not "Only those set": ticking it marks the settings as changed (Unsaved changes), which a picture should not show
    await snap(page, 'settings-targets', { clip: CONTENT });
  });
  await section(page, 'settings-api-keys', async () => {
    await tab('API keys');
    await snap(page, 'settings-api-keys', { clip: { ...CONTENT, height: 420 } });
  });
  await section(page, 'settings-pair-device', async () => {
    await press(page, 'Pair a device');
    await idle(page, 1000);
    const address = dialog(page).locator('input').first();
    await address.fill('http://192.168.1.20:8080');
    await address.dispatchEvent('change');
    await idle(page, 1200);
    await snapDialog(page, 'settings-pair-device');
    await closeDialog(page);
  });

  await section(page, 'trash', async () => {
    await openTab(page, 'Trash');
    await snap(page, 'trash', { clip: { ...CONTENT, height: 500 } });
  });

  await page.getByRole('button', { name: 'Admin', exact: true }).click();
  await idle(page, 1000);
  await section(page, 'admin-users', async () => {
    await snap(page, 'admin-users');
  });
  for (const [label, name, height] of [['Database Backups', 'admin-backups', 700], ['API access', 'admin-api-access', 420],
      ['Extensions', 'admin-extensions', 420], ['Food databases', 'admin-food-databases', 900]]) {
    await section(page, name, async () => {
      await openTab(page, label);
      await idle(page, 800);
      await snap(page, name, { clip: { ...CONTENT, height } });
    });
  }
  await section(page, 'admin-food-database-sync', async () => {
    // the Open Food Facts card with its automatic update: the box ticked shows the next times; Save Schedule is not
    // pressed, so nothing is stored
    const card = page.locator('.food-database').filter({ hasText: 'Open Food Facts (products)' }).first();
    await card.getByText('Update automatically', { exact: true }).click();
    await idle(page, 800);
    await snapElement(page, 'admin-food-database-sync', card, { pad: 8 });
  });
});
