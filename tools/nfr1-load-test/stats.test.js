'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const { summarise, percentile, csvLine } = require('./stats');

test('summary: mean, median, worst, missed and share under 5 s', () => {
  const s = summarise([100, 300, 200, 6000], 1);
  assert.equal(s.received, 4);
  assert.equal(s.missed, 1);
  assert.equal(s.meanMs, 1650);
  assert.equal(s.medianMs, 200);
  assert.equal(s.worstMs, 6000);
  assert.equal(s.underLimitPct, 60); // 3 of 5 expected arrived under 5 s
});
test('summary with nothing received', () => {
  const s = summarise([], 3);
  assert.equal(s.meanMs, null);
  assert.equal(s.underLimitPct, 0);
});
test('percentile uses nearest rank', () => {
  assert.equal(percentile([1, 2, 3, 4, 5, 6, 7, 8, 9, 10], 95), 10);
  assert.equal(percentile([1, 2, 3, 4], 50), 2);
});
test('csv quotes commas and quotes, blanks for null', () => {
  assert.equal(csvLine(['a', null, 'b,c', 'd"e', 3]), 'a,,"b,c","d""e",3');
});
