// The made-up account of the pictures: Alex's foods, recipes, supplements, about two months of diary, measurements, exercise and
// targets, as a nomd data file (NomdFile.schema.json) that the Diary's Import data reads. Nobody's real diary: the foods are generic,
// their values rounded textbook figures, the days drawn by a seeded random generator, so every run gives the same file for the same day.
//
//   node dataset/alex.mjs [out.json] [--today 2026-12-04]     writes the file (default .run/alex.nomd.json), dated back from today

import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {translateFile} from '../lib/tr.mjs';

const DAYS = 60;

// per 100 g: energy kcal, protein, carbs, fiber, sugars, fat, saturated (g), sodium, potassium, calcium, iron, magnesium, vitamin C (mg), water (g)
const N = ['energy', 'protein', 'carbs', 'fiber', 'sugars', 'fat', 'saturated', 'sodium', 'potassium', 'calcium', 'iron', 'magnesium', 'vitamin_c', 'water'];
const v = (...values) => Object.fromEntries(N.map((n, i) => [n, values[i]]).filter(([, x]) => x !== undefined && x !== null));

// id, name, category, values, portions [key, name, grams], default portion, barcode, brand
const FOODS = [
  ['oats', 'Oat flakes', 'Cereals', { ...v(372, 13, 59, 10, 1.1, 7, 1.2, 4, 360, 50, 4.2, 130, 0, 9), zinc: 3.6, vitamin_b1: 0.46, phosphorus: 410 },
    [['cup', '1 cup', 80], ['tbsp', '1 tbsp', 10]], 'cup', '8590123456789', 'Mill & Co'],
  ['milk', 'Whole milk', 'Dairy', v(64, 3.3, 4.7, 0, 4.7, 3.5, 2.3, 44, 150, 120, 0, 11, 1, 88), [['glass', '1 glass', 250]], 'glass', '8590000000024'],
  ['yogurt', 'Greek yogurt 2 %', 'Dairy', v(73, 9.5, 4, 0, 4, 2, 1.3, 35, 140, 100, 0, 11, 0, 84), [['pot', '1 pot', 150]], 'pot', '8590000000031', 'Hillside'],
  ['banana', 'Banana', 'Fruit', v(89, 1.1, 23, 2.6, 12, 0.3, 0.1, 1, 358, 5, 0.3, 27, 9, 75), [['medium', '1 medium', 118]], 'medium'],
  ['apple', 'Apple', 'Fruit', v(52, 0.3, 14, 2.4, 10, 0.2, 0, 1, 107, 6, 0.1, 5, 5, 86), [['medium', '1 medium', 180]], 'medium'],
  ['blueberries', 'Blueberries', 'Fruit', v(57, 0.7, 14, 2.4, 10, 0.3, 0, 1, 77, 6, 0.3, 6, 10, 84), [['handful', '1 handful', 50]], null],
  ['egg', 'Egg', 'Eggs', v(143, 12.6, 0.7, 0, 0.4, 9.5, 3.1, 142, 138, 56, 1.8, 12, 0, 76), [['large', '1 large', 60]], 'large'],
  ['bread', 'Wholegrain bread', 'Bakery', v(247, 13, 41, 7, 6, 3.4, 0.7, 450, 250, 107, 2.5, 75, 0, 38), [['slice', '1 slice', 40]], 'slice', '8590000000048', 'Corner Bakery'],
  ['butter', 'Butter', 'Dairy', v(717, 0.9, 0.1, 0, 0.1, 81, 51, 11, 24, 24, 0, 2, 0, 16), [['tsp', '1 tsp', 5]], null],
  ['cheese', 'Gouda cheese', 'Dairy', v(356, 25, 2.2, 0, 2.2, 27, 18, 820, 120, 700, 0.2, 29, 0, 41), [['slice', '1 slice', 20]], 'slice'],
  ['chicken', 'Chicken breast', 'Meat', v(120, 22.5, 0, 0, 0, 2.6, 0.6, 45, 330, 5, 0.4, 28, 0, 74), [], null],
  ['salmon', 'Salmon fillet', 'Fish', v(208, 20, 0, 0, 0, 13, 3.1, 59, 363, 9, 0.3, 27, 0, 64), [['fillet', '1 fillet', 125]], null],
  ['rice', 'Basmati rice', 'Cereals', v(356, 8, 78, 1.3, 0.2, 0.9, 0.2, 2, 100, 10, 0.8, 25, 0, 12), [], null],
  ['pasta', 'Pasta', 'Cereals', v(357, 12.5, 72, 3, 3, 1.5, 0.3, 6, 200, 20, 1.3, 50, 0, 10), [], null],
  ['potato', 'Potatoes', 'Vegetables', v(77, 2, 17, 2.2, 0.8, 0.1, 0, 6, 421, 12, 0.8, 23, 20, 79), [['medium', '1 medium', 170]], null],
  ['lentils', 'Brown lentils', 'Legumes', v(353, 25, 60, 11, 2, 1.1, 0.2, 6, 680, 35, 6.5, 47, 4, 10), [], null],
  ['tomatoes', 'Canned tomatoes', 'Vegetables', v(21, 1.2, 3.5, 1, 3, 0.2, 0, 140, 220, 30, 0.6, 12, 9, 93), [['can', '1 can', 400]], null, '8590000000079'],
  ['carrot', 'Carrot', 'Vegetables', v(41, 0.9, 10, 2.8, 4.7, 0.2, 0, 69, 320, 33, 0.3, 12, 6, 88), [['medium', '1 medium', 60]], null],
  ['onion', 'Onion', 'Vegetables', v(40, 1.1, 9.3, 1.7, 4.2, 0.1, 0, 4, 146, 23, 0.2, 10, 7, 89), [['medium', '1 medium', 110]], null],
  ['broccoli', 'Broccoli', 'Vegetables', v(34, 2.8, 6.6, 2.6, 1.7, 0.4, 0, 33, 316, 47, 0.7, 21, 89, 89), [], null],
  ['spinach', 'Baby spinach', 'Vegetables', v(23, 2.9, 3.6, 2.2, 0.4, 0.4, 0.1, 79, 558, 99, 2.7, 79, 28, 91), [['handful', '1 handful', 30]], null],
  ['olive-oil', 'Olive oil', 'Oils', v(884, 0, 0, 0, 0, 100, 14, 2, 1, 1, 0.6, 0, 0, 0), [['tbsp', '1 tbsp', 13]], 'tbsp'],
  ['almonds', 'Almonds', 'Nuts', v(579, 21, 22, 12.5, 4.4, 50, 3.8, 1, 733, 269, 3.7, 270, 0, 4), [['handful', '1 handful', 30]], 'handful'],
  ['peanut-butter', 'Peanut butter', 'Nuts', v(588, 25, 20, 6, 9, 50, 10, 17, 649, 43, 1.9, 154, 0, 2), [['tbsp', '1 tbsp', 16]], 'tbsp', '8590000000055', 'Nutty'],
  ['dark-chocolate', 'Dark chocolate 70 %', 'Sweets', v(598, 7.8, 46, 11, 24, 43, 24, 20, 715, 73, 12, 228, 0, 1), [['row', '1 row', 25]], null, '8590000000062', 'Cocoa Hill'],
  ['coffee', 'Coffee', 'Drinks', { ...v(2, 0.1, 0, 0, 0, 0, 0, 2, 49, 2, 0, 3, 0, 99), caffeine: 40 }, [['cup', '1 cup', 200]], 'cup'],
  ['orange-juice', 'Orange juice', 'Drinks', v(45, 0.7, 10, 0.2, 8.4, 0.2, 0, 1, 200, 11, 0.2, 11, 50, 88), [['glass', '1 glass', 250]], 'glass'],
  ['hummus', 'Hummus', 'Legumes', v(166, 8, 14, 6, 0.3, 9.6, 1.4, 380, 228, 38, 2.4, 71, 0, 65), [['tbsp', '1 tbsp', 15]], null],
  ['tortilla', 'Wheat tortilla', 'Bakery', v(310, 8, 52, 3, 3, 7.5, 3, 600, 130, 120, 3, 20, 0, 31), [['piece', '1 piece', 60]], 'piece'],
];

