package antoni.kalorie.core.usecases

import antoni.kalorie.core.auth.AuthCommandProviderProtocol
import antoni.kalorie.core.auth.AuthError
import antoni.kalorie.core.auth.AuthProviderProtocol
import antoni.kalorie.core.auth.PendingMergeSnapshot
import antoni.kalorie.core.auth.PendingMergeSnapshotStoreProtocol
import antoni.kalorie.core.networking.AppSettingsDTO
import antoni.kalorie.core.networking.BodyWeightDTO
import antoni.kalorie.core.networking.DailyGoalsDTO
import antoni.kalorie.core.networking.FavouriteFoodDTO
import antoni.kalorie.core.networking.FavouritesDocumentDTO
import antoni.kalorie.core.networking.FirestoreDataProviderProtocol
import antoni.kalorie.core.networking.FoodConsumedDTO
import antoni.kalorie.core.networking.FoodItemPersonalPortionsDTO
import antoni.kalorie.core.networking.MergedAnonymousAccountDTO
import antoni.kalorie.core.networking.MyCreatedMealDTO
import antoni.kalorie.core.networking.batchSetAsync
import antoni.kalorie.core.networking.loadAsync
import antoni.kalorie.core.networking.setAsync
import antoni.kalorie.core.networking.setEntriesAsync
import antoni.kalorie.core.utils.Constants
import antoni.kalorie.core.utils.instantFromEpochSeconds
import com.google.firebase.auth.AuthCredential
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

interface MigrateAnonymousDataUseCaseProtocol {
    suspend fun migrate(sourceUserId: String, credential: AuthCredential)
    suspend fun resumeIfNeeded()
}

