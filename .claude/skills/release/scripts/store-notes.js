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

function readNotes(file) {
  return JSON.parse(fs.readFileSync(file, 'utf8'));
}

function storeNotes(data, storeName) {
  return languages.map((language) => {
    const items = data[storeName]?.notes?.[language.key];
    if (!Array.isArray(items) || items.length === 0) fail(`${storeName}: no notes for "${language.key}"`);
    const text = items.map((item) => `• ${item.trim()}`).join('\n');
    const length = [...text].length;
    if (length > limits[storeName]) {
      fail(`${storeName} ${language.key}: ${length} characters, the limit is ${limits[storeName]}`);
    }
    return { language, text, length };
  });
}

module.exports = { fail, limits, readNotes, storeNotes };
