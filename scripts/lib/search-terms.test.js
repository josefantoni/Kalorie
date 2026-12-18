const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { searchTerms, WHITESPACE_RUN } = require('./search-terms');

const fixture = JSON.parse(
  fs.readFileSync(path.join(__dirname, '..', '..', 'TextKit', 'fixtures', 'text-kit-cases.json'), 'utf8')
);

for (const { input, expected } of fixture.searchTerms) {
  test(`searchTerms(${JSON.stringify(input)}) matches the shared fixture`, () => {
    assert.deepEqual(searchTerms(input), expected);
  });
}

test('searchTerms_collapsesRepeatedWhitespace_andHasNoEmptyTerms', () => {
  assert.ok(!searchTerms('Tvaroh   light').includes(''));
});

test('searchTerms_deduplicatesSharedPrefixesAcrossWords', () => {
  const terms = searchTerms('mléko mléko');
  assert.equal(new Set(terms).size, terms.length);
});

test('whitespace_isTheSameSetAsKotlinCharIsWhitespace', () => {
  const expected = [
    ...range(0x0009, 0x000d),
    ...range(0x001c, 0x0020),
    0x00a0,
    0x1680,
    ...range(0x2000, 0x200a),
    0x2028,
    0x2029,
    0x202f,
    0x205f,
    0x3000,
  ];
  const actual = range(0, 0xffff).filter((code) => new RegExp(`^${WHITESPACE_RUN.source}$`).test(String.fromCharCode(code)));
  assert.deepEqual(actual, expected);
});

function range(from, to) {
  return Array.from({ length: to - from + 1 }, (_, i) => from + i);
}
