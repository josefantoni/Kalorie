const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const {
  COLLECTION_FIELDS,
  DEFAULT_MEAL_WINDOWS,
  parseDate,
  parseExclusion,
  assertProjectAllowed,
  usageStats,
  formatRatio,
  formatStats,
} = require('./usage-stats');

const HOUR = 60 * 60 * 1000;
const DAY = 24 * HOUR;
const T0 = Date.parse('2027-01-10T12:00:00Z');
const SINCE = Date.parse('2027-01-01');

const defaultWindows = () => Object.entries(DEFAULT_MEAL_WINDOWS).map(([defaultKey, times]) => ({ defaultKey, ...times }));

function account({
  uid = 'uid-a',
  emails = [],
  createdAt = T0,
  lastRefreshAt = null,
  windows = defaultWindows(),
  settings = { onboarding_state: 'completed' },
  entries = [],
  hasFrequency = false,
  hasGoal = false,
  mergedUids = [],
} = {}) {
  const doc = (id, data = {}, at = createdAt) => ({ uid, id, createdAt: at, data });
  return {
    user: { uid, emails, isSignedIn: emails.length > 0, createdAt, lastRefreshAt },
    docs: {
      mealTypes: windows.map((window, index) => doc(`window-${index}`, window)),
      settings: [...(settings ? [doc('app', settings)] : []), ...(hasGoal ? [doc('goals')] : [])],
      foodConsumed: entries.map((age, index) => doc(`entry-${index}`, {}, createdAt + age)),
      stats: hasFrequency ? [doc('foodFrequency')] : [],
      mergedAnonymousAccounts: mergedUids.map((mergedUid) => doc(mergedUid)),
    },
  };
}

function stats(accounts, { now = T0 + 60 * DAY, since = SINCE, until = null, emails = [], uids = [] } = {}) {
  return usageStats({
    users: accounts.map(({ user }) => user),
    collections: Object.fromEntries(
      Object.keys(COLLECTION_FIELDS).map((name) => [name, accounts.flatMap(({ docs }) => docs[name] ?? [])]),
    ),
    exclusion: parseExclusion(JSON.stringify({ emails, uids })),
    since,
    until,
    now,
  });
}

const ratioOf = ({ count, total }) => [count, total];
const retentionOf = (result) => result.retention.map(ratioOf);
const featureOf = (result, name) => ratioOf(result.features.find((feature) => feature.name === name));

test('retention windows include their lower bound and exclude their upper bound', () => {
  const cases = [
    [[DAY - 1], [0, 0, 0]],
    [[DAY], [1, 0, 0]],
    [[2 * DAY], [0, 0, 0]],
    [[7 * DAY - 1], [0, 0, 0]],
    [[7 * DAY], [0, 1, 0]],
    [[14 * DAY], [0, 0, 0]],
    [[28 * DAY], [0, 0, 1]],
    [[35 * DAY], [0, 0, 0]],
  ];
  for (const [entries, expected] of cases) {
    assert.deepEqual(stats([account({ entries })]).retention.map(({ count }) => count), expected, `entry after ${entries[0]} ms`);
  }
});

test('an account too young for a retention window is in neither side of it', () => {
  const young = account({ entries: [7 * DAY] });

  assert.deepEqual(retentionOf(stats([young], { now: T0 + 13 * DAY }))[1], [0, 0]);
  assert.deepEqual(retentionOf(stats([young], { now: T0 + 14 * DAY }))[1], [1, 1]);
});

test('food logged for a past day counts by the time it was written', () => {
  const sut = account({ entries: [8 * DAY] });
  sut.docs.foodConsumed[0].data = { date: T0 };

  assert.deepEqual(retentionOf(stats([sut]))[1], [1, 1]);
});

test('an account whose only entry was deleted still logged food', () => {
  const result = stats([account({ hasFrequency: true })]);

  assert.equal(result.funnel.logged, 1);
  assert.deepEqual(retentionOf(result)[1], [0, 1]);
});

test('an account with food and no onboarding state is in the retention and not in step 4', () => {
  const result = stats([account({ settings: null, entries: [7 * DAY] })]);

  assert.equal(result.funnel.logged, 0);
  assert.deepEqual(ratioOf(result.foodWithoutOnboarding), [1, 1]);
  assert.deepEqual(retentionOf(result)[1], [1, 1]);
});

