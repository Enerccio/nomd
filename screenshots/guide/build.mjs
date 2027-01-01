// The printed guide to the iPhone app as a PDF (A4), from guide/<lang>.mjs and the pictures of bin/ios-shots.sh in out/guide-<lang>/.
//
//   node guide/build.mjs en|sk          writes out/nomd-iphone-guide-<lang>.pdf
//
// A text writes the app's own words as {{Add food}}: the English text of the app, replaced by the one in the guide's language from the app's
// String Catalog, so the guide says exactly what the phone shows. An unknown text, a missing picture or a page that runs over stops the build.
import {execFileSync} from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {chromium} from 'playwright-core';

const here = path.dirname(fileURLToPath(import.meta.url));
const root = path.join(here, '..');
const lang = process.argv[2] ?? 'en';
const shots = path.join(root, 'out', 'guide-' + lang), small = path.join(root, '.run', 'guide-' + lang);
fs.mkdirSync(small, { recursive: true });
const { default: guide } = await import(`./${lang}.mjs`);
const strings = JSON.parse(fs.readFileSync(path.join(root, '..', 'nomd-ios', 'App', 'Localizable.xcstrings'))).strings;
const problems = [];

/** The app's text in the guide's language. */
function label(key) {
  if (!strings[key]) { problems.push('not a text of the app: ' + key); return key; }
  if (lang === 'en') return key;
  const value = strings[key].localizations?.[lang]?.stringUnit?.value;
  if (!value) problems.push('not translated: ' + key);
  return value ?? key;
}
const esc = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;');
/** Paragraphs, "- " lists, "1. " steps, "! " tips, **bold**, *italic*, {{the app's text}}. */
function text(source) {
  const inline = s => esc(s).replace(/\{\{(.+?)\}\}/g, (_, k) => `<b class="ui">${esc(label(k.replace(/&amp;/g, '&')))}</b>`)
    .replace(/\*\*(.+?)\*\*/g, '<b>$1</b>').replace(/\*(.+?)\*/g, '<i>$1</i>').replace(/\((\d)\)/g, '<span class="n">$1</span>');
  const out = [];
  for (const line of source.trim().split('\n').map(l => l.trim()).filter(Boolean)) {
    const m = /^(- |\d+\. |! |## )(.*)$/.exec(line);
    const kind = !m ? 'p' : m[1] === '- ' ? 'ul' : m[1] === '! ' ? 'tip' : m[1] === '## ' ? 'h3' : 'ol';
    const last = out.at(-1);
    if (kind === 'ul' || kind === 'ol') {
      if (last?.kind === kind) last.items.push(inline(m[2])); else out.push({ kind, items: [inline(m[2])] });
    } else out.push({ kind, html: inline(m ? m[2] : line) });
  }
  return out.map(b => b.items ? `<${b.kind}>${b.items.map(i => `<li>${i}</li>`).join('')}</${b.kind}>` : b.kind === 'tip' ? `<div class="tip">${b.html}</div>` : `<${b.kind}>${b.html}</${b.kind}>`).join('\n');
}
/** A picture, 900 px wide (more than 300 dpi in print): { img, cap, marks: [[number, x %, y %]], crop: [from %, to %] of the height }. */
function figure(f, width) {
  const from = path.join(shots, f.img + '.png');
  if (!fs.existsSync(from)) { problems.push('no picture: ' + f.img); return ''; }
  const to = path.join(small, f.img + '.jpg');
  if (!fs.existsSync(to) || fs.statSync(to).mtimeMs < fs.statSync(from).mtimeMs) {
    execFileSync('sips', ['-s', 'format', 'jpeg', '-s', 'formatOptions', '88', '--resampleWidth', '900', from, '--out', to], { stdio: 'ignore' });
  }
  const [a, b] = f.crop ?? [0, 100], ratio = 2622 / 1206;
  const marks = (f.marks ?? []).map(([n, x, y]) => `<span class="mark" style="left:${x}%;top:${(y - a) / (b - a) * 100}%">${n}</span>`).join('');
  return `<figure style="width:${width}mm"><div class="phone${f.crop ? ' cut' : ''}" style="height:${width * ratio * (b - a) / 100}mm">
    <img src="data:image/jpeg;base64,${fs.readFileSync(to).toString('base64')}" style="top:${-width * ratio * a / 100}mm">${marks}</div>
    ${f.cap ? `<figcaption>${text(f.cap).replace(/^<p>|<\/p>$/g, '')}</figcaption>` : ''}</figure>`;
}

let number = 0;
const toc = [], pages = [];
const page = (html, cls = '', foot = true) => { number++; pages.push(`<section class="page ${cls}">${html}${foot ? `<footer><span>${guide.title}</span><span>${number}</span></footer>` : ''}</section>`); };
page(`<div class="cover"><h1>${guide.title}</h1><p>${guide.subtitle}</p><div class="covershots">${guide.cover.map((img, i) => figure({ img }, i === 1 ? 66 : 50)).join('')}</div><p class="small">${guide.edition}</p></div>`, 'first', false);
page('@TOC@', 'contents');
let chapter = '', chapterNumber = 0;
for (const p of guide.pages) {
  if (p.chapter) { chapter = p.chapter; chapterNumber++; }
  const figs = p.figs ?? [], side = p.layout === 'side';
  toc.push({ chapter: p.chapter, n: chapterNumber, title: p.title, page: number + 1 });
  const width = p.width ?? (side ? 76 : figs.length >= 3 ? 56 : 62);
  page(`<div class="run">${chapterNumber}. ${chapter}</div><h2>${text(p.title).replace(/<\/?p>/g, '')}</h2>`
    + (side ? `<div class="side"><div class="words">${text(p.text)}</div><div>${figs.map(f => figure(f, width)).join('')}</div></div>`
      : `<div class="words">${text(p.text)}</div><div class="row">${figs.map(f => figure(f, width)).join('')}</div>${p.after ? `<div class="words">${text(p.after)}</div>` : ''}`));
}
const contents = `<h2>${guide.contents}</h2>` + toc.map(t => (t.chapter ? `<div class="tc">${t.n}. ${t.chapter}</div>` : '')
  + `<div class="tl"><span>${text(t.title).replace(/<\/?p>/g, '').replace(/<\/?b[^>]*>/g, '')}</span><i></i><span>${t.page}</span></div>`).join('');

const css = `@page{size:A4;margin:0}*{box-sizing:border-box}html{-webkit-print-color-adjust:exact}
body{margin:0;font:12pt/1.42 "Helvetica Neue",Helvetica,Arial,sans-serif;color:#1b1f1d}
.page{width:210mm;height:297mm;padding:14mm 17mm 17mm;position:relative;overflow:hidden;break-after:page;display:flex;flex-direction:column}
footer{position:absolute;left:17mm;right:17mm;bottom:8mm;display:flex;justify-content:space-between;font-size:8.5pt;color:#66706a;border-top:.2mm solid #cfd6d2;padding-top:1.6mm}
.run{font-size:8.5pt;color:#66706a;letter-spacing:.02em;margin-bottom:2mm}h2{font-size:20pt;line-height:1.15;margin:0 0 4mm;color:#17633f;font-weight:700}h3{font-size:13.5pt;margin:3.4mm 0 1.2mm}
p{margin:0 0 2.4mm}ul,ol{margin:0 0 2.6mm;padding-left:5.2mm}li{margin-bottom:1.25mm}ol li::marker{font-weight:700;color:#17633f}b.ui{font-weight:700}li:has(>.n:first-child){list-style:none;position:relative}li>.n:first-child{position:absolute;left:-6mm;top:.7mm}ul:has(.n){padding-left:6.6mm}
.tip{border:.35mm solid #17633f;border-radius:2mm;padding:2.4mm 3.4mm;margin:1mm 0 3mm;font-size:11.4pt}
.side{display:grid;grid-template-columns:1fr auto;gap:8mm;align-items:start}.row{display:flex;justify-content:center;gap:4mm;margin:2mm 0 4mm}
figure{margin:0 0 4mm}figcaption{font-size:10pt;line-height:1.32;color:#3c4540;margin-top:1.8mm}figcaption p{margin:0}
.phone{position:relative;overflow:hidden;border:.35mm solid #8c9690;border-radius:5mm}.phone.cut{border-radius:2.5mm}.phone img{position:absolute;left:0;width:100%;display:block}
.mark,.n{background:#17633f;color:#fff;font-weight:700;border-radius:50%;display:inline-flex;align-items:center;justify-content:center;font-size:8.5pt;line-height:1}
.mark{position:absolute;width:5.4mm;height:5.4mm;transform:translate(-50%,-50%);border:.4mm solid #fff}.n{width:4.6mm;height:4.6mm;font-size:8pt;vertical-align:.3mm;margin-right:.6mm}
.cover{text-align:center;padding-top:16mm}.cover h1{font-size:34pt;line-height:1.1;margin:0 0 4mm;color:#17633f}.cover p{font-size:14pt;color:#3c4540}.covershots{display:flex;justify-content:center;align-items:center;gap:5mm;margin:16mm 0 12mm}.cover .small{font-size:9.5pt}
.contents h2{margin-bottom:2mm}.tc{font-weight:700;margin-top:2.1mm;color:#17633f;font-size:11.4pt}.tl{display:flex;align-items:baseline;gap:2mm;font-size:10.6pt;line-height:1.36;padding-left:4.5mm}.tl i{flex:1;border-bottom:.25mm dotted #9aa49e}`;
const html = `<!doctype html><html lang="${lang}"><meta charset="utf-8"><title>${guide.title}</title><style>${css}</style><body>${pages.join('').replace('@TOC@', () => contents)}</body></html>`;

const browser = await chromium.launch({ channel: 'chrome', headless: true });
const tab = await browser.newPage();
await tab.setContent(html, { waitUntil: 'load' });
const over = await tab.evaluate(() => [...document.querySelectorAll('.page')].flatMap((p, i) => {
  const foot = p.querySelector('footer')?.getBoundingClientRect().top ?? p.getBoundingClientRect().bottom;
  const low = Math.max(...[...p.querySelectorAll('.words,figure,.tl')].map(e => e.getBoundingClientRect().bottom), 0);
  return low > foot - 4 ? [`page ${i + 1} (${p.querySelector('h2')?.textContent}) runs over by ${Math.round((low - foot + 4) / 3.78)} mm`] : [];
}));
problems.push(...over);
const out = path.join(root, 'out', `nomd-iphone-guide-${lang}.pdf`);
await tab.pdf({ path: out, format: 'A4', printBackground: true, preferCSSPageSize: true, tagged: true, outline: true });
await browser.close();
console.log(`${out}: ${number} pages, ${(fs.statSync(out).size / 1e6).toFixed(1)} MB`);
if (problems.length) { console.log([...new Set(problems)].join('\n')); process.exitCode = 1; }