class MigrateAnonymousDataUseCase(
    private val dataProvider: FirestoreDataProviderProtocol,
    private val authProvider: AuthProviderProtocol,
    private val authCommandProvider: AuthCommandProviderProtocol,
    private val snapshotStore: PendingMergeSnapshotStoreProtocol,
) : MigrateAnonymousDataUseCaseProtocol {

    // MARK: - Functions

    override suspend fun migrate(sourceUserId: String, credential: AuthCredential) {
        val snapshot = coroutineScope {
            val foodConsumed = async { dataProvider.loadAsync<FoodConsumedDTO>(from = Constants.Firestore.foodConsumed(sourceUserId)) }
            val favouriteFoods = async { loadFavourites(sourceUserId) }
            val myCreatedMeals = async { dataProvider.loadAsync<MyCreatedMealDTO>(from = Constants.Firestore.myCreatedMeals(sourceUserId)) }
            val foodItemPortions = async {
                dataProvider.loadAsync<FoodItemPersonalPortionsDTO>(from = Constants.Firestore.foodItemPortions(sourceUserId))
            }
            val bodyWeights = async { dataProvider.loadAsync<BodyWeightDTO>(from = Constants.Firestore.bodyWeights(sourceUserId)) }
            val appSettings = async {
                dataProvider.loadAsync<AppSettingsDTO>(
                    id = Constants.Firestore.APP_SETTINGS_DOCUMENT_ID,
                    from = Constants.Firestore.settings(sourceUserId),
                )
            }
            val dailyGoals = async {
                dataProvider.loadAsync<DailyGoalsDTO>(
                    id = Constants.Firestore.GOALS_DOCUMENT_ID,
                    from = Constants.Firestore.settings(sourceUserId),
                )
            }
            PendingMergeSnapshot(
                sourceAnonymousUserId = sourceUserId,
                foodConsumed = foodConsumed.await(),
                favouriteFoods = favouriteFoods.await(),
                myCreatedMeals = myCreatedMeals.await(),
                foodItemPortions = foodItemPortions.await(),
                bodyWeights = bodyWeights.await(),
                appSettings = appSettings.await(),
                dailyGoals = dailyGoals.await(),
            )
        }
        snapshotStore.save(snapshot)
        // Signing in changes the user id, which disposes the screen whose scope runs this merge.
        withContext(NonCancellable) {
            authCommandProvider.signIn(credential)
            writeAndCleanup(snapshot)
        }
    }

    override suspend fun resumeIfNeeded() {
        val snapshot = snapshotStore.load() ?: return
        val currentUserId = authProvider.userId ?: return
        if (currentUserId == snapshot.sourceAnonymousUserId) {
            snapshotStore.delete()
        } else {
            writeAndCleanup(snapshot)
        }
    }

    // MARK: - Private

    private suspend fun writeAndCleanup(snapshot: PendingMergeSnapshot) {
        val userId = authProvider.userId ?: throw AuthError.NotAuthenticated
        dataProvider.batchSetAsync(snapshot.foodConsumed.map { it to it.id }, inCollection = Constants.Firestore.foodConsumed(userId))
        writeFavourites(snapshot, userId)
        dataProvider.batchSetAsync(snapshot.myCreatedMeals.map { it to it.id }, inCollection = Constants.Firestore.myCreatedMeals(userId))
        dataProvider.batchSetAsync(snapshot.foodItemPortions.map { it to it.id }, inCollection = Constants.Firestore.foodItemPortions(userId))
        writeBodyWeights(snapshot, userId)
        writeAppSettings(snapshot, userId)
        writeDailyGoals(snapshot, userId)
        dataProvider.setAsync(
            MergedAnonymousAccountDTO(id = snapshot.sourceAnonymousUserId),
            id = snapshot.sourceAnonymousUserId,
            inCollection = Constants.Firestore.mergedAnonymousAccounts(userId),
        )
        snapshotStore.delete()
    }

    private suspend fun loadFavourites(userId: String): List<FavouriteFoodDTO> = coroutineScope {
        val legacy = async { dataProvider.loadAsync<FavouriteFoodDTO>(from = Constants.Firestore.favouriteFoods(userId)) }
        val document = async {
            dataProvider.loadAsync<FavouritesDocumentDTO>(id = Constants.Firestore.FAVOURITES_DOCUMENT_ID, from = Constants.Firestore.stats(userId))
        }
        val entries = document.await()?.decodedEntries().orEmpty()
        val legacyOnly = legacy.await().filter { it.id !in entries }
        (entries.values + legacyOnly).filter { it.favouritedAt != null }
    }

    private suspend fun writeFavourites(snapshot: PendingMergeSnapshot, userId: String) {
        val favourites = snapshot.favouriteFoods.filter { it.favouritedAt != null }
        if (favourites.isEmpty()) return
        val collection = Constants.Firestore.stats(userId)
        val documentId = Constants.Firestore.FAVOURITES_DOCUMENT_ID
        val account = dataProvider.loadAsync<FavouritesDocumentDTO>(id = documentId, from = collection)?.decodedEntries().orEmpty()
        val entries = favourites.map { favourite ->
            val entry = FavouriteFoodDTO(
                item = favourite.asDomain(),
                favouritedAt = favourite.favouritedAt?.let(::instantFromEpochSeconds),
                recommendedOrder = account[favourite.id]?.recommendedOrder,
            )
            entry to favourite.id
        }
        dataProvider.setEntriesAsync(entries, documentId = documentId, inCollection = collection)
    }

    private suspend fun writeBodyWeights(snapshot: PendingMergeSnapshot, userId: String) {
        if (snapshot.bodyWeights.isEmpty()) return
        val collection = Constants.Firestore.bodyWeights(userId)
        val accountDays = dataProvider.loadAsync<BodyWeightDTO>(from = collection).map { it.id }.toSet()
        val missing = snapshot.bodyWeights.filter { it.id !in accountDays }.map { it to it.id }
        dataProvider.batchSetAsync(missing, inCollection = collection)
    }

    private suspend fun writeAppSettings(snapshot: PendingMergeSnapshot, userId: String) {
        val anonymousSettings = snapshot.appSettings ?: return
        val collection = Constants.Firestore.settings(userId)
        val accountSettings = dataProvider.loadAsync<AppSettingsDTO>(id = Constants.Firestore.APP_SETTINGS_DOCUMENT_ID, from = collection)
        if (accountSettings != null) return
        dataProvider.setAsync(anonymousSettings, id = Constants.Firestore.APP_SETTINGS_DOCUMENT_ID, inCollection = collection)
    }

    private suspend fun writeDailyGoals(snapshot: PendingMergeSnapshot, userId: String) {
        val anonymousGoals = snapshot.dailyGoals ?: return
        val collection = Constants.Firestore.settings(userId)
        val accountGoals = dataProvider.loadAsync<DailyGoalsDTO>(id = Constants.Firestore.GOALS_DOCUMENT_ID, from = collection)
        if (accountGoals != null) return
        dataProvider.setAsync(anonymousGoals, id = Constants.Firestore.GOALS_DOCUMENT_ID, inCollection = collection)
    }
}
