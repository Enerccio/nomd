// Rules of the fake inference server: the first rule whose `when(ctx)` is true answers.
// ctx: { text, system, last, messages, model, stream, wantsJson, hasTools, mode, body }
// A rule answers with `reply` (string, or function(ctx) returning a string or {reply, reasoning, status, message, toolCalls}),
// optionally `reasoning` and `delayMs`. A flow that needs one exact answer queues it instead (POST /_queue, see mock-llm.mjs).
//
// nomd's features run a tool loop: the model calls the server's tools (search_foods, propose_entries, create_food...) and gets
// their results as `tool` messages. A rule plays the loop by stage: what it calls depends on which tools have answered so far.
// It never "sees" a photo: what it says about one is written here, for the made-up pictures of dataset/pictures.mjs.
//
// When a new kind of request shows up, look at GET /_log (or .run/llm-requests.jsonl, .run/last-tools.json), then add a rule.

import {say, tr} from '../lib/tr.mjs';

/** The results of the tools called so far: [{ name, args, result }], oldest first. */
function toolResults(ctx) {
  const calls = {};
  const out = [];
  for (const m of ctx.body.messages ?? []) {
    for (const c of m.tool_calls ?? []) calls[c.id] = { name: c.function.name, args: JSON.parse(c.function.arguments || '{}') };
    if (m.role === 'tool') out.push({ ...(calls[m.tool_call_id] ?? { name: '?' }), result: typeof m.content === 'string' ? m.content : JSON.stringify(m.content) });
  }
  return out;
}
const called = (ctx, name) => toolResults(ctx).filter(r => r.name === name);
/** The id of the food in a search_foods result whose line matches `pattern` ("- Name [food 11] ..."). */
function idOf(results, pattern) {
  for (const r of results) {
    for (const line of r.result.split('\n')) {
      const m = /\[food ([^\]]+)\]/.exec(line);
      if (m && pattern.test(line)) return m[1];
    }
  }
  return null;
}
const userMessages = ctx => (ctx.body.messages ?? []).filter(m => m.role === 'user');