// supplements: values per unit (a whey scoop weighs 30 g)
const SUPPLEMENTS = [
  ['whey', 'Whey protein', 'scoop', { energy: 120, protein: 24, carbs: 3, sugars: 2, fat: 1.5, saturated: 1, calcium: 130, sodium: 60 }, 'Strong Co'],
  ['vitamin-d', 'Vitamin D3 2000 IU', 'capsule', { vitamin_d: 2000 }],
  ['magnesium', 'Magnesium 200 mg', 'tablet', { magnesium: 200 }],
  ['fish-oil', 'Fish oil', 'capsule', { energy: 9, fat: 1, epa: 0.18, dha: 0.12 }],
];

// recipes: id, name, category, ingredients [food, grams], cooked weight, portions (by count: [key, name, null, servings]; by weight: [key, name, grams])
const RECIPES = [
  ['chili', 'Vegetable chili', 'Mains', [['tomatoes', 800], ['lentils', 200], ['onion', 110], ['carrot', 120], ['olive-oil', 20]], 1430,
    [['plate', '1 plate', null, 5], ['bowl', 'Large bowl', 450]]],
  ['pancakes', 'Banana pancakes', 'Breakfast', [['oats', 80], ['banana', 236], ['milk', 150], ['egg', 60]], 480,
    [['plate', '1 plate', null, 2]]],
  ['lentil-soup', 'Lentil soup', 'Soups', [['lentils', 250], ['carrot', 150], ['onion', 110], ['tomatoes', 400], ['olive-oil', 15]], 1800,
    [['bowl', '1 bowl', 350]]],
  ['chicken-rice', 'Chicken and rice', 'Mains', [['chicken', 300], ['rice', 150], ['broccoli', 250], ['olive-oil', 13]], 1050,
    [['portion', '1 portion', null, 3]]],
];

