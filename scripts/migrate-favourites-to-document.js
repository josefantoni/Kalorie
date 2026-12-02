#!/usr/bin/env node

const admin = require('firebase-admin');
const path = require('path');
const { recommendedEntries, mergedEntries, favouritesPath } = require('../backend/functions/favourites');

const USAGE = 'usage: node scripts/migrate-favourites-to-document.js --key <service-account.json> [--dry-run]';

function parseArgs(argv) {
  const args = { dryRun: false, key: null };
  for (let i = 2; i < argv.length; i++) {
    if (argv[i] === '--dry-run') args.dryRun = true;
    else if (argv[i] === '--key') args.key = argv[++i];
  }
  return args;
}

async function migrateUser(db, uid, recommended, dryRun) {
  const ref = db.doc(favouritesPath(uid));
  return db.runTransaction(async (transaction) => {
    const [legacySnapshot, current] = await Promise.all([
      transaction.get(db.collection(`users/${uid}/favouriteFoods`)),
      transaction.get(ref),
    ]);
    const legacy = Object.fromEntries(legacySnapshot.docs.map((doc) => [doc.id, { ...doc.data(), id: doc.id }]));
    const existing = current.exists ? current.get('entries') ?? {} : {};
    const entries = mergedEntries(existing, legacy, recommended);
    if (!dryRun) transaction.set(ref, { entries });
    const favourites = Object.values(entries).filter((entry) => entry.favourited_at !== undefined).length;
    return { legacy: legacySnapshot.size, favourites, total: Object.keys(entries).length };
  });
}

async function main() {
  const args = parseArgs(process.argv);
  if (!args.key) {
    console.error(USAGE);
    process.exit(1);
  }
  const serviceAccount = require(path.resolve(args.key));
  admin.initializeApp({ credential: admin.credential.cert(serviceAccount) });
  const db = admin.firestore();
  console.log(`Project: ${serviceAccount.project_id}${args.dryRun ? ' (dry run, nothing is written)' : ''}`);

  const recommended = await recommendedEntries(db);
  console.log(`Recommended foods found in the catalogue: ${Object.keys(recommended).length}`);

  const users = await db.collection('users').listDocuments();
  let mismatches = 0;
  for (const user of users) {
    const result = await migrateUser(db, user.id, recommended, args.dryRun);
    if (result.favourites < result.legacy) mismatches++;
    console.log(`${user.id}: ${result.legacy} in favouriteFoods -> ${result.favourites} favourites, ${result.total} entries`);
  }
  console.log(`Users: ${users.length}, with fewer favourites than in favouriteFoods: ${mismatches}`);
  if (mismatches > 0) process.exitCode = 1;
}

main().catch((error) => {
  console.error(error);
  process.exit(1);
});
