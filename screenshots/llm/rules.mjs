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

// the diary assistant: "Why is my protein low today?" (flows/shoot-llm.mjs asks it); the numbers are those of the dataset's today
const protein = {
  name: 'chat-protein',
  when: ctx => ctx.system.includes('nutrition assistant of nomd') && /protein/i.test(ctx.last) && !/^Evaluate my day/.test(ctx.last),
  reply: ctx => {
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
  reply: 'A good, ordinary day: **1,535 kcal** of your **1,953 kcal** budget, so there is room for a dinner snack and you stay on '
    + 'course for your target weight.\n\n'
    + '- **Protein** is low: 84 g of your 110 g minimum. The chicken breast gave most of it.\n'
    + '- **Fiber** is fine at 32 g, thanks to the oat flakes and the vegetable chili.\n'
    + '- **Magnesium** is over the 350 mg you set as the limit for supplements: the limit counts your food too.\n\n'
    + 'Suggestions: a pot of Greek yogurt in the evening, a scoop of whey after training, and keep the chili for tomorrow\'s lunch.',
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
        { name: 'change_ingredient', arguments: { number: 2, amount: 2, portion: '1 medium' } },
        { name: 'set_final_weight', arguments: { grams: 350 } },
        { name: 'set_portion', arguments: { name: '1 plate', count: 4 } }] };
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

// Inventory -> Receipts: the receipt of the made-up shop (assets/receipt.png)
const receipt = {
  name: 'receipt',
  when: ctx => ctx.system.includes('You read the receipts of shops'),
  reply: ctx => {
    const filled = called(ctx, 'fill_receipt');
    if (!filled.length) {
      const now = new Date(Date.now() - 5 * 3600e3);   // as in dataset/pictures.mjs
      const two = n => String(n).padStart(2, '0');
      const line = (text, name, kind, amount, unit, packageGrams, price, discount) => ({ text, name, kind, amount, unit, packageGrams, price, discount, search: name });
      return { toolCalls: [{ name: 'fill_receipt', arguments: {
        shop: 'Greenfield Market', date: `${now.getFullYear()}-${two(now.getMonth() + 1)}-${two(now.getDate())}`, time: '09:42', total: 17.89, currency: 'GBP',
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
      const foods = ['Whole milk', 'Greek yogurt 2 %', 'Banana', 'Basmati rice', 'Chicken breast', 'Canned tomatoes'];
      const scanned = name => Number(new RegExp('^(\\d+)\\. ' + name, 'm').exec(filled[0].result)?.[1]) || undefined;
      const matches = foods.map((name, i) => scanned(name) ? { line: i + 1, scanned: scanned(name) }
        : { line: i + 1, food: idOf(filled, new RegExp("the user's own: " + name + ' \\[')) }).filter(m => m.food || m.scanned);
      return { toolCalls: [{ name: 'match_lines', arguments: { matches } }] };
    }
    return 'Everything could be read.';
  },
};

/** The number of `pattern` in a line of the system prompt: "food" ([food 11]) or "item" (- #12 ...). */
function atHome(ctx, name, what) {
  const line = ctx.system.split('\n').find(l => new RegExp('^- #\\d+ ' + name).test(l) || (what === 'food' && l.includes(name + ' [food ')));
  return (what === 'item' ? /#(\d+)/ : new RegExp(name + ' \\[food ([^\\]]+)\\]')).exec(line ?? '')?.[1];
}

// Inventory -> What should I eat?: the food of flows/03-seed.mjs
const eat = {
  name: 'what-to-eat',
  when: ctx => ctx.system.includes('asks what to eat of what is at home'),
  reply: ctx => {
    if (called(ctx, 'suggest_meals').length) {
      return 'The yogurt has to be eaten in the next two days, so it comes first. The chicken also ends this week.';
    }
    const food = (name, packages, grams) => ({ food: atHome(ctx, name, 'food'), packages, grams });
    return { toolCalls: [{ name: 'suggest_meals', arguments: { meals: [
      { title: 'Yogurt bowl with banana and oats', why: 'Uses the yogurt that ends first; stir it together, nothing to cook.', meal: 'Snacks',
        foods: [food('Greek yogurt 2 %', 1), food('Banana', 1), food('Oat flakes', undefined, 40)] },
      { title: 'Pan-fried chicken', why: 'Closes the gap in protein; ten minutes in the pan.', meal: 'Dinner', foods: [food('Chicken breast', undefined, 180)] }] } }] };
  },
};

// Inventory -> What can I cook?
const cook = {
  name: 'what-to-cook',
  when: ctx => (ctx.body.tools ?? []).some(t => (t.function ?? t).name === 'pick_recipes'),
  reply: ctx => {
    if (called(ctx, 'pick_recipes').length) return 'The banana pancakes work tonight: the yogurt that ends first takes the place of the milk.';
    return { toolCalls: [{ name: 'pick_recipes', arguments: { recipes: [{ recipe: atHome(ctx, 'Banana pancakes', 'food'), why: 'Uses the opened oats and the bananas.', covers: [
      { ingredient: atHome(ctx, 'Whole milk', 'food'), item: '#' + atHome(ctx, 'Greek yogurt 2 %', 'item'), kind: 'replacement', note: 'thinned with a little water' }] }] } }] };
  },
};

const fallback = {
  name: 'default',
  when: () => true,
  reply: 'Noted.',
};

export default [diaryPhotos, recipe, cookware, receipt, eat, cook, foodPhotos, evaluation, review, protein, fallback];
