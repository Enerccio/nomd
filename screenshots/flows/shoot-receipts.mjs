// The receipts of the Inventory: what was read of one (assets/receipt.png, drawn; the answers are the fake model's), completing a trip scanned
// before. Changes data (a trip, a draft), so it runs on a fresh copy of 06-users (bin/shoot-all.sh).
import {api, foodId} from '../lib/api.mjs';
import {closeDialog, idle, login, main, openTab, press, root, section, snapDialog, sleep} from '../lib/shot.mjs';

await main(async ({ page }) => {
  for (const name of ['Chicken breast', 'Banana']) {
    await api('POST', '/shopping/trips/open/scan', { key: crypto.randomUUID(), food: await foodId(name) });
  }
  await api('POST', '/shopping/trips/open/done', {});
  await login(page);
  await openTab(page, 'Inventory');

  await section(page, 'inventory-receipt', async () => {
    await press(page, 'Receipts');
    await idle(page, 800);
    await page.locator('vaadin-upload input[type=file]').first().setInputFiles([root + '/assets/receipt.png']);
    await idle(page, 1500);
    await press(page, 'Read the receipt');
    for (let i = 0; i < 30 && !(await api('GET', '/receipts')).some(r => r.status === 'draft'); i++) await sleep(1000);
    await closeDialog(page);
    await press(page, 'Check and confirm');
    await idle(page, 1500);
    await snapDialog(page, 'inventory-receipt');
  });
});
