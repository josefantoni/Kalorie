const { foldDiacritics } = require('./diacritics');

const EDGE_PUNCTUATION = '()[]{},;:.!?"\'„“”‚‘’«»';

// Same characters as Kotlin's Char.isWhitespace in TextKit/SearchTerms.kt; search-terms.test.js pins the full set.
const WHITESPACE_RUN = /[\t\n\u000B\f\r\u001C-\u0020\u00A0\u1680\u2000-\u200A\u2028\u2029\u202F\u205F\u3000]+/;

function searchWords(folded) {
  return folded
    .split(WHITESPACE_RUN)
    .map((word) => {
      let start = 0;
      let end = word.length;
      while (start < end && EDGE_PUNCTUATION.includes(word[start])) start++;
      while (end > start && EDGE_PUNCTUATION.includes(word[end - 1])) end--;
      return word.slice(start, end);
    })
    .filter((w) => w.length > 0);
}

function searchTerms(input) {
  const folded = foldDiacritics(input.toLowerCase());
  const terms = new Set();
  for (const word of searchWords(folded)) {
    for (let length = 1; length <= word.length; length++) {
      terms.add(word.slice(0, length));
    }
  }
  return Array.from(terms);
}

module.exports = { searchTerms, WHITESPACE_RUN };
