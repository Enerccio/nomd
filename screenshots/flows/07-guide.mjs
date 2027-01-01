// Step 07-language -> 08-guide: what the printed guide to the iPhone app (guide/) shows and the manual's pictures do not need, made through the
// HTTP API: water, exercise and a stack today, a stored recipe, plans and a shopping list, a basket, a receipt, blood tests, offers of and to
// another user, and what the fake model wrote (an evaluation, a review, a planner conversation).
import fs from 'node:fs';
import path from 'node:path';
import {api, foodId, login} from '../lib/api.mjs';
import {llm, root, sleep, users} from '../lib/shot.mjs';
import {say, tr} from '../lib/tr.mjs';

const day = n => { const d = new Date(); d.setDate(d.getDate() + n); return d.toLocaleDateString('sv'); };
const asset = name => fs.readFileSync(path.join(root, 'assets', name + '.png')).toString('base64');
const part = async (name, fn) => {
  try { await fn(); console.log('  ok  ', name); } catch (e) { console.log('  FAIL', name, String(e.message || e).slice(0, 400)); process.exitCode = 1; }
};

await part('today', async () => {
  await api('PUT', '/days/' + day(0), { waterAdd: 1000 });
  await api('POST', `/days/${day(0)}/exercises`, { activity: '17165', minutes: 40, time: '17:15' });   // walking the dog
  const stack = (await api('GET', '/stacks')).find(s => s.name === tr('Morning'));
  await api('PUT', `/days/${day(0)}/stacks/${stack.id}`, { taken: true });
  await api('PUT', '/profile', { country: say('GB', 'SK') });
});

await part('storage', async () => {
  const pieces = await api('GET', '/cookware');
  const pot = pieces.find(p => p.name === tr('Blue pot')), box = pieces.find(p => p.name === tr('Lunch box'));
  await api('PUT', '/cookware/' + pot.id, { name: pot.name, emptyWeight: 1120, lidWeight: 330, photo: asset('pot-scale') });
  const chili = await foodId('Vegetable chili');
  await api('POST', `/foods/${chili}/storage`, { madeOn: day(-1) });
  await api('PUT', `/foods/${chili}/storage`, { cookware: pot.id, place: 'fridge', madeOn: day(-1), keepForDays: 4 });
  await api('POST', `/foods/${chili}/storage/weigh`, { scale: 1880 });   // 760 g left
  const soup = await foodId('Lentil soup');
  await api('POST', `/foods/${soup}/storage`, { madeOn: day(-9) });
  await api('PUT', `/foods/${soup}/storage`, { cookware: box.id, place: 'freezer', madeOn: day(-9), keepForDays: 90 });
  await api('POST', `/foods/${soup}/storage/weigh`, { scale: (box.emptyWeight ?? 0) + 540 });
});

await part('places', async () => {   // made on the first start, in the language of that time
  for (const place of (await api('GET', '/inventory')).places) {
    const name = { Fridge: say('Fridge', 'Chladnička'), Freezer: say('Freezer', 'Mraznička'), Pantry: say('Pantry', 'Špajza') }[place.name];
    if (name && name !== place.name) await api('PUT', '/inventory/places/' + place.id, { name, kind: place.kind });
  }
});

await part('shopping', async () => {
  await api('POST', '/plans', { recipe: await foodId('Chicken and rice'), day: day(1), shopping: true });
  await api('POST', '/shopping/list', { name: tr('Lemons'), unit: 'piece', amount: 3 });
  await api('POST', '/shopping/list', { name: tr('Baking paper'), notFood: true });
  for (const name of ['Whole milk', 'Whole milk', 'Wholegrain bread', 'Dark chocolate 70 %']) {
    await api('POST', '/shopping/trips/open/scan', { key: crypto.randomUUID(), food: await foodId(name) });
  }
});

