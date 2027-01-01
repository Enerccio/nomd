// The language of the made-up data (SHOT_LANG: `en` by default, or `sk`): names of foods, portions, shops and what the fake
// model says. The dataset and the flows are written in English; `tr` gives the name in the language of the pictures.
export const lang = process.env.SHOT_LANG || 'en';

const SK = {
  // foods
  'Oat flakes': 'Ovsené vločky', 'Whole milk': 'Plnotučné mlieko', 'Greek yogurt 2 %': 'Grécky jogurt 2 %', 'Banana': 'Banán', 'Apple': 'Jablko',
  'Blueberries': 'Čučoriedky', 'Egg': 'Vajce', 'Wholegrain bread': 'Celozrnný chlieb', 'Butter': 'Maslo', 'Gouda cheese': 'Syr gouda',
  'Chicken breast': 'Kuracie prsia', 'Salmon fillet': 'Filet z lososa', 'Basmati rice': 'Ryža basmati', 'Pasta': 'Cestoviny', 'Potatoes': 'Zemiaky',
  'Brown lentils': 'Hnedá šošovica', 'Canned tomatoes': 'Paradajky v konzerve', 'Carrot': 'Mrkva', 'Onion': 'Cibuľa', 'Broccoli': 'Brokolica',
  'Baby spinach': 'Baby špenát', 'Olive oil': 'Olivový olej', 'Almonds': 'Mandle', 'Peanut butter': 'Arašidové maslo',
  'Dark chocolate 70 %': 'Horká čokoláda 70 %', 'Coffee': 'Káva', 'Orange juice': 'Pomarančový džús', 'Hummus': 'Hummus', 'Wheat tortilla': 'Pšeničná tortilla',
  'Whey protein': 'Srvátkový proteín', 'Vitamin D3 2000 IU': 'Vitamín D3 2000 IU', 'Magnesium 200 mg': 'Horčík 200 mg', 'Fish oil': 'Rybí olej',
  'Vegetable chili': 'Zeleninové chilli', 'Banana pancakes': 'Banánové lievance', 'Lentil soup': 'Šošovicová polievka', 'Chicken and rice': 'Kura s ryžou',
  'Chicken bowl': 'Kuracia miska', 'Almond drink': 'Mandľový nápoj', 'Nut bread': 'Orechový chlieb', 'Lemons': 'Citróny', 'Baking paper': 'Papier na pečenie',
  // brands
  'Mill & Co': 'Mlyn & syn', 'Hillside': 'Horské stráne', 'Corner Bakery': 'Pekáreň na rohu', 'Nutty': 'Oriešok', 'Cocoa Hill': 'Kakaový vrch', 'Strong Co': 'Silák',
  // categories
  'Cereals': 'Obilniny', 'Dairy': 'Mliečne výrobky', 'Fruit': 'Ovocie', 'Eggs': 'Vajcia', 'Bakery': 'Pečivo', 'Meat': 'Mäso', 'Fish': 'Ryby',
  'Vegetables': 'Zelenina', 'Legumes': 'Strukoviny', 'Oils': 'Oleje', 'Nuts': 'Orechy', 'Sweets': 'Sladkosti', 'Drinks': 'Nápoje',
  'Supplements': 'Doplnky výživy', 'Mains': 'Hlavné jedlá', 'Breakfast': 'Raňajky', 'Soups': 'Polievky',
  // portions and units
  '1 cup': '1 šálka', '1 tbsp': '1 PL', '1 glass': '1 pohár', '1 pot': '1 téglik', '1 medium': '1 stredný kus', '1 handful': '1 hrsť', '1 large': '1 veľké',
  '1 slice': '1 krajec', '1 tsp': '1 ČL', '1 fillet': '1 filet', '1 can': '1 konzerva', '1 row': '1 riadok', '1 piece': '1 kus', '1 plate': '1 tanier',
  'Large bowl': 'Veľká miska', '1 bowl': '1 miska', '1 portion': '1 porcia', 'scoop': 'odmerka', 'capsule': 'kapsula', 'tablet': 'tableta',
  '1 scoop': '1 odmerka', '1 capsule': '1 kapsula', '1 tablet': '1 tableta',
  // exercise
  'Running, 9.6 km/h': 'Beh, 9,6 km/h', 'Cycling, leisure': 'Bicyklovanie, rekreačne', 'Walking, brisk': 'Svižná chôdza', 'Strength training': 'Silový tréning',
  // stacks, kitchenware
  'Morning': 'Ráno', 'Training days': 'Tréningové dni', 'Old stack': 'Stará kombinácia', 'Blue pot': 'Modrý hrniec', 'Frying pan': 'Panvica',
  'Lunch box': 'Krabička na obed', 'Glass bowl': 'Sklenená misa', 'Baking tray': 'Plech na pečenie',
  // meal groups (the names the user gives them in the web's settings)
  'Lunch': 'Obed', 'Dinner': 'Večera', 'Snacks': 'Občerstvenie',
};

/** The English text in the language of the pictures; a text without a translation stays (and is reported once). */
const missed = new Set();
export function tr(text) {
  if (lang === 'en' || text == null) return text;
  if (SK[text] === undefined) {
    if (!missed.has(text)) { missed.add(text); console.log('  [tr] no translation:', text); }
    return text;
  }
  return SK[text];
}

/** One of two texts by the language. */
export const say = (en, sk) => lang === 'sk' ? sk : en;

/** The data file of dataset/alex.mjs with its names translated. */
export function translateFile(file) {
  if (lang === 'en') return file;
  for (const food of file.foods) {
    food.name = tr(food.name);
    for (const key of ['category', 'brand', 'unitName']) if (food[key]) food[key] = tr(food[key]);
    for (const portion of food.portions ?? []) portion.name = tr(portion.name);
  }
  for (const day of file.diary) for (const entry of day.entries) if (entry.bundleName) entry.bundleName = tr(entry.bundleName);
  for (const exercise of file.exercise) exercise.name = tr(exercise.name);
  return file;
}
