// Made-up photos for the photo features (drawn, so they are nobody's): a plate of chicken and rice, two packages with a nutrition
// label, and an empty pot on a kitchen scale, and the receipt of a shop that does not exist. Rendered by headless Chrome into assets/*.png (not in Git: made again by this script).
//
//   node dataset/pictures.mjs
import {say} from '../lib/tr.mjs';
import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {chromium} from 'playwright-core';

const here = path.dirname(fileURLToPath(import.meta.url));
const out = path.join(here, '..', 'assets');

const table = (w, h) => `<rect width="${w}" height="${h}" fill="#c89f74"/>
  ${Array.from({ length: 9 }, (_, i) => `<rect y="${i * h / 9}" width="${w}" height="3" fill="#b98d62" opacity=".6"/>`).join('')}`;

const label = (title, brand, rows, color) => `
  <g transform="translate(330,120) rotate(4)">
    <rect x="0" y="0" width="420" height="560" rx="18" fill="${color}" stroke="#0002" stroke-width="3"/>
    <text x="210" y="70" font-size="44" font-weight="700" text-anchor="middle" fill="#fff" font-family="Helvetica">${title}</text>
    <text x="210" y="110" font-size="24" text-anchor="middle" fill="#fffc" font-family="Helvetica">${brand}</text>
    <rect x="40" y="150" width="340" height="370" fill="#fff" stroke="#000" stroke-width="3"/>
    <text x="56" y="188" font-size="22" font-weight="700" font-family="Helvetica">Nutrition per 100 g</text>
    ${rows.map(([n, v], i) => `<line x1="40" x2="380" y1="${206 + i * 38}" y2="${206 + i * 38}" stroke="#000" stroke-width="1.5"/>
      <text x="56" y="${232 + i * 38}" font-size="20" font-family="Helvetica">${n}</text>
      <text x="364" y="${232 + i * 38}" font-size="20" text-anchor="end" font-family="Helvetica">${v}</text>`).join('')}
  </g>`;

// today as a receipt prints it (at night still the day before, as nomd counts): it is matched with what was scanned that day
const today = new Date(Date.now() - 5 * 3600e3).toLocaleDateString('en-GB');
const receiptEn = [['GREENFIELD MARKET', ''], ['1 Example Street', ''], ['', ''], ['WHOLE MILK 1L', '1.45'], ['GRK YOG 2% 500G', ''],
  ['  2 x 2.10', '4.20'], ['  MULTIBUY', '-0.60'], ['BANANAS LOOSE', ''], ['  0.812 kg x 1.10/kg', '0.89'], ['BSMTI RICE 1KG', '3.20'],
  ['CHKN BRST FLT 500G', '4.75'], ['TINNED TOMS 400G', ''], ['  3 x 0.65', '1.95'], ['BOTTLE DEPOSIT', '0.25'], ['DISH SOAP 500ML', '1.80'],
  ['', ''], ['TOTAL GBP', '17.89'], ['CARD', '17.89'], ['', ''], [today + ' 09:42', 'Till 3']];
const receiptSk = [['POTRAVINY ZELENÉ POLE', ''], ['Vzorová ulica 1', ''], ['', ''], ['MLIEKO PLNOTUC. 1L', '1,45'], ['JOGURT GRECKY 2% 500G', ''],
  ['  2 x 2,10', '4,20'], ['  ZĽAVA', '-0,60'], ['BANANY VOLNE', ''], ['  0,812 kg x 1,10/kg', '0,89'], ['RYZA BASMATI 1KG', '3,20'],
  ['KURACIE PRSIA 500G', '4,75'], ['PARADAJKY KONZ. 400G', ''], ['  3 x 0,65', '1,95'], ['ZALOHA FLASA', '0,25'], ['SAPONAT RIAD 500ML', '1,80'],
  ['', ''], ['SPOLU EUR', '17,89'], ['KARTA', '17,89'], ['', ''], [today + ' 09:42', 'Pokl. 3']];
const receipt = say(receiptEn, receiptSk);