await part('receipt', async () => {
  await api('POST', '/receipts', { key: crypto.randomUUID(), files: [{ name: 'receipt.png', data: asset('receipt') }] });
  for (let i = 0; i < 40 && !(await api('GET', '/receipts')).some(r => r.status === 'draft'); i++) await sleep(1000);
  if (!(await api('GET', '/receipts')).some(r => r.status === 'draft')) throw new Error('not read');
});

await part('bloodwork', async () => {
  const lab = say('City laboratory', 'Mestské laboratórium');
  const values = [[-300, 5.6, 48, 13, 5.4, 1.2], [-150, 5.2, 61, 14.1, 5.2, 1.3], [-12, 4.8, 82, 14.6, 4.9, 1.4]];
  for (const [n, cholesterol, vitaminD, iron, glucose, hdl] of values) {
    await api('POST', '/lab/reports', { day: day(n), time: '07:30', lab, results: [
      { marker: 'cholesterol', value: cholesterol, unit: 'mmol/L', low: 2.9, high: 5 }, { marker: 'hdl', value: hdl, unit: 'mmol/L', low: 1 },
      { marker: 'glucose', value: glucose, unit: 'mmol/L', low: 3.9, high: 5.6 }, { marker: 'vitamin_d', value: vitaminD, unit: 'nmol/L', low: 75, high: 200 },
      { marker: 'iron', value: iron, unit: 'µmol/L', low: 11, high: 28 }] });
  }
});

await part('sharing', async () => {
  await api('POST', '/shares', { to: 'sam', food: await foodId('Lentil soup'), message: say('For the weekend', 'Na víkend') });
  await login({ login: 'sam', password: 'nomd-demo-sam' });
  const bread = await api('POST', '/foods', { name: tr('Nut bread'), kind: 'food', category: tr('Bakery'),
    portions: [{ key: 'slice', name: tr('1 slice'), grams: 45 }], defaultPortion: 'slice', nutrients: Object.entries({ energy: 289, protein: 10.5, carbs: 41, fiber: 6.2,
      sugars: 2.8, fat: 8.4, saturated: 1.1, sodium: 430, magnesium: 68, iron: 2.4 }).map(([code, value]) => ({ code, value })) });
  await api('POST', '/shares', { to: 'alex', food: bread.id, message: say('My mum\'s bread, try it!', 'Chlieb od mamy, ochutnaj!') });
  await login(users.admin);
});

await part('model', async () => {
  await api('POST', `/days/${day(-1)}/evaluate`, {});
  await api('POST', '/reviews', { period: 'week', day: day(-7) });
  await llm('/_queue', { toolCalls: [{ name: 'ask_user', arguments: { questions: [
    { question: say('Which one?', 'Čo z toho?'), choices: [
      { text: tr('Chicken and rice'), detail: say('Your own recipe; the chicken is at home and ends soonest', 'Váš vlastný recept; kuracie prsia sú doma a končia najskôr') },
      { text: say('Chicken soup', 'Slepačí vývar'), detail: say('Lighter; carrots, celery and noodles are to buy', 'Ľahšie; treba kúpiť mrkvu, zeler a rezance') }] },
    { question: say('For how many?', 'Pre koľkých?'), choices: [{ text: say('2 portions', '2 porcie') }, { text: say('3 portions, one for tomorrow', '3 porcie, jedna na zajtra') }] }] } }] });
  await llm('/_queue', { reply: say('The chicken breast at home ends first, so both of these use it up.', 'Kuracie prsia doma končia ako prvé, preto ich oboje využije.') });
  const chat = crypto.randomUUID();
  await api('POST', '/assistant/planner', { id: chat, text: say('Something that uses up the chicken', 'Niečo, čo minie kuracie prsia') });
  for (let i = 0; i < 40; i++) {
    const { chats } = await api('GET', '/assistant/planner');
    if (chats.length && (await api('GET', '/assistant/planner/' + chats[0].id)).questions.length) return;
    await sleep(1000);
  }
  throw new Error('the planner asked nothing');
});