// the meals of a day, picked by a seeded random generator: [meal, time, [food, amount, portion?]...]
const BREAKFASTS = [
  [['oats', 1, 'cup'], ['milk', 200], ['banana', 1, 'medium'], ['coffee', 1, 'cup']],
  [['pancakes', 1, 'plate'], ['coffee', 1, 'cup']],
  [['bread', 2, 'slice'], ['butter', 10], ['egg', 2, 'large'], ['coffee', 1, 'cup']],
  [['yogurt', 1, 'pot'], ['blueberries', 80], ['almonds', 1, 'handful'], ['orange-juice', 1, 'glass']],
];
const LUNCHES = [
  [['chicken-rice', 1, 'portion']],
  [['lentil-soup', 1, 'bowl'], ['bread', 1, 'slice']],
  [['tortilla', 2, 'piece'], ['chicken', 120], ['hummus', 3, 'tbsp'], ['spinach', 1, 'handful']],
  [['chili', 1, 'plate'], ['bread', 1, 'slice']],
];
const DINNERS = [
  [['salmon', 1, 'fillet'], ['potato', 250], ['broccoli', 150], ['olive-oil', 1, 'tbsp']],
  [['bread', 2, 'slice'], ['cheese', 2, 'slice'], ['spinach', 1, 'handful']],
  [['chili', 1, 'bowl']],
  [['chicken', 150], ['rice', 70], ['spinach', 2, 'handful'], ['olive-oil', 1, 'tbsp']],
  [['pasta', 90], ['tomatoes', 200], ['cheese', 1, 'slice']],
];
const SNACKS = [
  [['apple', 1, 'medium']], [['almonds', 1, 'handful']], [['dark-chocolate', 1, 'row']], [['banana', 1, 'medium']],
  [['peanut-butter', 1, 'tbsp'], ['apple', 1, 'medium']], [['yogurt', 1, 'pot']],
];
// the day of the pictures ("today"): a full ordinary day; lunch is a group of foods (one dish), the evening yogurt is planned
const BOWL = { bundle: 'bowl', bundleName: 'Chicken bowl' };
const TODAY = {
  Breakfast: [['07:40', 'oats', 60], ['07:40', 'banana', 1, 'medium'], ['07:40', 'milk', 200], ['07:45', 'coffee', 1, 'cup']],
  Lunch: [['12:30', 'chicken', 150, null, BOWL], ['12:30', 'rice', 70, null, BOWL], ['12:30', 'broccoli', 150, null, BOWL]],
  Dinner: [['19:00', 'chili', 1, 'plate'], ['19:00', 'bread', 1, 'slice']],
  Snacks: [['16:00', 'apple', 1, 'medium'], ['16:00', 'almonds', 1, 'handful'], ['21:00', 'yogurt', 1, 'pot', { planned: true }]],
};
const EXERCISE = [['Running, 9.6 km/h', 35, 390], ['Cycling, leisure', 50, 330], ['Walking, brisk', 45, 210], ['Strength training', 40, 190]];

