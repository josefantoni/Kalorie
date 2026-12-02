const { onDocumentWritten } = require('firebase-functions/v2/firestore');
const functionsV1 = require('firebase-functions/v1');
const { initializeApp } = require('firebase-admin/app');
const { getFirestore, FieldValue } = require('firebase-admin/firestore');
const { propagateCurrent } = require('./propagate');
const { seedRecommended, mirrorLegacyFavourite, deleteFavourites } = require('./favourites');

initializeApp();

exports.propagateCatalogueChanges = onDocumentWritten(
  { document: 'foodItems/{id}', region: 'europe-west1', timeoutSeconds: 540, memory: '512MiB' },
  (event) =>
    propagateCurrent(
      getFirestore(),
      event.params.id,
      event.data.before.exists ? event.data.before.data() : null,
    ),
);

exports.seedRecommendedFoods = functionsV1
  .region('europe-west1')
  .auth.user()
  .onCreate((user) => seedRecommended(getFirestore(), user.uid));

exports.deleteFavouritesWithAccount = functionsV1
  .region('europe-west1')
  .auth.user()
  .onDelete((user) => deleteFavourites(getFirestore(), user.uid));

exports.mirrorLegacyFavourites = onDocumentWritten(
  { document: 'users/{uid}/favouriteFoods/{id}', region: 'europe-west1' },
  (event) =>
    mirrorLegacyFavourite(
      getFirestore(),
      FieldValue,
      event.params.uid,
      event.params.id,
      event.data.after.exists ? event.data.after.data() : null,
    ),
);
