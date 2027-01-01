// Step 03-model -> 04-seed: what the data file does not hold, made through the HTTP API (lib/api.mjs): Alex's profile (body and
// energy), the supplement stacks, the cookware, and a few deleted things so the Trash has rows.
import {api, foodId} from '../lib/api.mjs';
import {tr} from '../lib/tr.mjs';

await api('PUT', '/profile', {
  sex: 'male', age: 34, height: 178, heightUnit: 'cm', weightUnit: 'kg', targetWeight: 72, bmrFormula: 'mifflin_st_jeor',
  computeTdee: true, activityLevel: 'slightly_active', automaticCalories: true, calorieChange: 400,
});

const item = async (name, amount, portion) => ({ food: await foodId(name), amount, portion });
await api('POST', '/stacks', { name: tr('Morning'), time: '08:00', days: [], autoLog: false, items: [
  await item('Vitamin D3 2000 IU', 1, 'capsule'), await item('Magnesium 200 mg', 1, 'tablet'), await item('Fish oil', 2, 'capsule')] });
await api('POST', '/stacks', { name: tr('Training days'), time: '17:30', days: ['monday', 'wednesday', 'friday'], autoLog: false,
  items: [await item('Whey protein', 1, 'scoop')] });
const old = await api('POST', '/stacks', { name: tr('Old stack'), time: '21:00', days: [], items: [await item('Magnesium 200 mg', 1, 'tablet')] });

for (const [name, emptyWeight, lidWeight] of [['Blue pot', 1120, 330], ['Frying pan', 940], ['Lunch box', 210, 45], ['Glass bowl', 480]]) {
  await api('POST', '/cookware', { name: tr(name), emptyWeight, ...(lidWeight ? { lidWeight } : {}) });
}
const tray = await api('POST', '/cookware', { name: tr('Baking tray'), emptyWeight: 1350 });

// the Trash: a food, a stack, a piece of cookware
const drink = await api('POST', '/foods', { name: tr('Almond drink'), kind: 'food', nutrients: [{ code: 'energy', value: 24 }, { code: 'protein', value: 0.5 }, { code: 'carbs', value: 3 }, { code: 'fat', value: 1.1 }] });
await api('DELETE', '/foods/' + drink.id);
await api('DELETE', '/stacks/' + old.id);
await api('DELETE', '/cookware/' + tray.id);
// the inventory: food at home with dates around today, some of it waiting to be put away
const day = n => new Date(Date.now() + n * 86400000).toLocaleDateString('sv');
const { places } = await api('GET', '/inventory');
const place = kind => places.find(p => p.kind === kind && !p.waiting).id;
const stock = async (name, amount, size, where, until, dateKind = 'best_before', more = {}) => api('POST', '/inventory/items',
  { food: await foodId(name), unit: 'package', amount, size, ...(where ? { place: place(where) } : {}), ...(until === undefined ? {} : { until: day(until), dateKind }), ...more });
await stock('Greek yogurt 2 %', 3, 150, 'fridge', 2, 'use_by');
await stock('Chicken breast', 2, 400, 'freezer', 95, 'best_before');
await stock('Oat flakes', 1, 500, 'room', 160);
const oats = await stock('Oat flakes', 1, 500, 'room', 40);
await api('POST', `/inventory/items/${oats.id}/open`, { day: day(-6) });
await stock('Banana', 6, 120, 'room', undefined);
await stock('Greek yogurt 2 %', 4, 150);
await stock('Chicken breast', 1, 500, undefined, 4, 'use_by');
await api('POST', '/inventory/items', { name: tr('Olive oil'), unit: 'staple', level: 'low', place: place('room') });
console.log('seeded');