const PICTURES = {
  receipt: `<svg xmlns="http://www.w3.org/2000/svg" width="1080" height="810">${table(1080, 810)}
    <g transform="translate(290,20) rotate(1)"><rect width="500" height="770" fill="#fdfdfb" stroke="#0002" stroke-width="2"/>
    ${receipt.map(([text, price], i) => `<text x="30" y="${52 + i * 36}" font-size="25" xml:space="preserve" font-family="Courier New">${text}</text>
      <text x="470" y="${52 + i * 36}" font-size="25" text-anchor="end" font-family="Courier New">${price}</text>`).join('')}</g>
  </svg>`,
  plate: `<svg xmlns="http://www.w3.org/2000/svg" width="1080" height="810">${table(1080, 810)}
    <ellipse cx="540" cy="420" rx="380" ry="300" fill="#f4f4f2" stroke="#ddd" stroke-width="6"/>
    <ellipse cx="540" cy="420" rx="300" ry="232" fill="#fbfbfa"/>
    ${Array.from({ length: 160 }, (_, i) => `<ellipse cx="${380 + (i * 37) % 230}" cy="${330 + (i * 53) % 210}" rx="11" ry="4.5" transform="rotate(${(i * 47) % 180} ${380 + (i * 37) % 230} ${330 + (i * 53) % 210})" fill="#fffdf2" stroke="#e8e0c8"/>`).join('')}
    <path d="M600 300 q120 -20 150 60 q20 90 -60 130 q-90 30 -120 -40 q-20 -110 30 -150z" fill="#e6b07a" stroke="#b9773f" stroke-width="5"/>
    <path d="M630 330 l90 120 M650 315 l85 105 M612 355 l80 110" stroke="#a8622c" stroke-width="7" opacity=".55"/>
    ${Array.from({ length: 7 }, (_, i) => `<circle cx="${470 + i * 28}" cy="${560 + (i % 2) * 18}" r="24" fill="#3f8f3a" stroke="#2c6b28" stroke-width="3"/>`).join('')}
    <rect x="120" y="120" width="40" height="560" rx="18" fill="#c0c0c0"/><rect x="930" y="150" width="34" height="520" rx="14" fill="#c0c0c0"/>
  </svg>`,
  crispbread: `<svg xmlns="http://www.w3.org/2000/svg" width="1080" height="810">${table(1080, 810)}
    ${label('Crispbread', 'Nordic Crunch · rye', [['Energy', '1 520 kJ / 362 kcal'], ['Fat', '1.7 g'], ['of which saturates', '0.3 g'], ['Carbohydrate', '65 g'], ['of which sugars', '2.4 g'], ['Fibre', '18 g'], ['Protein', '9.5 g'], ['Salt', '1.1 g']], '#a5672d')}
  </svg>`,
  'almond-drink': `<svg xmlns="http://www.w3.org/2000/svg" width="1080" height="810">${table(1080, 810)}
    ${label('Almond drink', 'Green Valley · unsweetened', [['Energy', '55 kJ / 13 kcal'], ['Fat', '1.1 g'], ['of which saturates', '0.1 g'], ['Carbohydrate', '0 g'], ['of which sugars', '0 g'], ['Fibre', '0.4 g'], ['Protein', '0.4 g'], ['Salt', '0.13 g']], '#3c7bb8')}
  </svg>`,
  'pot-scale': `<svg xmlns="http://www.w3.org/2000/svg" width="1080" height="810">${table(1080, 810)}
    <rect x="250" y="520" width="580" height="190" rx="26" fill="#eceff1" stroke="#90a4ae" stroke-width="5"/>
    <rect x="420" y="620" width="240" height="70" rx="10" fill="#1e2a30"/>
    <text x="640" y="672" font-size="52" font-family="Courier New" font-weight="700" fill="#7CFC9A" text-anchor="end">1120 g</text>
    <path d="M330 300 h420 v190 q0 40 -40 40 h-340 q-40 0 -40 -40z" fill="#2f6db5" stroke="#1d4f8a" stroke-width="6"/>
    <rect x="300" y="290" width="480" height="26" rx="12" fill="#3b7fcc" stroke="#1d4f8a" stroke-width="4"/>
    <rect x="250" y="320" width="80" height="22" rx="10" fill="#1d4f8a"/><rect x="750" y="320" width="80" height="22" rx="10" fill="#1d4f8a"/>
  </svg>`,
};

fs.mkdirSync(out, { recursive: true });
const browser = await chromium.launch({ channel: 'chrome', headless: true });
const page = await browser.newPage({ viewport: { width: 1080, height: 810 } });
for (const [name, svg] of Object.entries(PICTURES)) {
  await page.setContent(`<html><body style="margin:0">${svg}</body></html>`);
  await page.screenshot({ path: path.join(out, name + '.png') });
  console.log('drew assets/' + name + '.png');
}
await browser.close();
