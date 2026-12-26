// The Inventory section. Only looks, so it runs on any step from 04-seed on.
import {CONTENT, login, main, openTab, section, snap} from '../lib/shot.mjs';

await main(async ({ page }) => {
  await login(page);
  await openTab(page, 'Inventory');
  await section(page, 'inventory', async () => {
    await snap(page, 'inventory', { clip: CONTENT });
  });
});
