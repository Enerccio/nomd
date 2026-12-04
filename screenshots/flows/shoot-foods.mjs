// The food sections (Recipes, Custom foods, Food database), the Supplements and the Kitchenware. Only looks, on any step from 05-reference on.
import {CONTENT, fill, idle, login, main, openTab, section, sleep, snap, snapElement} from '../lib/shot.mjs';

const section_ = page => page.locator('.food-section-content:visible').first();

/** Opens the item of a section's list by its name (a click on its row). */
async function openItem(page, name) {
  await page.locator('vaadin-grid-cell-content').filter({ hasText: new RegExp('^\\s*' + name.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '\\s*$') }).first().click();
  await idle(page, 1200);
}

/** Types into the Filter field of the section on screen. */
async function filter(page, text) {
  const input = page.locator('vaadin-text-field[placeholder="Filter"]:visible input').first();
  await input.fill(text);
  await input.dispatchEvent('change');
  await idle(page, 1500);
}

/** The arrow back from an open food to its section's list (when one is open). */
async function back(page) {
  const arrow = page.locator('.food-item-header vaadin-button').filter({ visible: true }).first();
  if (await arrow.count()) { await arrow.click(); await idle(page, 800); }
}

await main(async ({ page }) => {
  await login(page);

  await section(page, 'foods-database', async () => {
    await openTab(page, 'Food database');
    await filter(page, 'oats');
    await idle(page, 1500);
    await snap(page, 'foods-database-search', { clip: CONTENT });
    await page.locator('vaadin-grid-cell-content').filter({ hasText: /^\s*Oats?\b/ }).first().click();
    await idle(page, 1500);
    await snap(page, 'foods-database-food', { clip: CONTENT });
  });

  await section(page, 'foods-custom', async () => {
    await openTab(page, 'Custom foods');
    await idle(page, 800);
    await snap(page, 'foods-custom-list', { clip: CONTENT });
    await openItem(page, 'Oat flakes');
    await snap(page, 'foods-custom-food', { clip: CONTENT });
  });

  await section(page, 'supplements-food', async () => {
    await openTab(page, 'Custom foods');
    await back(page);
    await filter(page, 'Whey');
    await openItem(page, 'Whey protein');
    await snap(page, 'supplements-food', { clip: { ...CONTENT, height: 800 } });
  });

  await section(page, 'recipe-editor', async () => {
    await openTab(page, 'Recipes');
    await openItem(page, 'Vegetable chili');
    await snap(page, 'recipe-editor', { clip: CONTENT });
  });

  await section(page, 'foods-dock', async () => {
    await openTab(page, 'Recipes');
    await back(page);
    // the + beside Custom foods in the navigation opens it beside Recipes
    const nav = page.getByText('Custom foods', { exact: true }).first();
    await nav.hover();
    const box = await nav.boundingBox();
    const plus = page.locator('vaadin-button:has(vaadin-icon[icon$="plus"])').filter({ visible: true });
    let best = null;
    for (let i = 0; i < await plus.count(); i++) {
      const b = await plus.nth(i).boundingBox();
      if (b && Math.abs(b.y + b.height / 2 - box.y - box.height / 2) < 15 && b.x < 300) best = plus.nth(i);
    }
    if (!best) throw new Error('no + beside Custom foods');
    await best.click();
    await idle(page, 1500);
    await snap(page, 'foods-dock');
  });

  await section(page, 'supplements-stack-editor', async () => {
    await openTab(page, 'Supplements');
    await openItem(page, 'Morning');
    await snap(page, 'supplements-stack-editor', { clip: { ...CONTENT, height: 600 } });
  });

  await section(page, 'kitchenware-list', async () => {
    await openTab(page, 'Kitchenware');
    await openItem(page, 'Blue pot');
    await snap(page, 'kitchenware-list', { clip: { ...CONTENT, width: 1000, height: 360 } });
  });
});