test('the creation range limits the funnel and not the retention', () => {
  const old = account({ createdAt: SINCE - 1, entries: [7 * DAY] });
  const result = stats([old]);

  assert.equal(result.funnel.created, 0);
  assert.equal(result.leftOut.outsideRange, 1);
  assert.deepEqual(retentionOf(result)[1], [1, 1]);
});

test('--since is inclusive and --until exclusive', () => {
  const until = SINCE + 5 * DAY;
  const result = stats([
    account({ uid: 'first', createdAt: SINCE }),
    account({ uid: 'last', createdAt: until - 1 }),
    account({ uid: 'late', createdAt: until }),
  ], { until });

  assert.equal(result.funnel.created, 2);
  assert.equal(result.leftOut.outsideRange, 1);
});

test('accounts and entries created after --now are ignored', () => {
  const now = T0 + 3 * DAY;
  const result = stats([
    account({ entries: [4 * DAY] }),
    account({ uid: 'later', createdAt: now + 1 }),
  ], { now });

  assert.equal(result.funnel.created, 1);
  assert.equal(result.funnel.logged, 0);
  assert.equal(result.leftOut.createdAfterNow, 1);
});

test('excluded and merged accounts are left out, each counted in one group only', () => {
  const result = stats([
    account({ uid: 'owner', emails: ['Owner@Example.com'] }),
    account({ uid: 'excluded-uid' }),
    account({ uid: 'merged' }),
    account({ uid: 'merged-and-excluded' }),
    account({ uid: 'target', mergedUids: ['merged', 'merged-and-excluded'] }),
  ], { emails: ['oWNER@example.COM'], uids: ['excluded-uid', 'merged-and-excluded'] });

  assert.deepEqual(result.leftOut, { excluded: 3, merged: 1, createdAfterNow: 0, outsideRange: 0 });
  assert.equal(result.totalAccounts, 5);
  assert.equal(result.funnel.created, 1);
});

test('opened again without logging needs a refresh after 24 hours and no entry from that time', () => {
  const openedAgain = (options, now) => ratioOf(stats([account(options)], { now }).openedWithoutLogging);

  assert.deepEqual(openedAgain({ lastRefreshAt: T0 + DAY }), [1, 1]);
  assert.deepEqual(openedAgain({ lastRefreshAt: T0 + DAY - 1 }), [0, 1]);
  assert.deepEqual(openedAgain({ lastRefreshAt: null }), [0, 1]);
  assert.deepEqual(openedAgain({ lastRefreshAt: T0 + 3 * DAY, entries: [HOUR] }), [1, 1]);
  assert.deepEqual(openedAgain({ lastRefreshAt: T0 + 3 * DAY, entries: [DAY] }), [0, 1]);
  assert.deepEqual(openedAgain({ lastRefreshAt: T0 + DAY }, T0 + 2 * DAY - 1), [0, 0]);
  assert.deepEqual(openedAgain({ lastRefreshAt: T0 + DAY, windows: [] }), [0, 0]);
});

test('each funnel step counts only accounts that passed the previous ones', () => {
  const result = stats([
    account({ uid: 'created', windows: [] }),
    account({ uid: 'finished-without-loading', windows: [], entries: [HOUR] }),
    account({ uid: 'loaded', settings: null }),
    account({ uid: 'skipped', settings: { onboarding_state: 'skipped' } }),
    account({ uid: 'logged', entries: [HOUR] }),
  ]);

  assert.deepEqual(result.funnel, { created: 5, loaded: 3, onboarded: 2, completed: 1, skipped: 1, logged: 1 });
  assert.deepEqual(ratioOf(result.withoutOnboardingState), [1, 3]);
});

test('the funnel is split by the UTC month of creation', () => {
  const result = stats([
    account({ uid: 'february', createdAt: Date.parse('2027-02-01T00:00:00Z') }),
    account({ uid: 'january', createdAt: Date.parse('2027-01-31T23:59:59Z') }),
  ]);

  assert.deepEqual(result.monthlyFunnels.map(({ month, created }) => [month, created]), [['2027-01', 1], ['2027-02', 1]]);
});

test('a goal without food is reported and a goal with food is not in that group', () => {
  const result = stats([
    account({ uid: 'goal-only', hasGoal: true }),
    account({ uid: 'goal-and-food', hasGoal: true, entries: [HOUR] }),
  ]);

  assert.deepEqual(ratioOf(result.goal), [2, 2]);
  assert.deepEqual(ratioOf(result.goalWithoutFood), [1, 2]);
});

