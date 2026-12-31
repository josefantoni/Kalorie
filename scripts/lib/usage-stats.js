const HOUR = 60 * 60 * 1000;
const DAY = 24 * HOUR;
const SMALL_SAMPLE = 20;
const PRODUCTION_PROJECT = 'kalorie-bf11c';
const TEST_PROJECT = 'kalorie-test';
const FINISHED_ONBOARDING_STATES = ['completed', 'skipped'];
const DISPLAY_SWITCHES = ['show_body_weight', 'show_daily_goal', 'show_goal_percent', 'show_goal_bars'];

// Mirrors DEFAULT_MEAL_WINDOWS in MealKit/src/commonMain/kotlin/MealWindows.kt; a test compares the two.
const DEFAULT_MEAL_WINDOWS = {
  breakfast: { startMinutes: 300, endMinutes: 510 },
  secondBreakfast: { startMinutes: 510, endMinutes: 660 },
  lunch: { startMinutes: 660, endMinutes: 870 },
  snack: { startMinutes: 870, endMinutes: 1020 },
  dinner: { startMinutes: 1020, endMinutes: 1200 },
};

const COLLECTION_FIELDS = {
  foodConsumed: [],
  mealTypes: ['startMinutes', 'endMinutes', 'defaultKey'],
  settings: ['onboarding_state', ...DISPLAY_SWITCHES],
  stats: [],
  myCreatedMeals: [],
  foodItemPortions: [],
  mergedAnonymousAccounts: [],
};

const RETENTION_WINDOWS = [
  { name: 'Day 1 (hours 24-48)', from: DAY, to: 2 * DAY },
  { name: 'Week 1 (days 7-13)', from: 7 * DAY, to: 14 * DAY },
  { name: 'Week 4 (days 28-34)', from: 28 * DAY, to: 35 * DAY },
];

function parseDate(text, name) {
  const isDateOnly = /^\d{4}-\d{2}-\d{2}$/.test(text);
  const isUtcTime = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(:\d{2}(\.\d{3})?)?Z$/.test(text);
  const time = isDateOnly || (name === '--now' && isUtcTime) ? Date.parse(text) : NaN;
  if (Number.isNaN(time) || new Date(time).toISOString().slice(0, 10) !== text.slice(0, 10)) {
    const allowed = name === '--now' ? 'YYYY-MM-DD or YYYY-MM-DDTHH:MM:SSZ' : 'YYYY-MM-DD';
    throw new Error(`${name} must be a UTC date in the form ${allowed}`);
  }
  return time;
}

function parseExclusion(text) {
  let parsed;
  try {
    parsed = JSON.parse(text);
  } catch {
    throw new Error('The exclusion file is not valid JSON');
  }
  const isList = (value) => Array.isArray(value) && value.every((item) => typeof item === 'string' && item.trim() !== '');
  if (!isList(parsed?.emails) || !isList(parsed?.uids)) {
    throw new Error('The exclusion file must be { "emails": [], "uids": [] } with non-empty strings in the lists');
  }
  return {
    emails: new Set(parsed.emails.map((email) => email.trim().toLowerCase())),
    uids: new Set(parsed.uids.map((uid) => uid.trim())),
  };
}

function assertProjectAllowed({ projectId, clock, allowedFrom }) {
  if (projectId === TEST_PROJECT) return;
  if (projectId !== PRODUCTION_PROJECT) {
    throw new Error(`Unknown project: ${projectId}`);
  }
  if (!(clock >= allowedFrom)) {
    throw new Error(`Production statistics are allowed from ${new Date(allowedFrom).toISOString()}, when the privacy policy takes effect`);
  }
}

function hasChangedMealWindows(mealTypes) {
  const keys = new Set(mealTypes.map((mealType) => mealType.defaultKey));
  return Object.keys(DEFAULT_MEAL_WINDOWS).some((key) => !keys.has(key)) || mealTypes.some((mealType) => {
    const window = DEFAULT_MEAL_WINDOWS[mealType.defaultKey];
    return !window || window.startMinutes !== mealType.startMinutes || window.endMinutes !== mealType.endMinutes;
  });
}

function docsByUser(docs, now) {
  const byUser = new Map();
  for (const doc of docs) {
    if (doc.createdAt > now) continue;
    if (!byUser.has(doc.uid)) byUser.set(doc.uid, []);
    byUser.get(doc.uid).push(doc);
  }
  return byUser;
}

