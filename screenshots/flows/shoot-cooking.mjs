// Cooked: what of a recipe is at home, and what cooking it takes. It says which food an oil is and picks a food for a missing one but cooks nothing;
// it still changes the inventory, so it runs on a fresh copy (bin/shoot-all.sh).
import {DESKTOP, dialog, idle, login, main, openTab, section, snapDialog, snapElement} from '../lib/shot.mjs';

const button = (scope, text) => scope.locator('vaadin-button').filter({ hasText: text }).filter({ visible: true });

async function openRecipe(page, name) {
  await openTab(page, 'Recipes');
  const arrow = page.locator('.food-item-header vaadin-button').filter({ visible: true }).first();
  if (await arrow.count()) { await arrow.click(); await idle(page, 800); }
  await page.locator('vaadin-grid-cell-content').filter({ hasText: new RegExp('^\\s*' + name + '\\s*$') }).first().click();
  await idle(page, 1200);
}

await main(async ({ page }) => {
  await login(page);

  await section(page, 'recipe-at-home', async () => {
    await openRecipe(page, 'Chicken and rice');
    const box = page.locator('.recipe-storage').filter({ visible: true }).first();
    await box.scrollIntoViewIfNeeded();
    await snapElement(page, 'recipe-at-home', box, { pad: 8 });
  });

  await section(page, 'recipe-cooked', async () => {
    await openRecipe(page, 'Banana pancakes');
    await page.setViewportSize({ width: DESKTOP.width, height: 1080 });   // the whole dialog
    await button(page, /^\s*Cooked\s*$/).first().click();
    await idle(page, 800);
    const d = dialog(page);
    await button(d.locator('.cooking-line').filter({ hasText: 'Whole milk' }), 'Something else at home').click();
    await idle(page, 700);
    await button(page, 'Greek yogurt').first().click();
    await idle(page, 800);
    await page.locator('vaadin-checkbox').filter({ hasText: 'Remember:' }).first().click();
    await page.locator('vaadin-checkbox').filter({ hasText: 'Store what is cooked' }).first().click();
    await idle(page, 500);
    await snapDialog(page, 'recipe-cooked');
  });
});
