// Alex's made-up data (dataset/alex.mjs, dated back from today) imported through Diary -> Import data, and the light theme
// switched on. Runs on step 01-admin; result: step 02-dataset.
import fs from 'node:fs';
import path from 'node:path';
import {idle, login, main, root, snap} from '../lib/shot.mjs';
import {makeFile} from '../dataset/alex.mjs';

await main(async ({ page }) => {
  const file = path.join(root, '.run', 'alex.nomd.json');
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, JSON.stringify(makeFile(new Date())));
  await login(page);
  // the theme switch beside the language (kept in the user's settings): the pictures are light
  const light = page.locator('vaadin-button:has(vaadin-icon[icon="fas:sun"])');
  if (await light.count()) {
    await light.first().click();
    await idle(page, 800);
  }
  await page.getByText('Diary', { exact: true }).first().click();
  await idle(page, 1000);
  const upload = page.locator('vaadin-upload').filter({ hasText: 'Import data' }).first();
  await upload.locator('input[type=file]').setInputFiles(file);
  await page.waitForFunction(() => /Imported \d+ new/.test(document.body.innerText), null, { timeout: 120000 }).catch(() => {});
  await idle(page, 1500);
});
