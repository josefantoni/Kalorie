const RECOMMENDED_FOOD_IDS = [
  '7102695429905',
  '2000000000206',
  '6038882153971',
  '2000000000138',
  '2000000000046',
  '6535137888295',
  '5546229762423',
];

const SNAPSHOT_FIELDS = [
  'id', 'cz_name', 'sk_name', 'eng_name', 'weight', 'date', 'energy_kj', 'calories_per_hundred_grams',
  'fat', 'fat_saturated', 'fat_unsaturated_fatty_acids', 'carbohydrate', 'carbohydrate_pure_sugar',
  'fiber', 'protein', 'salt', 'portions', 'measure_unit', 'alcohol_by_volume', 'photo_url',
];
const ALREADY_EXISTS = 6;
const NOT_FOUND = 5;

const favouritesPath = (uid) => `users/${uid}/stats/favourites`;

function catalogueSnapshot(id, data) {
  const snapshot = { food_item_kind: 'catalogue' };
  for (const field of SNAPSHOT_FIELDS) {
    if (data[field] !== undefined && data[field] !== null) snapshot[field] = data[field];
  }
  snapshot.id = id;
  return snapshot;
}

async function recommendedEntries(db) {
  const refs = RECOMMENDED_FOOD_IDS.map((id) => db.doc(`foodItems/${id}`));
  const docs = await db.getAll(...refs);
  const entries = {};
  docs.forEach((doc, order) => {
    if (doc.exists) entries[doc.id] = { ...catalogueSnapshot(doc.id, doc.data()), recommended_order: order };
  });
  return entries;
}

async function seedRecommended(db, uid) {
  const entries = await recommendedEntries(db);
  try {
    await db.doc(favouritesPath(uid)).create({ entries });
  } catch (error) {
    if (error.code !== ALREADY_EXISTS) throw error;
  }
}

async function deleteFavourites(db, uid) {
  try {
    await db.doc(favouritesPath(uid)).delete();
  } catch (error) {
    if (error.code !== NOT_FOUND) throw error;
  }
}

module.exports = {
  RECOMMENDED_FOOD_IDS,
  catalogueSnapshot,
  seedRecommended,
  deleteFavourites,
  favouritesPath,
};
