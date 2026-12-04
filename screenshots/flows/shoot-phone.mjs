// The web workspace on a phone (a narrow window: the phone layout is chosen at the login). Only looks, on any step from 05-reference on.
import {idle, login, main, openTab, section, snap} from '../lib/shot.mjs';

await main(async ({ page }) => {
  await login(page);
  await section(page, 'phone-web-diary', async () => {
    await idle(page, 1000);
    await snap(page, 'phone-web-diary');
  });
  await section(page, 'phone-web-drawer', async () => {
    await page.locator('vaadin-drawer-toggle').first().click();
    await idle(page, 900);
    await snap(page, 'phone-web-drawer');
  });
}, { phone: true, scale: 2 });