function random(seed) {          // mulberry32
  return () => {
    seed |= 0; seed = seed + 0x6D2B79F5 | 0;
    let t = Math.imul(seed ^ seed >>> 15, 1 | seed);
    t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t;
    return ((t ^ t >>> 14) >>> 0) / 4294967296;
  };
}

const iso = d => d.toISOString().slice(0, 10);

export function makeFile(today = new Date()) {
  const rnd = random(20261204);
  const pick = list => list[Math.floor(rnd() * list.length)];
  const end = new Date(Date.UTC(today.getFullYear(), today.getMonth(), today.getDate()));
  const day = n => { const d = new Date(end); d.setUTCDate(d.getUTCDate() - n); return iso(d); };

  const foods = FOODS.map(([id, name, category, nutrients, portions, def, barcode, brand]) => ({
    id, name, kind: 'food', category, ...(brand ? { brand } : {}), source: 'custom', sourceId: id, provenance: 'label', nutrients,
    portions: portions.map(([key, pname, grams]) => ({ key, name: pname, grams })),
    ...(def ? { defaultPortion: def } : {}), ...(barcode ? { barcodes: [barcode] } : {}),
  }));
  for (const [id, name, unit, nutrients, brand] of SUPPLEMENTS) {
    foods.push({ id, name, kind: 'supplement', category: 'Supplements', ...(brand ? { brand } : {}), source: 'custom', sourceId: id, unitName: unit, nutrients,
      portions: [{ key: unit, name: '1 ' + unit, ...(id === 'whey' ? { grams: 30 } : {}) }], defaultPortion: unit });
  }
  for (const [id, name, category, ingredients, cooked, portions] of RECIPES) {
    foods.push({ id, name, kind: 'recipe', category, source: 'custom', sourceId: id,
      recipe: { ingredients: ingredients.map(([ref, grams]) => ({ food: { ref }, grams })), ...(cooked ? { cookedWeight: cooked } : {}) },
      portions: portions.map(([key, pname, grams, servings]) => ({ key, name: pname, ...(grams ? { grams } : {}), ...(servings ? { servings } : {}) })),
      defaultPortion: portions[0][0] });
  }

  const entry = (meal, time) => ([ref, amount, portion, extra]) => ({ food: { ref }, amount, ...(portion ? { portion } : {}), meal, time, ...(extra || {}) });
  const diary = [], biometrics = [], exercise = [];
  for (let n = DAYS - 1; n >= 0; n--) {
    const d = day(n);
    let entries;
    if (n === 0) {
      entries = Object.entries(TODAY).flatMap(([meal, rows]) => rows.map(([time, ref, amount, portion, extra]) => entry(meal, time)([ref, amount, portion, extra])));
    } else {
      entries = [
        ...pick(BREAKFASTS).map(entry('Breakfast', '07:30')),
        ...pick(LUNCHES).map(entry('Lunch', '12:30')),
        ...pick(DINNERS).map(entry('Dinner', '19:00')),
        ...(rnd() < 0.3 ? [] : pick(SNACKS).map(entry('Snacks', '16:00'))),
      ];
      if (n % 7 === 2) entries.push(...pick(SNACKS).map(entry('Snacks', '21:00')));
    }
    // a few days without a diary (none in the last two weeks), so the calendar and the streaks have gaps
    if (n > 14 && rnd() < 0.07) continue;
    // the last twelve days are all finished (the streak), before them most of them
    diary.push({ day: d, completed: n > 0 && (n <= 12 || rnd() < 0.75), entries });

    // weight: from 78.2 kg two months ago to 76.4 kg today, measured about twice a week (and today)
    const weight = 76.4 + (78.2 - 76.4) * n / (DAYS - 1) + (n === 0 || n === DAYS - 1 ? 0 : (rnd() - 0.5) * 0.5);
    if (n === 0 || n === DAYS - 1 || rnd() < 0.3) biometrics.push({ metric: 'weight', at: d + 'T07:15:00', value: Math.round(weight * 10) / 10, origin: 'manual' });
    if (n === 0 || n % 14 === 5) biometrics.push({ metric: 'body_fat', at: d + 'T07:16:00', value: n === 0 ? 19.5 : Math.round((19.5 + n * 0.03 + rnd() * 0.4) * 10) / 10, origin: 'manual' });
    biometrics.push({ metric: 'sleep', at: d, value: Math.round((6.4 + rnd() * 1.8) * 10) / 10, origin: 'manual' });
    biometrics.push({ metric: 'resting_hr', at: d, value: Math.round(56 + rnd() * 6), origin: 'manual' });
    if (n > 0 && n % 2 === 1 && rnd() < 0.8) {
      const [name, minutes, energy] = pick(EXERCISE);
      exercise.push({ day: d, name, minutes, energy, origin: 'manual' });
    }
  }
  biometrics.push({ metric: 'height', at: day(DAYS - 1), value: 178, origin: 'manual' });
  const UNITS = { weight: 'kg', body_fat: '%', sleep: 'h', resting_hr: 'bpm', height: 'cm' };
  for (const one of biometrics) one.unit = UNITS[one.metric];

  const targets = [
    { nutrient: 'protein', minimum: 110 }, { nutrient: 'fiber', minimum: 30 }, { nutrient: 'calcium', minimum: 1000 },
    { nutrient: 'iron', minimum: 8 }, { nutrient: 'magnesium', minimum: 400, upperLimit: 350 }, { nutrient: 'vitamin_d', upperLimit: 4000 },
    { nutrient: 'zinc', upperLimit: 40 },
  ];
  return translateFile({ format: 'nomd', version: 1, exportedAt: new Date().toISOString(), generator: 'nomd screenshots (made-up data)',
    foods, diary, biometrics, exercise, targets });
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const here = path.dirname(fileURLToPath(import.meta.url));
  const out = process.argv[2] && !process.argv[2].startsWith('--') ? process.argv[2] : path.join(here, '..', '.run', 'alex.nomd.json');
  const t = process.argv.indexOf('--today');
  const file = makeFile(t > 0 ? new Date(process.argv[t + 1] + 'T12:00:00') : new Date());
  fs.mkdirSync(path.dirname(out), { recursive: true });
  fs.writeFileSync(out, JSON.stringify(file, null, 1));
  console.log(`wrote ${out}: ${file.foods.length} foods, ${file.diary.length} days, ${file.biometrics.length} biometrics, ${file.exercise.length} exercises`);
}
