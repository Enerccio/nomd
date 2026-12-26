// Recipes planned to cook and the shopping list they fill: planned on a recipe's page and through the API, the list with its reasons, the
// diary's day and calendar. It changes the inventory's plans and list, so it runs on a fresh copy (bin/shoot-all.sh).
import {api, foodId} from '../lib/api.mjs';
import {DESKTOP, dialog, idle, login, main, openTab, section, snap, snapDialog, snapElement} from '../lib/shot.mjs';

const button = (scope, text) => scope.locator('vaadin-button').filter({ hasText: text }).filter({ visible: true });
const inDays = n => { const d = new Date(); d.setDate(d.getDate() + n); return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0'); };

async function openRecipe(page, name) {
  await openTab(page, 'Recipes');
  const arrow = page.locator('.food-item-header vaadin-button').filter({ visible: true }).first();
  if (await arrow.count()) { await arrow.click(); await idle(page, 800); }
  await page.locator('vaadin-grid-cell-content').filter({ hasText: new RegExp('^\\s*' + name + '\\s*$') }).first().click();
  await idle(page, 1200);
}

await main(async ({ page }) => {
  await login(page);
  await api('POST', '/plans', { recipe: await foodId('Lentil soup'), day: inDays(0) });
  await api('POST', '/plans', { recipe: await foodId('Vegetable chili'), amount: 0.5, day: inDays(3) });
  await api('POST', '/shopping/list', { name: 'Baking paper', notFood: true });
  await api('POST', '/shopping/list', { name: 'Lemons', unit: 'piece', amount: 3 });

  const banana = (await api('GET', '/inventory')).items.find(item => item.food?.name === 'Banana');
  await api('POST', `/inventory/items/${banana.id}/ranout`, {});

  await section(page, 'plan-cooking', async () => {
    await openRecipe(page, 'Chicken and rice');
    await button(page, 'Plan to cook').first().click();
    await idle(page, 800);
    await snapDialog(page, 'plan-cooking');
    await button(dialog(page), 'Save').click();
    await idle(page, 1000);
    const box = page.locator('.recipe-storage').filter({ visible: true }).first();
    await box.scrollIntoViewIfNeeded();
    await snapElement(page, 'recipe-planned', box, { pad: 8 });
  });

  await section(page, 'shopping-list', async () => {
    await openTab(page, 'Inventory');
    await page.setViewportSize({ width: DESKTOP.width, height: 1080 });   // the whole dialog
    await button(page, 'Shopping list').first().click();
    await idle(page, 900);
    await dialog(page).locator('vaadin-checkbox').filter({ hasText: 'Lemons' }).locator('input').click();
    await idle(page, 900);
    await snapDialog(page, 'shopping-list');
    await button(dialog(page), 'Close').last().click();
    await idle(page, 600);
    await page.setViewportSize(DESKTOP);
  });

  await section(page, 'diary-to-cook', async () => {
    await openTab(page, 'Diary');
    await snap(page, 'diary-to-cook');
  });
});
