// The pictures of the language model's features, answered by the fake model (llm/rules.mjs) with the drawn photos of
// dataset/pictures.mjs (assets/, made by that script). Changes data (an evaluation is kept, foods are created, a recipe is changed but
// not saved), so it runs on a fresh copy of 06-users (bin/shoot-all.sh).
import {CONTENT, closeDialog, dialog, idle, login, main, openTab, press, root, rowControl, section, sleep, snap, snapDialog, snapElement} from '../lib/shot.mjs';

const photo = name => root + '/assets/' + name + '.png';
const upload = (page, files) => dialog(page).locator('vaadin-upload input[type=file]').first().setInputFiles(files.map(photo));
/** Waits until the model is done: the text appears on the page. */
const until = (page, text, seconds = 60) => page.waitForFunction(t => document.body.innerText.includes(t), text, { timeout: seconds * 1000 });

await main(async ({ page }) => {
  await login(page);
  await openTab(page, 'Diary');

  await section(page, 'diary-chat', async () => {
    const input = page.locator('.diary-chat-input input, .diary-chat-input textarea').first();
    await input.fill('Why is my protein low today?');
    await page.getByRole('button', { name: 'Send', exact: true }).click();
    await until(page, 'would close most of the gap');
    await idle(page, 800);
    // the question at the top of the picture, the answer under it
    await page.locator('.diary-chat-messages').first().evaluate(el => { el.scrollTop = 0; });
    await idle(page, 300);
    await snapElement(page, 'diary-chat', page.locator('.diary-chat').first());
  });

  await section(page, 'diary-info-panel', async () => {
    await press(page, 'Evaluate');
    await until(page, 'keep the chili');
    await idle(page, 800);
    await snapElement(page, 'diary-info-panel', page.locator('.diary-info').first(), { pad: 16 });
  });

  await section(page, 'diary-photo-dialog', async () => {
    await (await rowControl(page, '.diary-name-cell[title^="Lunch"]', 'vaadin-button[aria-label="Add from photos"]')).click();
    await idle(page, 800);
    await upload(page, ['plate']);
    await idle(page, 1500);
    await dialog(page).locator('textarea').first().fill('about 150 g of the rice');
    await dialog(page).locator('textarea').first().dispatchEvent('change');
    await idle(page, 500);
    await snapDialog(page, 'diary-photo-dialog-request');
    await press(dialog(page), 'Propose entries');
    await until(page, 'change them in the proposal');
    await idle(page, 1000);
    await snapDialog(page, 'diary-photo-dialog-proposal');
    await press(dialog(page), 'Discard');
    await idle(page, 600);
  });

  await section(page, 'foods-from-photos', async () => {
    await openTab(page, 'Custom foods');
    await press(page, 'Foods from photos');
    await idle(page, 800);
    await upload(page, ['crispbread', 'almond-drink']);
    await idle(page, 1500);
    await dialog(page).locator('textarea').first().fill('two packages from the shop');
    await press(dialog(page), 'Find the foods');
    await until(page, 'Check the values against the packages');
    await idle(page, 1000);
    await snapDialog(page, 'foods-from-photos');
    await closeDialog(page);
  });

  await section(page, 'kitchenware-from-photos', async () => {
    await openTab(page, 'Kitchenware');
    await press(page, 'From photos');
    await idle(page, 800);
    await upload(page, ['pot-scale']);
    await idle(page, 1500);
    await dialog(page).locator('textarea').first().fill('with the lid 1450 g, without 1120 g');
    await idle(page, 500);
    await snapDialog(page, 'kitchenware-from-photos');
    await closeDialog(page);
  });

  await section(page, 'recipe-assistant', async () => {
    await openTab(page, 'Recipes');
    await page.locator('vaadin-grid-cell-content').filter({ hasText: /^\s*Banana pancakes\s*$/ }).first().click();
    await idle(page, 1200);
    await press(page, 'Assistant');
    await idle(page, 1000);
    const box = page.locator('vaadin-dialog[opened] textarea, vaadin-dialog[opened] input').last();
    await box.fill('make it 120 g of oat flakes and 2 bananas, final weight 350 g, 4 portions');
    await press(dialog(page), 'Send');
    await until(page, 'Save the recipe when it looks right');
    await idle(page, 1000);
    await snap(page, 'recipe-assistant');
  });

  await section(page, 'statistics-reviews', async () => {
    await openTab(page, 'Statistics');
    await page.locator('vaadin-tab').filter({ hasText: /^\s*Reviews\s*$/ }).first().click();
    await idle(page, 1000);
    await page.locator('.review-question input').first().fill('my protein');
    await press(page, 'Review');
    await until(page, 'Goals for next week');
    await idle(page, 1000);
    await snap(page, 'statistics-reviews', { clip: CONTENT });
  });
});
