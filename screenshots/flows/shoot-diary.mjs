// The diary, the dashboard and the statistics. Only looks (its dialogs are cancelled), so it runs on any step from 05-reference on.
import {CONTENT, dialog, dialogBox, field, fill, idle, login, main, openTab, pick, pickSelect, press, rowControl, section, sleep, snap, snapDialog, snapElement} from '../lib/shot.mjs';

/** Types a time into the dialog's Time field (a time picker: typed, then confirmed). */
async function setTime(d, value) {
  const input = field(d, 'Time');
  await input.click();
  await input.fill(value);
  await input.press('Enter');
  await sleep(300);
}

await main(async ({ page }) => {
  await login(page);
  await section(page, 'workspace', async () => {
    await snap(page, 'workspace');
    await snap(page, 'dashboard', { clip: CONTENT });
  });

  await openTab(page, 'Diary');
  await section(page, 'diary-day', async () => {
    await snap(page, 'diary-day');
  });
  const groupButton = (group, label) => rowControl(page, `.diary-name-cell[title^="${group}"]`, `vaadin-button[aria-label="${label}"]`);
  await section(page, 'diary-add-food', async () => {
    await (await groupButton('Breakfast', 'Add food')).click();
    await idle(page, 800);
    const d = dialog(page);
    await pick(d, 'Food', 'Oat flakes');
    await fill(d, 'Amount', '1');
    await setTime(d, '07:40');
    await idle(page, 600);
    await snapDialog(page, 'diary-add-food');
    await press(d, 'Cancel');
  });
  await section(page, 'diary-biometric-dialog', async () => {
    await (await groupButton('Biometrics', 'Add a measurement')).click();
    await idle(page, 800);
    const d = dialog(page);
    await pickSelect(d, 'Weight');
    await fill(d, 'Value', '76.4');
    await setTime(d, '07:15');
    await idle(page, 400);
    await snapDialog(page, 'diary-biometric-dialog');
    await press(d, 'Cancel');
  });
  await section(page, 'diary-exercise-dialog', async () => {
    await (await groupButton('Exercise', 'Log exercise')).click();
    await idle(page, 800);
    const d = dialog(page);
    await pick(d, 'Activity', 'Bicycling');
    await idle(page, 600);
    await fill(d, 'Duration', '45');
    await setTime(d, '18:00');
    await idle(page, 600);
    await snapDialog(page, 'diary-exercise-dialog');
    await press(d, 'Cancel');
  });
  await section(page, 'diary-info-panel', async () => {
    await snapElement(page, 'diary-info-panel', page.locator('.diary-info').first(), { pad: 16 });
  });
  await section(page, 'diary-selection-label', async () => {
    const lunch = await rowControl(page, '.diary-name-cell[title^="Lunch"]', 'vaadin-checkbox');
    await lunch.click();
    await idle(page, 1000);
    await snapElement(page, 'diary-selection-label', page.locator('.diary-selection').first(), { pad: 16 });
    await lunch.click();
    await idle(page, 600);
  });
  await section(page, 'diary-your-data', async () => {
    const data = page.locator('.diary-data').first();
    await data.locator('vaadin-details-summary, [slot="summary"]').first().click();
    await idle(page, 600);
    await snapElement(page, 'diary-your-data', data, { pad: 16 });
  });
  await section(page, 'diary-finished-day', async () => {
    await page.locator('.diary-header vaadin-button').first().click();       // the day before
    await page.mouse.move(700, 900);                                         // no tooltip of the button
    await idle(page, 1200);
    await page.evaluate(() => document.querySelector('.diary-content')?.scrollTo(0, 0));
    await snap(page, 'diary-finished-day', { clip: { x: CONTENT.x, y: 0, width: CONTENT.width, height: 470 } });
  });

  await openTab(page, 'Statistics');
  await section(page, 'statistics-energy', async () => {
    const card = page.locator('.stat-card').first();
    await card.locator('.stat-range, vaadin-select').first().click();
    await sleep(400);
    await page.locator('vaadin-select-item').filter({ hasText: 'Last two months' }).first().click().catch(() => {});
    await idle(page, 1200);
    await snapElement(page, 'statistics-energy', card);
  });
  await section(page, 'statistics-general', async () => {
    await snapElement(page, 'statistics-general', page.locator('.stat-card').nth(2));
  });
});