function describeAccounts(users, collections, now) {
  const grouped = Object.fromEntries(
    Object.keys(COLLECTION_FIELDS).map((name) => [name, docsByUser(collections[name], now)]),
  );
  return users.map((user) => {
    const docs = (name) => grouped[name].get(user.uid) ?? [];
    const mealTypes = docs('mealTypes').map((doc) => doc.data);
    const settings = docs('settings').find((doc) => doc.id === 'app')?.data ?? {};
    const entryAges = docs('foodConsumed').map((doc) => doc.createdAt - user.createdAt);
    const isLoaded = mealTypes.length > 0;
    const isOnboarded = FINISHED_ONBOARDING_STATES.includes(settings.onboarding_state);
    const hasFood = entryAges.length > 0 || docs('stats').some((doc) => doc.id === 'foodFrequency');
    return {
      createdAt: user.createdAt,
      age: now - user.createdAt,
      refreshAge: user.lastRefreshAt === null ? null : user.lastRefreshAt - user.createdAt,
      isSignedIn: user.isSignedIn,
      entryAges,
      isLoaded,
      isOnboarded,
      hasFood,
      onboardingState: settings.onboarding_state ?? null,
      hasGoal: docs('settings').some((doc) => doc.id === 'goals'),
      hasOwnMeals: docs('myCreatedMeals').length > 0,
      hasOwnPortions: docs('foodItemPortions').length > 0,
      hasChangedWindows: isLoaded && hasChangedMealWindows(mealTypes),
      hiddenSwitches: DISPLAY_SWITCHES.filter((name) => settings[name] === false),
    };
  });
}

function funnel(accounts) {
  const loaded = accounts.filter((account) => account.isLoaded);
  const onboarded = loaded.filter((account) => account.isOnboarded);
  return {
    created: accounts.length,
    loaded: loaded.length,
    onboarded: onboarded.length,
    completed: onboarded.filter((account) => account.onboardingState === 'completed').length,
    skipped: onboarded.filter((account) => account.onboardingState === 'skipped').length,
    logged: onboarded.filter((account) => account.hasFood).length,
  };
}

function ratio(accounts, condition) {
  return { count: accounts.filter(condition).length, total: accounts.length };
}

function retention(accounts) {
  const withFood = accounts.filter((account) => account.hasFood);
  return RETENTION_WINDOWS.map(({ name, from, to }) => ({
    name,
    ...ratio(
      withFood.filter((account) => account.age >= to),
      (account) => account.entryAges.some((age) => age >= from && age < to),
    ),
  }));
}

function usageStats({ users, collections, exclusion, since, until, now }) {
  const mergedUids = new Set(collections.mergedAnonymousAccounts.map((doc) => doc.id));
  const leftOut = { excluded: 0, merged: 0, createdAfterNow: 0, outsideRange: 0 };
  const kept = users.filter((user) => {
    if (exclusion.uids.has(user.uid) || user.emails.some((email) => exclusion.emails.has(email.toLowerCase()))) {
      leftOut.excluded += 1;
    } else if (mergedUids.has(user.uid)) {
      leftOut.merged += 1;
    } else if (user.createdAt > now) {
      leftOut.createdAfterNow += 1;
    } else {
      return true;
    }
    return false;
  });

  const accounts = describeAccounts(kept, collections, now);
  const inRange = accounts.filter(({ createdAt }) => createdAt >= since && (until === null || createdAt < until));
  leftOut.outsideRange = accounts.length - inRange.length;

  const loaded = inRange.filter((account) => account.isLoaded);
  const months = new Map();
  for (const account of [...inRange].sort((a, b) => a.createdAt - b.createdAt)) {
    const month = new Date(account.createdAt).toISOString().slice(0, 7);
    if (!months.has(month)) months.set(month, []);
    months.get(month).push(account);
  }

  return {
    totalAccounts: users.length,
    leftOut,
    funnel: funnel(inRange),
    monthlyFunnels: [...months].map(([month, monthAccounts]) => ({ month, ...funnel(monthAccounts) })),
    withoutOnboardingState: ratio(loaded, (account) => account.onboardingState === null),
    foodWithoutOnboarding: ratio(inRange, (account) => account.hasFood && !account.isOnboarded),
    goal: ratio(inRange, (account) => account.hasGoal),
    goalWithoutFood: ratio(inRange, (account) => account.hasGoal && !account.hasFood),
    retention: retention(accounts),
    openedWithoutLogging: ratio(
      loaded.filter((account) => account.age >= 2 * DAY),
      (account) => account.refreshAge !== null && account.refreshAge >= DAY && !account.entryAges.some((age) => age >= DAY),
    ),
    features: [
      ['Goal ever set', (account) => account.hasGoal],
      ['Own meals', (account) => account.hasOwnMeals],
      ['Own portions', (account) => account.hasOwnPortions],
      ['Signed in', (account) => account.isSignedIn],
      ['Meal windows changed', (account) => account.hasChangedWindows],
      ...DISPLAY_SWITCHES.map((name) => [`${name} off`, (account) => account.hiddenSwitches.includes(name)]),
    ].map(([name, condition]) => ({ name, ...ratio(loaded, condition) })),
  };
}

