#!/usr/bin/env node
const fs = require('node:fs');

const limits = { appStore: 4000, play: 500 };
const languages = [
  { key: 'en', name: 'English', playTag: 'en-US' },
  { key: 'sk', name: 'Slovak', playTag: 'sk' },
  { key: 'cs', name: 'Czech', playTag: 'cs-CZ' },
];

function fail(message) {
  console.error(`error: ${message}`);
  process.exit(1);
}

function escapeHtml(text) {
  return text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
}

function notesText(store, storeName, language) {
  const items = store.notes?.[language.key];
  if (!Array.isArray(items) || items.length === 0) fail(`${storeName}: no notes for "${language.key}"`);
  const text = items.map((item) => `• ${item.trim()}`).join('\n');
  const length = [...text].length;
  if (length > limits[storeName]) {
    fail(`${storeName} ${language.key}: ${length} characters, the limit is ${limits[storeName]}`);
  }
  return { text, length };
}

function field(title, detail, text) {
  return `<section>
<header><div><h3>${escapeHtml(title)}</h3><p>${escapeHtml(detail)}</p></div><button type="button">Copy</button></header>
<textarea readonly rows="${text.split('\n').length + 2}">${escapeHtml(text)}</textarea>
</section>`;
}

const [input, output] = process.argv.slice(2);
if (!input || !output) fail('usage: release-notes-page.js <notes.json> <page.html>');
const data = JSON.parse(fs.readFileSync(input, 'utf8'));
if (!data.appStore && !data.play) fail('notes.json has neither "appStore" nor "play"');

const parts = [];
if (data.appStore) {
  parts.push(`<h2>App Store ${escapeHtml(data.appStore.version)}</h2>
<p><a href="https://appstoreconnect.apple.com/apps/6823155404" target="_blank">Open App Store Connect</a>, switch the language, paste into <b>What's New in This Version</b>.</p>`);
  for (const language of languages) {
    const { text, length } = notesText(data.appStore, 'appStore', language);
    parts.push(field(language.name, `${length} / ${limits.appStore}`, text));
  }
}
if (data.play) {
  const notes = languages.map((language) => ({ language, ...notesText(data.play, 'play', language) }));
  const text = notes
    .map(({ language, text: body }) => `<${language.playTag}>\n${body}\n</${language.playTag}>`)
    .join('\n');
  const detail = notes.map(({ language, length }) => `${language.playTag} ${length} / ${limits.play}`).join(', ');
  parts.push(`<h2>Google Play ${escapeHtml(data.play.version)}</h2>
<p><a href="https://play.google.com/console" target="_blank">Open Play Console</a>, paste once into <b>Release notes</b>. The tags split it into languages.</p>`);
  parts.push(field('All languages', detail, text));
}

fs.writeFileSync(output, `<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width">
<title>Kalorie release notes</title>
<style>
:root { color-scheme: light dark; }
body { font: 16px/1.5 system-ui; max-width: 760px; margin: 32px auto; padding: 0 16px; }
h2 { margin: 40px 0 0; }
section { margin: 20px 0; }
header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px; }
h3, header p { margin: 0; }
header p { font-size: 13px; opacity: .7; }
textarea { box-sizing: border-box; width: 100%; font: inherit; padding: 12px; resize: vertical; field-sizing: content; }
button { font: inherit; font-weight: 600; min-width: 110px; padding: 8px 16px; border: 0; border-radius: 8px; background: #2e7d32; color: #fff; cursor: pointer; }
button.copied { background: #555; }
</style>
</head>
<body>
<h1>Kalorie release notes</h1>
${parts.join('\n')}
<script>
document.querySelectorAll('section').forEach((section) => {
  const button = section.querySelector('button');
  const textarea = section.querySelector('textarea');
  button.addEventListener('click', async () => {
    try {
      await navigator.clipboard.writeText(textarea.value);
    } catch {
      textarea.select();
      if (!document.execCommand('copy')) {
        button.textContent = 'Press ⌘C';
        return;
      }
    }
    document.querySelectorAll('button').forEach((other) => {
      other.textContent = 'Copy';
      other.classList.remove('copied');
    });
    button.textContent = 'Copied ✓';
    button.classList.add('copied');
  });
});
</script>
</body>
</html>
`);
console.log(output);