test('only windows that differ from the default ones count as changed', () => {
  const changed = (windows) => featureOf(stats([account({ windows })]), 'Meal windows changed')[0];
  const [first, ...rest] = defaultWindows();

  assert.equal(changed(defaultWindows()), 0);
  assert.equal(changed([{ ...first, startMinutes: first.startMinutes + 15 }, ...rest]), 1);
  assert.equal(changed(rest), 1);
  assert.equal(changed([...defaultWindows(), { startMinutes: 1200, endMinutes: 1260 }]), 1);
});

test('a switch counts as off only when it is stored as false', () => {
  const result = stats([
    account({ uid: 'off', settings: { show_goal_bars: false } }),
    account({ uid: 'on', settings: { show_goal_bars: true } }),
    account({ uid: 'untouched' }),
  ]);

  assert.deepEqual(featureOf(result, 'show_goal_bars off'), [1, 3]);
});

test('the default windows match MealKit', () => {
  const source = fs.readFileSync(path.join(__dirname, '../../MealKit/src/commonMain/kotlin/MealWindows.kt'), 'utf8');
  const minutes = (text) => {
    const [, hours, rest] = text.match(/^(\d+) \* 60(?: \+ (\d+))?$/);
    return Number(hours) * 60 + Number(rest ?? 0);
  };
  const windows = [...source.matchAll(/DefaultMealWindow\(key = "(\w+)".*startMinutes = (.+), endMinutes = (.+)\),/g)];

  assert.deepEqual(
    Object.fromEntries(windows.map(([, key, start, end]) => [key, { startMinutes: minutes(start), endMinutes: minutes(end) }])),
    DEFAULT_MEAL_WINDOWS,
  );
});

test('the guard stops production before the policy takes effect, never the test project, and refuses any other', () => {
  const allowedFrom = Date.parse('2027-01-15T00:00:00Z');
  const guard = (projectId, clock) => () => assertProjectAllowed({ projectId, clock, allowedFrom });

  assert.throws(guard('kalorie-bf11c', allowedFrom - 1000), /allowed from 2027-01-15/);
  assert.doesNotThrow(guard('kalorie-bf11c', allowedFrom));
  assert.doesNotThrow(guard('kalorie-test', 0));
  assert.throws(guard('another-project', allowedFrom), /Unknown project/);
  assert.throws(guard(undefined, allowedFrom), /Unknown project/);
});

test('a malformed exclusion file is an error, an empty list is not', () => {
  assert.doesNotThrow(() => parseExclusion('{ "emails": [], "uids": [] }'));
  for (const text of ['', 'null', '{}', '{ "emails": [] }', '{ "emails": "a@b.cz", "uids": [] }', '{ "emails": [""], "uids": [] }']) {
    assert.throws(() => parseExclusion(text), /exclusion file/, text);
  }
});

test('dates are read as UTC and anything else is refused', () => {
  assert.equal(parseDate('2027-01-01', '--since'), Date.UTC(2027, 0, 1));
  assert.equal(parseDate('2027-01-01T10:00:00Z', '--now'), Date.UTC(2027, 0, 1, 10));
  for (const text of ['2027-02-30', '1.1.2027', '2027-01-01T10:00:00Z']) {
    assert.throws(() => parseDate(text, '--since'), /--since/, text);
  }
  assert.throws(() => parseDate('2027-01-01T10:00:00', '--now'), /--now/);
});

test('a percentage stands next to its count and a small denominator is marked', () => {
  assert.equal(formatRatio(3, 39), '3 / 39 (8 %)');
  assert.equal(formatRatio(3, 20), '3 / 20 (15 %)');
  assert.equal(formatRatio(3, 19), '3 / 19 (16 %) small sample');
  assert.equal(formatRatio(0, 0), '0 / 0 (–)');
});

test('the printed output contains no uid or e-mail', () => {
  const accounts = [
    account({ uid: 'secret-uid-1', emails: ['secret-1@example.com'], entries: [HOUR], mergedUids: ['secret-uid-2'] }),
    account({ uid: 'secret-uid-2' }),
    account({ uid: 'secret-uid-3', emails: ['secret-3@example.com'] }),
  ];
  const result = stats(accounts, { emails: ['secret-3@example.com'] });
  const output = formatStats(result, { projectId: 'kalorie-test', since: SINCE, until: null, now: T0 });

  assert.match(output, /Account created/);
  assert.doesNotMatch(output, /secret|@/);
});
