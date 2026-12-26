#!/usr/bin/env node
// THE GUIDE'S PICTURES, with a Tandem and a library of their own: drawn on this computer, or taken on a handheld.
//
//   node scripts/pictures.mjs list                       what there is
//   node scripts/pictures.mjs draw                       all of them in one go, without a handheld (the picture tests)
//   node scripts/pictures.mjs convert                    WebP at the guide's sizes, and one page to look them over
//   node scripts/pictures.mjs apply                      into site/assets/screenshots, and their words into the guide
//
// `draw` runs the picture tests (`-Ptandem.shots`) at the Thor's own size and gathers what they drew; with
// `--shots <folder>` it only gathers, from a run made elsewhere with the tests it names. On a handheld instead:
//
//   ./gradlew assembleDebug -Ptandem.pictures            the build with the made-up games (from the commit to release)
//   thor-session pictures 25 -- node scripts/pictures.mjs take
//
// A picture with "from" in the list comes from a picture test of its own and is only ever drawn.
//
// The list, with the words for each picture in the guide's seven languages, is scripts/pictures.json; the pages are
// PictureStage.kt (app/src/pictures). Options: --only <part of a file or page name>, --lang en|ar, --again (also
// those already taken), --apk <file>, --out <folder> (build/pictures).
//
// What keeps the owner's things out of the pictures, and as they were:
//   - "Tandem (Dev)" is another app than Tandem, with its own data. It never gets All files access, so it can't read
//     the handheld's games or pictures; its games are drawn by the app itself. Nothing is changed in Tandem.
//   - No button is pressed: each page is asked for by name, so no game can start.
//   - Every picture is checked first: only made-up games in the library, and only that app on both screens.
//   - It stops at once when something else than Tandem is in front, and takes itself off the handheld at the end.
// Look at every picture before `apply` all the same: a notification can still land on one.
//
// No dependencies but adb and ImageMagick.

import { execFileSync } from 'node:child_process';
import { copyFileSync, existsSync, mkdirSync, readFileSync, readdirSync, writeFileSync } from 'node:fs';
import { dirname, join, relative, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const args = process.argv.slice(2);
const command = args[0];
const option = (name) => { const i = args.indexOf(`--${name}`); return i < 0 ? null : args[i + 1]; };
const out = resolve(option('out') ?? join(root, 'build/pictures'));
const shots = join(root, 'site/assets/screenshots');

const APP = 'io.github.zahakj.tandem.dev';
const TANDEM = 'io.github.zahakj.tandem';
// What may be in front before we start: Tandem itself, or a home screen.
const QUIET = new Set([TANDEM, APP, 'com.android.launcher3', 'com.android.systemui']);

const { pictures } = JSON.parse(readFileSync(join(root, 'scripts/pictures.json'), 'utf8'));
const only = option('only');
const wanted = pictures.filter((p) => !only || p.file.includes(only) || p.page.includes(only));
const languages = (p) => p.lang.filter((l) => !option('lang') || l === option('lang'));
/** Where a picture goes: Arabic beside English is a copy under ar/, Arabic alone is the picture itself. */
const place = (p, lang) => (lang !== 'en' && p.lang.includes('en') ? `${lang}/${p.file}` : p.file);
/** Where a picture test of its own leaves [p]: one path with {lang} in it, or one for each language. */
const own = (p, lang) => (typeof p.from === 'string' ? p.from.replaceAll('{lang}', lang) : p.from[lang]);
const raw = (p, lang) => join(out, 'raw', p.from ? own(p, lang).replaceAll('/', '--') : `${p.page}-${lang}-${p.screen}.png`);
const webp = (p, lang) => join(out, 'webp', place(p, lang));
const all = () => wanted.flatMap((p) => languages(p).map((lang) => ({ p, lang })));

const say = (s) => console.log(s);
const stop = (s) => { throw new Error(s); };
const rest = (ms) => Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, ms);

// --- The handheld ------------------------------------------------------------------------------------------------

const adbBin = process.env.THOR_ADB ?? process.env.ADB ?? 'adb';
const serial = process.env.THOR_SERIAL ?? process.env.ANDROID_SERIAL;
const adb = (list, more = {}) => execFileSync(adbBin, [...(serial ? ['-s', serial] : []), ...list], { maxBuffer: 1 << 27, timeout: 120_000, stdio: ['ignore', 'pipe', 'pipe'], ...more });
const shell = (line) => adb(['shell', line]).toString().replaceAll('\r', '');
const shellOr = (line) => { try { return shell(line); } catch { return ''; } };

