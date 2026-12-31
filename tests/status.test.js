const test = require('node:test');
const assert = require('node:assert');
const { evaluate, ago } = require('../web/status.js');

const T = Date.parse('2026-12-31T00:00:00Z');
const at = (s) => new Date(T - s * 1000).toISOString();
const d = (contact, fix, gps = true) => ({
  server_time: at(0),
  received_at: contact === null ? null : at(contact),
  recorded_at: fix === null ? null : at(fix),
  gps_ok: gps,
});

test('live', () => assert.equal(evaluate(d(10, 12), 0).level, 'good'));
test('stale when phone stops reporting', () => assert.match(evaluate(d(91, 91), 0).label, /STALE/));
test('goes stale while the page stays open', () => assert.equal(evaluate(d(10, 10), 100000).level, 'bad'));
test('online without GPS', () => assert.equal(evaluate(d(5, 600, false), 0).level, 'warn'));
test('online, never had a fix', () => assert.match(evaluate(d(5, null, false), 0).label, /waiting/));
test('no data', () => assert.equal(evaluate(d(null, null), 0).level, 'bad'));
test('ages', () => assert.deepEqual([ago(null), ago(5), ago(120), ago(7200)], ['—', '5 s ago', '2 min ago', '2 h ago']));