function formatRatio(count, total) {
  if (total === 0) return `${count} / ${total} (–)`;
  const note = total < SMALL_SAMPLE ? ' small sample' : '';
  return `${count} / ${total} (${Math.round((count / total) * 100)} %)${note}`;
}

function table(rows) {
  const widths = rows[0].map((_, column) => Math.max(...rows.map((row) => String(row[column]).length)));
  return rows.map((row) => `  ${row.map((cell, column) => String(cell).padEnd(widths[column])).join('  ')}`.trimEnd());
}

function funnelTable(steps) {
  const rows = [
    ['1. Account created', steps.created],
    ['2. App loaded', steps.loaded],
    ['3. Onboarding finished', steps.onboarded],
    ['4. First food logged', steps.logged],
  ];
  return table([
    ['Step', 'Count', 'Of the first step', 'Of the previous step'],
    ...rows.map(([name, count], index) => [
      name,
      count,
      formatRatio(count, steps.created),
      index === 0 ? '' : formatRatio(count, rows[index - 1][1]),
    ]),
  ]);
}

function formatStats(stats, { projectId, since, until, now }) {
  const day = (time) => new Date(time).toISOString().slice(0, 10);
  const ratioRow = ({ name, count, total }) => [name, formatRatio(count, total)];
  return [
    'Arguments',
    ...table([
      ['Project', projectId],
      ['Accounts created from', day(since)],
      ['Accounts created before', until === null ? 'no limit' : day(until)],
      ['Evaluated at', new Date(now).toISOString()],
    ]),
    '',
    'Accounts',
    ...table([
      ['All in Authentication', stats.totalAccounts],
      ['Left out: exclusion file', stats.leftOut.excluded],
      ['Left out: merged into another account', stats.leftOut.merged],
      ['Left out: created after the time of evaluation', stats.leftOut.createdAfterNow],
      ['Left out: created outside the range (still in retention)', stats.leftOut.outsideRange],
    ]),
    '  Deleted accounts are missing, and a sign-out or a deletion creates a new anonymous account that looks new.',
    '  Retention therefore looks better and the first funnel step longer than in reality.',
    '',
    'Funnel, whole range',
    ...funnelTable(stats.funnel),
    '',
    ...table([
      ['Onboarding completed', formatRatio(stats.funnel.completed, stats.funnel.onboarded)],
      ['Onboarding skipped', formatRatio(stats.funnel.skipped, stats.funnel.onboarded)],
      ratioRow({ name: 'App loaded, no onboarding state', ...stats.withoutOnboardingState }),
      ratioRow({ name: 'Food logged, onboarding not finished', ...stats.foodWithoutOnboarding }),
      ratioRow({ name: 'Goal saved', ...stats.goal }),
      ratioRow({ name: 'Goal saved, no food logged', ...stats.goalWithoutFood }),
    ]),
    '  No onboarding state does not always mean giving up: the app hides the onboarding after a sign-out or an account',
    '  deletion, and nothing stored tells the two apart.',
    ...stats.monthlyFunnels.flatMap((steps) => ['', `Funnel, accounts created in ${steps.month}`, ...funnelTable(steps)]),
    '',
    'Retention, all accounts that logged food and are old enough, whatever the range',
    ...table(stats.retention.map(ratioRow)),
    '',
    'Opened again without logging, accounts that loaded the app and are at least 2 days old',
    ...table([ratioRow({ name: 'Opened after 24 hours, no entry since then', ...stats.openedWithoutLogging })]),
    '  Only the last opening is stored, so a return within the first 24 hours is not counted. A deleted entry cannot be seen.',
    '',
    'Feature usage, accounts that loaded the app',
    ...table(stats.features.map(ratioRow)),
    '  A change that was taken back cannot be seen.',
  ].join('\n');
}

module.exports = {
  COLLECTION_FIELDS,
  DEFAULT_MEAL_WINDOWS,
  parseDate,
  parseExclusion,
  assertProjectAllowed,
  usageStats,
  formatRatio,
  formatStats,
};
