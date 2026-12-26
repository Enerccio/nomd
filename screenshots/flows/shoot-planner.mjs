// The cooking planner of the Inventory: the questions to tap and the dish to confirm. The fake model is told its answers one by one (the queue of
// llm/mock-llm.mjs); nothing is confirmed, but the conversation and the country stay, so it runs on a fresh copy of the state.
import {api, foodId} from '../lib/api.mjs';
import {closeDialog, dialog, idle, llm, login, main, openTab, press, section, snapDialog} from '../lib/shot.mjs';

const until = (page, text) => page.waitForFunction(t => document.body.innerText.includes(t), text, { timeout: 60000 });
const call = (name, args) => llm('/_queue', { toolCalls: [{ name, arguments: args }] });
const say = reply => llm('/_queue', { reply });

await main(async ({ page }) => {
  await api('PUT', '/profile', { country: 'AT' });
  const recipe = await foodId('Chicken and rice');
  await login(page);
  await openTab(page, 'Inventory');

  await section(page, 'planner-questions', async () => {
    await call('ask_user', { questions: [
      { question: 'Which one?', choices: [
        { text: 'Chicken and rice', detail: 'Your own recipe; the chicken is at home and ends soonest' },
        { text: 'Chicken soup', detail: 'Lighter; carrots, celery and noodles are to buy' },
        { text: 'Chicken curry', detail: 'Spicy; rice and coconut milk are to buy' }] },
      { question: 'For how many?', choices: [{ text: '2 portions' }, { text: '3 portions, one for tomorrow' }] }] });
    await say('The chicken breast at home ends first, so all of these use it up.');
    await press(page, 'Cooking planner');
    await idle(page, 600);
    // the demo server has no search source; the hint about it is not what the picture is about
    await dialog(page).getByText('The web search is not available').evaluate(e => { e.style.display = 'none'; }).catch(() => {});
    const area = dialog(page).locator('vaadin-message-input textarea');
    await area.fill('Something that uses up the chicken');
    await area.press('Enter');
    await until(page, 'For how many?');
    await idle(page, 800);
    await snapDialog(page, 'planner-questions');
  });

  await section(page, 'planner-dish', async () => {
    await call('propose_dish', { recipe, portions: 2, day: new Date().toLocaleDateString('sv') });
    await say('**Chicken and rice** for two, from your own recipe.');
    await press(dialog(page), 'Chicken and rice');
    await press(dialog(page), '2 portions');
    await dialog(page).locator('.planner-questions vaadin-button').last().click();
    await until(page, 'What is missing goes on the shopping list');
    await idle(page, 800);
    await page.locator('.planner-scroll').evaluate(e => { e.scrollTop = e.scrollHeight; });
    await idle(page, 400);
    await snapDialog(page, 'planner-dish');
    await closeDialog(page);
  });
});
