const { describe, it, before, after, beforeEach } = require('node:test');
const assert = require('node:assert/strict');
const { initializeApp, deleteApp } = require('firebase-admin/app');
const { getFirestore, FieldValue } = require('firebase-admin/firestore');
const {
  RECOMMENDED_FOOD_IDS,
  seedRecommended,
  mirrorLegacyFavourite,
  deleteFavourites,
  mergedEntries,
  favouritesPath,
} = require('../favourites');
const { propagate } = require('../propagate');

const [EGG, CHICKEN] = RECOMMENDED_FOOD_IDS;
const OTHER = '8593803625270';

let app;
let db;

before(() => {
  process.env.FIRESTORE_EMULATOR_HOST ??= '127.0.0.1:8080';
  app = initializeApp({ projectId: 'demo-kalorie' }, 'favourites-tests');
  db = getFirestore(app);
});

after(() => deleteApp(app));

beforeEach(async () => {
  await fetch(`http://${process.env.FIRESTORE_EMULATOR_HOST}/emulator/v1/projects/demo-kalorie/databases/(default)/documents`, {
    method: 'DELETE',
  });
});

const catalogue = (id, extra = {}) =>
  db.doc(`foodItems/${id}`).set({
    id, cz_name: `cz ${id}`, sk_name: `sk ${id}`, eng_name: `en ${id}`, cz_name_folded: 'x',
    weight: 100, date: 1_700_000_000, calories_per_hundred_grams: 150, fat: 1, fat_unsaturated_fatty_acids: 0,
    carbohydrate: 2, carbohydrate_pure_sugar: 0, protein: 3, salt: 0, ...extra,
  });

const entries = async (uid) => (await db.doc(favouritesPath(uid)).get()).get('entries');

describe('seedRecommended', () => {
  it('writes every recommended catalogue item, in list order, as a recommendation and not a favourite', async () => {
    for (const id of RECOMMENDED_FOOD_IDS) await catalogue(id);
    await seedRecommended(db, 'u');

    const seeded = await entries('u');
    assert.deepEqual(
      Object.keys(seeded).sort((a, b) => seeded[a].recommended_order - seeded[b].recommended_order),
      RECOMMENDED_FOOD_IDS,
    );
    assert.equal(seeded[EGG].food_item_kind, 'catalogue');
    assert.equal(seeded[EGG].calories_per_hundred_grams, 150);
    assert.equal('favourited_at' in seeded[EGG], false);
    assert.equal('cz_name_folded' in seeded[EGG], false);
  });

  it('skips a recommended item missing from the catalogue', async () => {
    await catalogue(EGG);
    await seedRecommended(db, 'u');
    assert.deepEqual(Object.keys(await entries('u')), [EGG]);
  });

  it('never overwrites an existing favourites document', async () => {
    await catalogue(EGG);
    await db.doc(favouritesPath('u')).set({ entries: { [OTHER]: { id: OTHER, favourited_at: 5 } } });
    await seedRecommended(db, 'u');
    assert.deepEqual(Object.keys(await entries('u')), [OTHER]);
  });
});

describe('mirrorLegacyFavourite', () => {
  it('copies a favourite written by an old client and keeps the recommendation of the same food', async () => {
    await catalogue(EGG);
    await seedRecommended(db, 'u');
    await mirrorLegacyFavourite(db, FieldValue, 'u', EGG, { id: EGG, cz_name: 'Vejce', favourited_at: 7 });

    const egg = (await entries('u'))[EGG];
    assert.equal(egg.favourited_at, 7);
    assert.equal(egg.recommended_order, 0);
  });

  it('turns a removed recommended favourite back into a recommendation', async () => {
    await catalogue(EGG);
    await seedRecommended(db, 'u');
    await mirrorLegacyFavourite(db, FieldValue, 'u', EGG, { id: EGG, favourited_at: 7 });
    await mirrorLegacyFavourite(db, FieldValue, 'u', EGG, null);

    const egg = (await entries('u'))[EGG];
    assert.equal('favourited_at' in egg, false);
    assert.equal(egg.recommended_order, 0);
  });

  it('drops a removed favourite that was never recommended', async () => {
    await mirrorLegacyFavourite(db, FieldValue, 'u', OTHER, { id: OTHER, favourited_at: 7 });
    await mirrorLegacyFavourite(db, FieldValue, 'u', OTHER, null);
    assert.deepEqual(await entries('u'), {});
  });

  it('does not create a document for a removal after the account was deleted', async () => {
    await mirrorLegacyFavourite(db, FieldValue, 'u', OTHER, null);
    assert.equal((await db.doc(favouritesPath('u')).get()).exists, false);
  });
});

describe('deleteFavourites', () => {
  it('deletes the document and tolerates a missing one', async () => {
    await db.doc(favouritesPath('u')).set({ entries: {} });
    await deleteFavourites(db, 'u');
    await deleteFavourites(db, 'u');
    assert.equal((await db.doc(favouritesPath('u')).get()).exists, false);
  });
});

describe('mergedEntries', () => {
  it('keeps a favourite from the old collection when the food is also recommended', () => {
    const merged = mergedEntries(
      { [EGG]: { id: EGG, recommended_order: 0 } },
      { [EGG]: { id: EGG, favourited_at: 7 }, [OTHER]: { id: OTHER, favourited_at: 8 } },
      { [EGG]: { id: EGG, recommended_order: 0 }, [CHICKEN]: { id: CHICKEN, recommended_order: 1 } },
    );
    assert.equal(merged[EGG].favourited_at, 7);
    assert.equal(merged[EGG].recommended_order, 0);
    assert.equal(merged[OTHER].favourited_at, 8);
    assert.equal(merged[CHICKEN].recommended_order, 1);
    assert.equal('favourited_at' in merged[CHICKEN], false);
  });
});

describe('propagate into the favourites document', () => {
  it('renames a favourite and a recommendation and leaves their state alone', async () => {
    await db.doc(favouritesPath('u')).set({
      entries: {
        [EGG]: { id: EGG, food_item_kind: 'catalogue', cz_name: 'Old', recommended_order: 0 },
        [OTHER]: { id: OTHER, food_item_kind: 'catalogue', cz_name: 'Old', favourited_at: 9 },
      },
    });
    await propagate(db, EGG, { cz_name: 'Old' }, { cz_name: 'New' });
    await propagate(db, OTHER, { cz_name: 'Old' }, { cz_name: 'New' });

    const result = await entries('u');
    assert.equal(result[EGG].cz_name, 'New');
    assert.equal(result[EGG].recommended_order, 0);
    assert.equal(result[OTHER].cz_name, 'New');
    assert.equal(result[OTHER].favourited_at, 9);
  });
});
