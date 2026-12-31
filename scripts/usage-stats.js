#!/usr/bin/env node

const admin = require('firebase-admin');
const fs = require('fs');
const path = require('path');
const {
  COLLECTION_FIELDS,
  parseDate,
  parseExclusion,
  assertProjectAllowed,
  usageStats,
  formatStats,
} = require('./lib/usage-stats');

// Must equal the effective date in backend/hosting/privacy.html. Change both together.
const ALLOWED_FROM = Date.parse('2027-01-15T00:00:00Z');
const EXCLUSION_PATH = path.join(__dirname, 'secrets', 'usage-stats-exclude.json');
const USAGE = 'Usage: node usage-stats.js --key <path-to-service-account.json> [--since YYYY-MM-DD] [--until YYYY-MM-DD] [--now <UTC date or time>]';

function parseArgs(argv) {
  const args = { '--key': null, '--since': '2027-01-01', '--until': null, '--now': null };
  for (let i = 2; i < argv.length; i += 2) {
    if (!Object.hasOwn(args, argv[i]) || argv[i + 1] === undefined) throw new Error(USAGE);
    args[argv[i]] = argv[i + 1];
  }
  if (!args['--key']) throw new Error(USAGE);
  const since = parseDate(args['--since'], '--since');
  const until = args['--until'] === null ? null : parseDate(args['--until'], '--until');
  if (until !== null && until <= since) throw new Error('--until must be later than --since');
  const now = args['--now'] === null ? Date.now() : parseDate(args['--now'], '--now');
  return { key: args['--key'], since, until, now };
}

function readExclusion() {
  if (!fs.existsSync(EXCLUSION_PATH)) {
    throw new Error(`Missing ${EXCLUSION_PATH}. Create it as { "emails": [], "uids": [] }, even when nobody is excluded.`);
  }
  return parseExclusion(fs.readFileSync(EXCLUSION_PATH, 'utf8'));
}

async function readUsers() {
  const users = [];
  let pageToken;
  do {
    const page = await admin.auth().listUsers(1000, pageToken);
    for (const { uid, email, providerData, metadata } of page.users) {
      users.push({
        uid,
        emails: [email, ...providerData.map((provider) => provider.email)].filter(Boolean),
        isSignedIn: providerData.length > 0,
        createdAt: Date.parse(metadata.creationTime),
        lastRefreshAt: metadata.lastRefreshTime ? Date.parse(metadata.lastRefreshTime) : null,
      });
    }
    pageToken = page.pageToken;
  } while (pageToken);
  return users;
}

async function readCollection(db, name) {
  const snapshot = await db.collectionGroup(name).select(...COLLECTION_FIELDS[name]).get();
  return snapshot.docs
    .filter((doc) => doc.ref.parent.parent?.parent.path === 'users')
    .map((doc) => ({
      uid: doc.ref.parent.parent.id,
      id: doc.id,
      createdAt: doc.createTime.toMillis(),
      data: doc.data(),
    }));
}

async function main() {
  const { key, since, until, now } = parseArgs(process.argv);
  const exclusion = readExclusion();
  const serviceAccount = require(path.resolve(key));
  const projectId = serviceAccount.project_id;
  assertProjectAllowed({ projectId, clock: Date.now(), allowedFrom: ALLOWED_FROM });

  admin.initializeApp({ credential: admin.credential.cert(serviceAccount), projectId });
  const db = admin.firestore();
  const users = await readUsers();
  const names = Object.keys(COLLECTION_FIELDS);
  const docs = await Promise.all(names.map((name) => readCollection(db, name)));
  const collections = Object.fromEntries(names.map((name, index) => [name, docs[index]]));

  const stats = usageStats({ users, collections, exclusion, since, until, now });
  console.log(formatStats(stats, { projectId, since, until, now }));
}

main().catch((err) => {
  console.error(err.message);
  process.exit(1);
});