// Diary -> Add from photos: the plate of chicken, rice and broccoli (assets/plate.png)
const diaryPhotos = {
  name: 'diary-photos',
  when: ctx => ctx.system.includes('food logging assistant'),
  reply: ctx => {
    const searches = called(ctx, 'search_foods');
    if (!searches.length) {
      return { toolCalls: [{ name: 'search_foods', arguments: { query: 'chicken breast' } }, { name: 'search_foods', arguments: { query: 'basmati rice cooked' } },
        { name: 'search_foods', arguments: { query: 'broccoli' } }] };
    }
    if (!called(ctx, 'propose_entries').length) {
      const chicken = idOf(searches, /^- Chicken breast \[/) ?? idOf(searches, /chicken/i);
      const rice = idOf(searches, /basmati, cooked/i) ?? idOf(searches, /rice/i);
      const broccoli = idOf(searches, /^- Broccoli \[/) ?? idOf(searches, /broccoli/i);
      return { toolCalls: [{ name: 'propose_entries', arguments: { entries: [
        { food: chicken, amount: 140, note: 'estimated from the photo' },
        { food: rice, amount: 150, note: 'as you wrote' },
        { food: broccoli, amount: 60, note: 'estimated from the photo' }] } }] };
    }
    return 'On the plate I see a **grilled chicken breast**, **white rice** and a few **broccoli florets**.\n\n'
      + '- Chicken breast: your own food, about **140 g** by its size on the plate.\n'
      + '- Rice: **150 g** as you wrote; your *Basmati rice* is the dry one, so I took cooked basmati rice from the database.\n'
      + '- Broccoli: about **60 g**, seven florets.\n\n'
      + 'The amounts of the chicken and the broccoli are estimates: change them in the proposal if you weighed them.';
  },
};

// The iPhone app's Log by words: "2 eggs, a slice of bread with butter and a coffee" (the guide of the app)
const diaryWords = {
  name: 'diary-words',
  when: ctx => ctx.system.includes('food logging assistant') && /2 eggs|2 vajcia/.test(ctx.text),
  reply: ctx => {
    const foods = [['Egg', 2, '1 large'], ['Wholegrain bread', 1, '1 slice'], ['Butter', 10], ['Coffee', 1, '1 cup']];
    const searches = called(ctx, 'search_foods');
    if (!searches.length) return { toolCalls: foods.map(([name]) => ({ name: 'search_foods', arguments: { query: tr(name) } })) };
    if (!called(ctx, 'propose_entries').length) {
      return { toolCalls: [{ name: 'propose_entries', arguments: { entries: foods.map(([name, amount, portion]) => ({
        food: idOf(searches, new RegExp('^- ' + tr(name) + ' [\\[(]')) ?? idOf(searches, new RegExp(tr(name), 'i')), amount, ...(portion ? { portion: tr(portion) } : {}) })) } }] };
    }
    return say('I found all of it among your foods: **2 eggs**, **a slice of wholegrain bread**, **10 g of butter** and **a cup of coffee**. Change the butter if you weighed it.',
      'Všetko som našiel medzi vašimi potravinami: **2 vajcia**, **krajec celozrnného chleba**, **10 g masla** a **šálku kávy**. Ak ste maslo odvážili, upravte jeho množstvo.');
  },
};

// Custom foods -> Foods from photos: the two packages with their labels (assets/crispbread.png, assets/almond-drink.png)
const foodPhotos = {
  name: 'food-photos',
  when: ctx => ctx.hasTools && (ctx.body.tools ?? []).some(t => (t.function ?? t).name === 'create_food')
    && !ctx.system.includes('food logging assistant') && !ctx.system.includes('recipe assistant'),
  reply: ctx => {
    if (!called(ctx, 'search_foods').length) {
      return { toolCalls: [{ name: 'search_foods', arguments: { query: 'Nordic Crunch crispbread' } }, { name: 'search_foods', arguments: { query: 'Green Valley almond drink' } }] };
    }
    if (!called(ctx, 'create_food').length) {
      return { toolCalls: [
        { name: 'create_food', arguments: { food: { name: 'Crispbread rye', brand: 'Nordic Crunch', category: 'Bakery', photo: 1,
          portions: [{ name: '1 slice', grams: 10 }, { name: '1 package', grams: 250 }],
          values: [{ nutrient: 'energy', value: 362 }, { nutrient: 'energy_kj', value: 1520 }, { nutrient: 'fat', value: 1.7 }, { nutrient: 'saturated', value: 0.3 },
            { nutrient: 'carbs', value: 65 }, { nutrient: 'sugars', value: 2.4 }, { nutrient: 'fiber', value: 18 }, { nutrient: 'protein', value: 9.5 }, { nutrient: 'salt', value: 1.1 }] } } },
        { name: 'create_food', arguments: { food: { name: 'Almond drink unsweetened', brand: 'Green Valley', category: 'Drinks', photo: 2,
          portions: [{ name: '1 glass', grams: 250 }, { name: '1 package', grams: 1000 }],
          values: [{ nutrient: 'energy', value: 13 }, { nutrient: 'energy_kj', value: 55 }, { nutrient: 'fat', value: 1.1 }, { nutrient: 'saturated', value: 0.1 },
            { nutrient: 'carbs', value: 0 }, { nutrient: 'sugars', value: 0 }, { nutrient: 'fiber', value: 0.4 }, { nutrient: 'protein', value: 0.4 }, { nutrient: 'salt', value: 0.13 }] } } }] };
    }
    return 'I found **2 products** with a nutrition label, and neither was in your foods or the databases, so I created both from their labels:\n\n'
      + '- **Crispbread rye** (Nordic Crunch): 362 kcal per 100 g, the front from the first photo.\n'
      + '- **Almond drink unsweetened** (Green Valley): 13 kcal per 100 g, from the second photo.\n\n'
      + 'The barcodes were not readable, so the foods have none. Check the values against the packages.';
  },
};

// the printed guide to the iPhone app (flows/07-guide.mjs, ios/GuideShots.swift): its pictures show these days' totals beside the answers
const guideProtein = {
  name: 'guide-protein',
  when: ctx => ctx.system.includes('nutrition assistant of nomd') && /most protein|najviac bielkov/i.test(ctx.last),
  reply: say('You have **98 g** of protein today, right at your target. Most of it comes from three foods:\n\n'
    + '- **Chicken breast** at lunch: 34 g\n- **Greek yogurt** planned as a snack: 14 g\n- **Vegetable chili** at dinner: 12 g\n\n'
    + 'The oat flakes and the milk at breakfast add another 15 g.',
    'Dnes máte **98 g** bielkovín, presne podľa cieľa. Väčšina je z troch potravín:\n\n'
    + '- **Kuracie prsia** na obed: 34 g\n- **Grécky jogurt** naplánovaný ako občerstvenie: 14 g\n- **Zeleninové chilli** na večeru: 12 g\n\n'
    + 'Ovsené vločky a mlieko na raňajky pridali ďalších 15 g.'),
};
const guideEvaluation = {
  name: 'guide-evaluation',
  when: ctx => process.env.SHOT_GUIDE === '1' && /^Evaluate my day/.test(ctx.last),
  reply: say('A light day: **1,265 kcal** of your **1,953 kcal** budget.\n\n'
    + '- **Protein** is low: 64 g of the 98 g you aim for. There was no protein food at dinner.\n'
    + '- **Fiber** is nearly there with 25 g, thanks to the vegetable chili and the wholegrain bread.\n\n'
    + 'Suggestions: add eggs or chicken breast to dinner, and a piece of fruit in the afternoon.',
    'Ľahší deň: **1 265 kcal** z rozpočtu **1 953 kcal**.\n\n'
    + '- **Bielkovín** je málo: 64 g z cieľa 98 g. Na večeru chýbala bielkovinová potravina.\n'
    + '- **Vlákniny** je takmer dosť, 25 g, vďaka zeleninovému chilli a celozrnnému chlebu.\n\n'
    + 'Návrhy: na večeru pridajte vajcia alebo kuracie prsia a popoludní kúsok ovocia.'),
};

// the diary assistant: "Why is my protein low today?" (flows/shoot-llm.mjs asks it); the numbers are those of the dataset's today
const protein = {
  name: 'chat-protein',
  when: ctx => ctx.system.includes('nutrition assistant of nomd') && /protein|bielkov/i.test(ctx.last) && !/^Evaluate my day/.test(ctx.last),
  reply: ctx => {
    if (say(0, 1)) {
      return 'Dnes máte **84 g** z minima **110 g** a väčšina je z dvoch potravín:\n\n'
        + '- **Kuracie prsia** na obed: 34 g\n- **Zeleninové chilli** na večeru: 12 g\n\n'
        + 'Raňajky a občerstvenie boli najmä sacharidy. **Grécky jogurt** (téglik má asi 14 g) alebo **srvátkový proteín** po tréningu by väčšinu rozdielu doplnil.';
    }
    return 'Today you are at **84 g** of your **110 g** minimum, and most of it came from two foods:\n\n'
      + '- **Chicken breast** at lunch: 34 g\n'
      + '- **Vegetable chili** at dinner: 12 g\n\n'
      + 'Breakfast and the snacks were mostly carbohydrates. A **Greek yogurt** (a pot has about 14 g) or your **Whey protein** '
      + 'after training would close most of the gap.';
  },
};

// Diary -> AI evaluation -> Evaluate
const evaluation = {
  name: 'evaluation',
  when: ctx => /^Evaluate my day/.test(ctx.last),
  reply: say('A good, ordinary day: **1,535 kcal** of your **1,953 kcal** budget, so there is room for a dinner snack and you stay on '
    + 'course for your target weight.\n\n'
    + '- **Protein** is low: 84 g of your 110 g minimum. The chicken breast gave most of it.\n'
    + '- **Fiber** is fine at 32 g, thanks to the oat flakes and the vegetable chili.\n'
    + '- **Magnesium** is over the 350 mg you set as the limit for supplements: the limit counts your food too.\n\n'
    + 'Suggestions: a pot of Greek yogurt in the evening, a scoop of whey after training, and keep the chili for tomorrow\'s lunch.',
    'Dobrý, bežný deň: **1 535 kcal** z rozpočtu **1 953 kcal**, takže ostáva miesto na niečo večer a k cieľovej hmotnosti idete podľa plánu.\n\n'
    + '- **Bielkovín** je málo: 84 g z minima 110 g. Väčšinu dali kuracie prsia.\n'
    + '- **Vlákniny** je dosť, 32 g, vďaka ovseným vločkám a zeleninovému chilli.\n\n'
    + 'Návrhy: večer téglik gréckeho jogurtu, po tréningu odmerka srvátkového proteínu a zvyšok chilli zajtra na obed.'),
};

// Statistics -> Reviews -> Review: a week; looks at the usual meals and the weeks before, then writes the review
const review = {
  name: 'review',
  when: ctx => /^Review my /.test(ctx.messages.find(m => m.role === 'user')?.content ?? ''),
  reply: ctx => {
    if (!toolResults(ctx).length) {
      const asked = ctx.messages.find(m => m.role === 'user').content;
      const [, from, to] = /from (\S+) to (\S+?)\./.exec(asked) ?? [];
      return { toolCalls: [
        { name: 'usual_meals', arguments: { from, to } },
        { name: 'periods', arguments: { kind: 'week', until: to, count: 4 } },
        { name: 'reviews', arguments: {} }] };
    }
    if (say(0, 1)) {
      return '## Aký bol týždeň\n\n'
        + 'Zapísali ste **6 zo 7 dní** a v piatich ste zostali pod rozpočtom: v priemere **1 780 kcal** z **1 950 kcal**. '
        + 'Hmotnosť klesla z **76,9 kg** na **76,4 kg**, čo zodpovedá deficitu.\n\n'
        + '## Vaše obvyklé jedlá\n\n'
        + '- **Raňajky** sú stále rovnaké: ovsené vločky s mliekom a banánom, dobrý začiatok s vlákninou.\n'
        + '- **Obed** sa mení najviac; dni so zeleninovým chilli boli najlepšie na vlákninu a bielkoviny.\n'
        + '- **Občerstvenie** dalo pätinu energie, najmä horká čokoláda.\n\n'
        + '## Ciele na budúci týždeň\n\n'
        + '1. Pridajte na obed bielkoviny: grécky jogurt, vajcia alebo kuracie prsia.\n'
        + '2. Chilli si dajte dva dni.\n'
        + '3. Polovicu čokolády vymeňte za ovocie.';
    }
    return '## How the week went\n\n'
      + 'You logged **6 of 7 days** and stayed under your budget on five of them: on average **1,780 kcal** of your **1,950 kcal**. '
      + 'Your weight went from **76.9 kg** to **76.4 kg**, in line with the deficit.\n\n'
      + '## Your usual meals\n\n'
      + '- **Breakfast** is steady: oat flakes with milk and a banana on most days, a good start with fiber.\n'
      + '- **Lunch** varies the most; the days with the vegetable chili were your best for fiber and protein.\n'
      + '- **Snacks** gave a fifth of the energy, mostly from dark chocolate.\n\n'
      + '## Compared with the weeks before\n\n'
      + 'Protein rose from **84 g** to **96 g** a day, still under your **110 g** minimum. Fiber held at **30 g**.\n\n'
      + '## Goals for next week\n\n'
      + '1. Add a protein food to lunch: Greek yogurt, eggs or chicken breast.\n'
      + '2. Keep the chili on two days.\n'
      + '3. Swap half of the chocolate for fruit.';
  },
};

// Recipes -> Assistant: "make it 120 g of oat flakes and 2 bananas, final weight 350 g, 4 portions" on Banana pancakes
const recipe = {
  name: 'recipe-assistant',
  when: ctx => ctx.system.includes('recipe assistant of nomd'),
  reply: ctx => {
    if (!toolResults(ctx).length) {
      return { toolCalls: [
        { name: 'change_ingredient', arguments: { number: 1, amount: 120 } },
        { name: 'change_ingredient', arguments: { number: 2, amount: 2, portion: tr('1 medium') } },
        { name: 'set_final_weight', arguments: { grams: 350 } },
        { name: 'set_portion', arguments: { name: tr('1 plate'), count: 4 } }] };
    }
    if (say(0, 1)) {
      return 'Hotovo: **120 g** ovsených vločiek a **2 banány** (stredné), výsledná hmotnosť **350 g** a *1 tanier* je teraz štvrtina jedla. Ak je recept v poriadku, uložte ho.';
    }
    return 'Done: **120 g** of oat flakes and **2 bananas** (1 medium each), the final weight **350 g**, and *1 plate* is now a quarter of the dish. '
      + 'Save the recipe when it looks right.';
  },
};

// Kitchenware -> From photos: the blue pot on the scale (assets/pot-scale.png)
const cookware = {
  name: 'cookware',
  when: ctx => ctx.system.includes('kitchen assistant of nomd'),
  reply: ctx => {
    if (!toolResults(ctx).length) return { toolCalls: [{ name: 'save_cookware', arguments: { name: 'Blue enamel pot', withoutLid: 1120, withLid: 1450 } }] };
    return 'Saved the **Blue enamel pot**: 1,120 g empty as the scale shows, and the lid 330 g from the 1,450 g with the lid you wrote.';
  },
};

// the texts of the receipt in Slovak
const RECEIPT_SK = {
  'WHOLE MILK 1L': 'MLIEKO PLNOTUC. 1L', 'GRK YOG 2% 500G': 'JOGURT GRECKY 2% 500G', 'BANANAS LOOSE': 'BANANY VOLNE', 'BSMTI RICE 1KG': 'RYZA BASMATI 1KG',
  'CHKN BRST FLT 500G': 'KURACIE PRSIA 500G', 'TINNED TOMS 400G': 'PARADAJKY KONZ. 400G', 'BOTTLE DEPOSIT': 'ZALOHA FLASA', 'DISH SOAP 500ML': 'SAPONAT RIAD 500ML',
  'Bottle deposit': 'Záloha za fľašu', 'Dish soap': 'Saponát na riad',
};

// Inventory -> Receipts: the receipt of the made-up shop (assets/receipt.png)
const receipt = {
  name: 'receipt',
  when: ctx => ctx.system.includes('You read the receipts of shops'),
  reply: ctx => {
    const filled = called(ctx, 'fill_receipt');
    if (!filled.length) {
      const now = new Date(Date.now() - 5 * 3600e3);   // as in dataset/pictures.mjs
      const two = n => String(n).padStart(2, '0');
      const line = (en, name, kind, amount, unit, packageGrams, price, discount) => ({ text: say(en, RECEIPT_SK[en]), name: say(name, RECEIPT_SK[name] ?? tr(name)), kind, amount, unit, packageGrams, price, discount, search: say(name, RECEIPT_SK[name] ?? tr(name)) });
      return { toolCalls: [{ name: 'fill_receipt', arguments: {
        shop: say('Greenfield Market', 'Potraviny Zelené pole'), date: `${now.getFullYear()}-${two(now.getMonth() + 1)}-${two(now.getDate())}`, time: '09:42', total: 17.89, currency: say('GBP', 'EUR'),
        lines: [line('WHOLE MILK 1L', 'Whole milk', 'food', 1, 'package', 1000, 1.45),
          line('GRK YOG 2% 500G', 'Greek yogurt 2 %', 'food', 2, 'package', 500, 3.6, 0.6),
          line('BANANAS LOOSE', 'Banana', 'food', 812, 'gram', undefined, 0.89),
          line('BSMTI RICE 1KG', 'Basmati rice', 'food', 1, 'package', 1000, 3.2),
          line('CHKN BRST FLT 500G', 'Chicken breast', 'food', 1, 'package', 500, 4.75),
          line('TINNED TOMS 400G', 'Canned tomatoes', 'food', 3, 'package', 400, 1.95),
          line('BOTTLE DEPOSIT', 'Bottle deposit', 'deposit', 1, 'piece', undefined, 0.25),
          line('DISH SOAP 500ML', 'Dish soap', 'not_food', 1, 'package', undefined, 1.8)] } }] };
    }
    if (!called(ctx, 'match_lines').length) {
      const foods = ['Whole milk', 'Greek yogurt 2 %', 'Banana', 'Basmati rice', 'Chicken breast', 'Canned tomatoes'].map(tr);
      const scanned = name => Number(new RegExp('^(\\d+)\\. ' + name, 'm').exec(filled[0].result)?.[1]) || undefined;
      const matches = foods.map((name, i) => scanned(name) ? { line: i + 1, scanned: scanned(name) }
        : { line: i + 1, food: idOf(filled, new RegExp("the user's own: " + name + ' \\[')) }).filter(m => m.food || m.scanned);
      return { toolCalls: [{ name: 'match_lines', arguments: { matches } }] };
    }
    return say('Everything could be read.', 'Všetko sa dalo prečítať.');
  },
};

/** The number of `pattern` in a line of the system prompt: "food" ([food 11]) or "item" (- #12 ...). */
function atHome(ctx, english, what) {
  const name = tr(english);
  const line = ctx.system.split('\n').find(l => new RegExp('^- #\\d+ ' + name).test(l) || (what === 'food' && l.includes(name + ' [food ')));
  return (what === 'item' ? /#(\d+)/ : new RegExp(name + ' \\[food ([^\\]]+)\\]')).exec(line ?? '')?.[1];
}

// Inventory -> What should I eat?: the food of flows/03-seed.mjs
const eat = {
  name: 'what-to-eat',
  when: ctx => ctx.system.includes('asks what to eat of what is at home'),
  reply: ctx => {
    if (called(ctx, 'suggest_meals').length) {
      return say('The yogurt has to be eaten in the next two days, so it comes first. The chicken also ends this week.',
        'Jogurt treba zjesť do dvoch dní, preto je prvý. Aj kuracie prsia končia tento týždeň.');
    }
    const food = (name, packages, grams) => ({ food: atHome(ctx, name, 'food'), packages, grams });
    return { toolCalls: [{ name: 'suggest_meals', arguments: { meals: [
      { title: say('Yogurt bowl with banana and oats', 'Jogurt s banánom a vločkami'), why: say('Uses the yogurt that ends first; stir it together, nothing to cook.', 'Využije jogurt, ktorý končí prvý; stačí zamiešať, nič sa nevarí.'), meal: tr('Snacks'),
        foods: [food('Greek yogurt 2 %', 1), food('Banana', 1), food('Oat flakes', undefined, 40)] },
      { title: say('Pan-fried chicken', 'Kuracie prsia na panvici'), why: say('Closes the gap in protein; ten minutes in the pan.', 'Doplní chýbajúce bielkoviny; desať minút na panvici.'), meal: tr('Dinner'), foods: [food('Chicken breast', undefined, 180)] }] } }] };
  },
};

// Inventory -> What can I cook?
const cook = {
  name: 'what-to-cook',
  when: ctx => (ctx.body.tools ?? []).some(t => (t.function ?? t).name === 'pick_recipes'),
  reply: ctx => {
    if (called(ctx, 'pick_recipes').length) return say('The banana pancakes work tonight: the yogurt that ends first takes the place of the milk.', 'Banánové lievance dnes vyjdú: jogurt, ktorý končí prvý, nahradí mlieko.');
    return { toolCalls: [{ name: 'pick_recipes', arguments: { recipes: [{ recipe: atHome(ctx, 'Banana pancakes', 'food'), why: say('Uses the opened oats and the bananas.', 'Využije otvorené vločky a banány.'), covers: [
      { ingredient: atHome(ctx, 'Whole milk', 'food'), item: '#' + atHome(ctx, 'Greek yogurt 2 %', 'item'), kind: 'replacement', note: say('thinned with a little water', 'zriedený trochou vody') }] }] } }] };
  },
};

const fallback = {
  name: 'default',
  when: () => true,
  reply: 'Noted.',
};

export default [diaryWords, diaryPhotos, recipe, cookware, receipt, eat, cook, foodPhotos, guideEvaluation, evaluation, review, guideProtein, protein, fallback];
