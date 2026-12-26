// What should I eat? and What can I cook? of the Inventory, answered by the fake model (llm/rules.mjs) from the food of 03-seed. Only looks, but
// asks the fake model, so it runs with the flows of the language model (bin/shoot-all.sh).
import {closeDialog, dialog, idle, login, main, openTab, press, section, snapDialog} from '../lib/shot.mjs';

const until = (page, text) => page.waitForFunction(t => document.body.innerText.includes(t), text, { timeout: 60000 });

await main(async ({ page }) => {
  await login(page);
  await openTab(page, 'Inventory');

  await section(page, 'inventory-eat', async () => {
    await press(page, 'What should I eat?');
    await idle(page, 600);
    await press(dialog(page), 'Suggest');
    await until(page, 'The chicken also ends');
    await idle(page, 800);
    await snapDialog(page, 'inventory-eat');
    await closeDialog(page);
  });

  await section(page, 'inventory-cook', async () => {
    await press(page, 'What can I cook?');
    await idle(page, 600);
    await press(dialog(page), 'Let the model pick');
    await until(page, 'takes the place of the milk');
    await idle(page, 800);
    await snapDialog(page, 'inventory-cook');
    await closeDialog(page);
  });
});
