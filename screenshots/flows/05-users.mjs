// Step 05-reference -> 06-users: two more users (Admin -> Users -> Add User), so the Users tab has a list, and an API key of Alex's
// (Settings -> API keys -> New API key).
import {dialog, fill, idle, login, main, openTab, press, sleep} from '../lib/shot.mjs';

await main(async ({ page }) => {
  await login(page);
  await page.getByRole('button', { name: 'Admin', exact: true }).click();
  await idle(page, 1000);
  for (const [login_, name] of [['sam', 'Sam Weber'], ['kim', 'Kim Lee']]) {
    await press(page, 'Add User');
    const d = dialog(page);
    await fill(d, 'Username', login_);
    await fill(d, 'Full Name', name);
    await fill(d, 'Password', 'nomd-demo-' + login_);
    await fill(d, 'Repeat password', 'nomd-demo-' + login_);
    await press(d, 'OK');
    await idle(page, 800);
  }
  await page.getByRole('button', { name: 'Back', exact: true }).first().click().catch(async () => { await page.goto(page.url().replace(/\/[^/]*$/, '/')); });
  await idle(page, 800);
  await openTab(page, 'Settings');
  await openTab(page, 'API keys');
  for (const [name, write, days] of [['Home Assistant', false, ''], ['Script', true, '30']]) {
    await press(page, 'New API key');
    const d = dialog(page);
    await fill(d, 'Name', name);
    if (write) await d.getByText('Write: every command').click();
    if (days) await fill(d, 'Expires after (days)', days);
    await press(d, 'Create key');
    await idle(page, 800);
    // the key is shown once: closed
    await page.getByRole('button', { name: 'Close', exact: true }).last().click();
    await idle(page, 500);
  }
});