/** Asks PictureStage for something; its answer, "ok" when all is well. */
function ask(what, extras = '') {
  const said = shell(`am broadcast -f 0x20 -n ${APP}/${TANDEM}.ui.StageReceiver --es do ${what} ${extras}`);
  return said.match(/data="(.*)"/)?.[1] ?? `no answer (${said.trim().split('\n').pop()})`;
}

/** What each screen has in front and gives its buttons to: [screen, app] pairs, screen 0 being the top one. */
function onScreens() {
  const seen = [];
  let screen = '';
  for (const l of shell('dumpsys activity activities').split('\n')) {
    screen = l.match(/^Display #(\d+)/)?.[1] ?? screen;
    const app = l.match(/topResumedActivity=ActivityRecord\{\S+ \S+ ([^/ ]+)\//)?.[1];
    if (app) seen.push([screen, app]);
  }
  for (const l of shell('dumpsys window displays').split('\n')) {
    screen = l.match(/Display: mDisplayId=(\d+)/)?.[1] ?? screen;
    const app = l.match(/mCurrentFocus=Window\{\S+ \S+ ([^/ }]+)/)?.[1];
    if (app) seen.push([screen, app]);
  }
  return seen;
}
/**
 * Apps that may not be there while a picture is taken. Under Tandem (Dev)'s bottom screen the handheld's own home stays
 * open, covered whole (PictureStage says so); the top screen is Tandem (Dev)'s alone.
 */
const strangers = () => onScreens().filter(([screen, app]) => app !== APP && (screen === '0' || !QUIET.has(app))).map(([, app]) => app);

const installed = () => shellOr(`pm path ${APP}`).includes('package:');
/** Only a Tandem (Dev) that this script put there (it has the made-up games) is ever taken off. */
const ours = () => shellOr(`run-as ${APP} ls files/pictures`).includes('Coral-Quest-box.png');

function screens() {
  const ids = [...shell('dumpsys SurfaceFlinger --display-id').matchAll(/^Display (\d+)/gm)].map((m) => m[1]);
  const found = {};
  for (const id of ids) {
    const [w, h] = size(adb(['exec-out', 'screencap', '-p', '-d', id]));
    // The top screen is 16:9; the bottom one nearly square.
    found[w / h > 1.6 ? 'top' : 'bottom'] = id;
  }
  if (!found.top || !found.bottom) stop('two screens are needed');
  return found;
}

function size(png) {
  if (png.length < 24 || png.readUInt32BE(0) !== 0x89504e47) stop('the handheld gave no picture');
  return [png.readUInt32BE(16), png.readUInt32BE(20)];
}

function settled(tries, what = '') {
  let wrong = '';
  for (let i = 0; i < tries; i++) {
    rest(1000);
    wrong = ask('check');
    if (wrong === 'ok') return;
  }
  stop(`${what}${wrong}`);
}

function take() {
  if (process.env.THOR_SESSION_ACTIVE !== '1') stop('run this inside thor-session, so nobody else is using the handheld:\n  thor-session pictures 25 -- node scripts/pictures.mjs take');
  const apk = resolve(option('apk') ?? join(root, 'app/build/outputs/apk/debug/app-debug.apk'));
  if (!existsSync(apk)) stop(`no build at ${apk}: ./gradlew assembleDebug -Ptandem.pictures`);
  const again = args.includes('--again');
  const todo = new Map();
  for (const { p, lang } of all()) if (!p.from && (again || !existsSync(raw(p, lang)))) todo.set(`${p.page} ${lang}`, { page: p.page, lang });
  if (!todo.size) return say('Nothing left to take (--again takes them all again).');

  const busy = onScreens().map(([, app]) => app).filter((a) => !QUIET.has(a));
  if (busy.length) stop(`${busy.join(', ')} is in front: not now`);
  if (installed() && !ours()) stop('a Tandem (Dev) that is not this script\'s is on the handheld: left alone');

  let there = false;
  const tidy = () => {
    if (!there) return;
    there = false;
    shellOr(`am force-stop ${APP}`);
    try { adb(['uninstall', APP]); } catch { /* told below */ }
    say(installed() ? 'Tandem (Dev) could NOT be taken off: do it by hand (never Tandem itself)' : 'Tandem (Dev) is off the handheld again.');
  };
  for (const s of ['SIGINT', 'SIGTERM', 'SIGHUP']) process.on(s, () => { tidy(); process.exit(1); });
  try {
    if (installed()) { there = true; tidy(); if (installed()) stop('an old Tandem (Dev) is in the way'); }
    say('Installing Tandem (Dev)…');
    // Set first: a stop in the middle of installing must take it off too.
    there = true;
    adb(['install', apk]);
    if (/allow/.test(shellOr(`appops get ${APP} MANAGE_EXTERNAL_STORAGE`))) stop('Tandem (Dev) may read the handheld\'s files: it must not');
    const drawn = ask('prepare');
    if (drawn !== 'ok') stop(drawn);
    shell(`am start --display 0 -n ${APP}/${TANDEM}.MainActivity`);
    settled(40, 'Tandem (Dev) did not come up: ');
    const at = screens();
    mkdirSync(join(out, 'raw'), { recursive: true });
    for (const { page, lang } of todo.values()) {
      const said = ask('show', `--es page ${page} --es lang ${lang}`);
      if (said !== 'ok') stop(`${page}: ${said}`);
      rest(5000);
      settled(15, `${page} ${lang}: `);
      const before = strangers();
      if (before.length) stop(`${page} ${lang}: ${before.join(', ')} is on a screen too`);
      const got = Object.fromEntries(Object.entries(at).map(([screen, id]) => [screen, adb(['exec-out', 'screencap', '-p', '-d', id])]));
      const after = strangers();
      if (after.length) stop(`${page} ${lang}: ${after.join(', ')} came up`);
      for (const [screen, png] of Object.entries(got)) { size(png); writeFileSync(join(out, 'raw', `${page}-${lang}-${screen}.png`), png); }
      say(`  ${page} (${lang})`);
    }
    say(`${todo.size} pages taken, in ${join(out, 'raw')}`);
  } finally { tidy(); }
}

// --- On this computer --------------------------------------------------------------------------------------------

const magick = (list) => execFileSync('magick', list, { stdio: 'inherit' });

// The tests that draw them: PictureStageShot every page of the list, the others the pictures with "from".
const TESTS = ['*PictureStageShot*', ...new Set(pictures.flatMap((p) => p.test ?? []))];

/** Where a drawn picture lies in the tests' folder. */
const drawn = (p, lang, folder) => join(folder, p.from ? own(p, lang) : `stage/raw/${p.page}-${lang}-${p.screen}.png`);

function draw() {
  let folder = option('shots');
  if (!folder) {
    folder = join(out, 'shots');
    const gradle = process.platform === 'win32' ? 'gradlew.bat' : './gradlew';
    execFileSync(gradle, ['testDebugUnitTest', `-Ptandem.shots=${folder}`, ...TESTS.flatMap((t) => ['--tests', t])], { cwd: root, stdio: 'inherit' });
  } else say(`Gathering from ${resolve(folder)}; the tests that fill it: ${TESTS.join(' ')}`);
  folder = resolve(folder);
  mkdirSync(join(out, 'raw'), { recursive: true });
  let got = 0;
  for (const { p, lang } of all()) {
    const from = drawn(p, lang, folder);
    if (!existsSync(from)) { say(`  not drawn: ${place(p, lang)} (${relative(folder, from)})`); continue; }
    copyFileSync(from, raw(p, lang));
    got++;
  }
  say(`${got} pictures gathered in ${join(out, 'raw')}`);
}

function convert() {
  const made = [];
  for (const { p, lang } of all()) {
    if (!existsSync(raw(p, lang))) { say(`  not taken yet: ${place(p, lang)}`); continue; }
    const to = webp(p, lang);
    mkdirSync(dirname(to), { recursive: true });
    // Never made larger: a picture of one small screen keeps its own size.
    magick([raw(p, lang), '-alpha', 'off', '-resize', p.screen === 'bottom' ? '1000x>' : '1600x>', '-strip', '-quality', '82', to]);
    made.push({ p, lang, to });
  }
  if (!made.length) stop('nothing to convert');
  // Each picture with the words it will get, to check one against the other.
  const sheet = join(out, 'sheet.html');
  const safe = (t) => t.replaceAll('&', '&amp;').replaceAll('<', '&lt;');
  writeFileSync(sheet, `<!doctype html><meta charset="utf-8"><title>Pictures</title><style>body{font:14px sans-serif;display:grid;grid-template-columns:repeat(auto-fill,minmax(560px,1fr));gap:24px}img{width:100%}</style>${made.map(({ p, lang, to }) =>
    `<figure><img src="webp/${place(p, lang)}"><figcaption><b>${place(p, lang)}</b><p dir="auto">${safe(p.alt[lang])}</p></figcaption></figure>`).join('\n')}`);
  say(`${made.length} pictures in ${join(out, 'webp')}; look them all over: ${sheet}`);
}

const pagesIn = (dir) => readdirSync(dir, { withFileTypes: true }).filter((e) => e.isFile() && e.name.endsWith('.md')).map((e) => join(dir, e.name));
const plain = (s) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

/** [text] of the page [file] with the words of [p] in [lang]; a place kept for it ("Screenshot to add") becomes the picture. */
function worded(text, p, lang, file) {
  // A page named in "keeps" has words of its own for this picture.
  if (p.keeps?.some((k) => file.replaceAll("\\", "/").endsWith(`/${k}`))) return text;
  const alt = p.alt[lang];
  if (p.home && file.endsWith('index.html')) text = text.replaceAll(`assets/screenshots/${p.home}"`, `assets/screenshots/${p.file}"`);
  let t = text.replace(new RegExp(`!\\[[^\\]]*\\](\\([^)\\s]*assets/screenshots/${plain(p.file)}[\\s)])`, 'g'), (_, rest) => `![${alt}]${rest}`);
  // A caption follows the list in the guide; the README and the feature list keep their own.
  if (p.title && /[\\/]guide[\\/]/.test(file)) t = t.replace(new RegExp(`(\\([^)\\s]*assets/screenshots/${plain(p.file)} ")[^"]*"`, 'g'), (_, a) => `${a}${p.title[lang]}"`);
  t = t.replace(new RegExp(`<!-- Screenshot to add: site/assets/screenshots/${plain(p.file)}[^\\n]*?-->`, 'g'), () =>
    `![${alt}](${relative(dirname(file), join(shots, p.file)).replaceAll('\\', '/')} "${p.title?.[lang] ?? ''}")`);
  return t.replace(new RegExp(`(<img [^>]*assets/screenshots/${plain(p.file)}"[^>]*? alt=")[^"]*`, 'g'), (_, a) => a + alt.replaceAll('&', '&amp;').replaceAll('"', '&quot;'));
}

function apply() {
  const ready = wanted.filter((p) => p.lang.some((l) => existsSync(webp(p, l))));
  if (!ready.length) stop('nothing to put in: take and convert first');
  for (const p of ready) for (const l of p.lang) {
    if (!existsSync(webp(p, l))) { say(`  left as it was: ${place(p, l)}`); continue; }
    const to = join(shots, place(p, l));
    mkdirSync(dirname(to), { recursive: true });
    copyFileSync(webp(p, l), to);
  }
  const books = { en: [...pagesIn(root), ...pagesIn(join(root, 'docs')), ...pagesIn(join(root, 'docs/guide')), join(root, 'site/index.html')] };
  for (const l of ['ar', 'es', 'fr', 'ja', 'pt-BR', 'zh-CN']) books[l] = pagesIn(join(root, `docs/i18n/${l}/guide`));
  let changed = 0;
  for (const [l, files] of Object.entries(books)) for (const f of files) {
    const was = readFileSync(f, 'utf8');
    const now = [...ready].sort((a, b) => !!b.home - !!a.home).reduce((t, p) => worded(t, p, l, f), was);
    if (now !== was) { writeFileSync(f, now); changed++; }
  }
  say(`${ready.length} pictures put in, ${changed} pages worded. Run the unit tests (HandbookDocTest, HandbookTranslationTest) and node scripts/build-docs.mjs.`);
}

function list() {
  for (const { p, lang } of all()) say(`${place(p, lang).padEnd(42)} ${p.screen.padEnd(7)} ${lang.padEnd(3)} ${p.from ? own(p, lang) : p.page}`);
}

try {
  const run = { list, draw, take, convert, apply }[command];
  if (!run) stop('node scripts/pictures.mjs list | draw | take | convert | apply   (see the top of this file)');
  run();
} catch (e) {
  console.error(e.message);
  process.exitCode = 1;
}
