package antoni.kalorie.core.usecases

import antoni.kalorie.core.auth.AuthCommandProviderFake
import antoni.kalorie.core.auth.AuthProviderFake
import antoni.kalorie.core.auth.PendingMergeSnapshot
import antoni.kalorie.core.auth.PendingMergeSnapshotStoreFake
import antoni.kalorie.core.models.AppSettingsDomain
import antoni.kalorie.core.models.BodyWeightDomain
import antoni.kalorie.core.models.BodyWeightUnit
import antoni.kalorie.core.models.DailyGoalDomain
import antoni.kalorie.core.models.DailyGoalHistory
import antoni.kalorie.core.models.FoodItemDomain
import antoni.kalorie.core.models.FoodItemKind
import antoni.kalorie.core.models.FoodNutritionValues
import antoni.kalorie.core.models.FoodPortionDomain
import antoni.kalorie.core.models.MyCreatedMealDomain
import antoni.kalorie.core.models.MyCreatedMealIngredientDomain
import antoni.kalorie.core.networking.AppSettingsDTO
import antoni.kalorie.core.networking.BodyWeightDTO
import antoni.kalorie.core.networking.DailyGoalsDTO
import antoni.kalorie.core.networking.FavouriteFoodDTO
import antoni.kalorie.core.networking.FirestoreDataProviderFake
import antoni.kalorie.core.networking.FoodConsumedDTO
import antoni.kalorie.core.networking.FoodItemPersonalPortionsDTO
import antoni.kalorie.core.networking.FoodPortionDTO
import antoni.kalorie.core.networking.MyCreatedMealDTO
import antoni.kalorie.core.networking.makeFavouritesDocument
import antoni.kalorie.core.utils.Constants
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MigrateAnonymousDataUseCaseTest {

    // MARK: - Properties

    private val sourceFavouritesKey = Constants.Firestore.stats("anon-1") to "favourites"

    // MARK: - Tests

    @Test
    fun migrate_carriesFavouriteFoodsThroughWithSameLifecycleAsFoodConsumed() = runTest {
        val sut = makeSUT()
        sut.dataProvider.stubbedDocumentByCollectionAndId = mapOf(sourceFavouritesKey to makeFavouritesDocument(listOf(makeFavourite("fav1"))))

        sut.useCase.migrate("anon-1", makeCredential())

        assertEquals(
            "an anonymous user's favourites must survive sign-in exactly like their logged food",
            listOf("fav1"),
            sut.dataProvider.setEntriesSavedItems.map { it.second },
        )
        assertEquals("users/target-1/stats", sut.dataProvider.setEntriesCollection)
        assertEquals("favourites", sut.dataProvider.setEntriesDocumentId)
    }

    @Test
    fun migrate_carriesFavouritesFromALegacyCollectionToo() = runTest {
        val sut = makeSUT()
        sut.dataProvider.stubbedDocumentsByCollection = mapOf(Constants.Firestore.favouriteFoods("anon-1") to listOf(makeFavourite("legacy")))

        sut.useCase.migrate("anon-1", makeCredential())

        assertEquals(listOf("legacy"), sut.dataProvider.setEntriesSavedItems.map { it.second })
    }

    @Test
    fun migrate_leavesTheAnonymousRecommendationsBehind_becauseTheAccountHasItsOwn() = runTest {
        val sut = makeSUT()
        sut.dataProvider.stubbedDocumentByCollectionAndId = mapOf(
            sourceFavouritesKey to makeFavouritesDocument(listOf(makeFavourite("egg", favouritedAt = null, recommendedOrder = 0))),
        )

        sut.useCase.migrate("anon-1", makeCredential())

        assertEquals(0, sut.dataProvider.setEntriesSavedItems.size)
    }

    @Test
    fun migrate_aFavouriteTheAccountRecommends_keepsTheAccountsRecommendedOrder() = runTest {
        val sut = makeSUT()
        sut.dataProvider.stubbedDocumentByCollectionAndId = mapOf(
            sourceFavouritesKey to makeFavouritesDocument(listOf(makeFavourite("egg"))),
            (Constants.Firestore.stats("target-1") to "favourites") to makeFavouritesDocument(
                listOf(makeFavourite("egg", favouritedAt = null, recommendedOrder = 3)),
            ),
        )

        sut.useCase.migrate("anon-1", makeCredential())

        val written = sut.dataProvider.setEntriesSavedItems.first().first as FavouriteFoodDTO
        assertEquals(3, written.recommendedOrder)
        assertNotNull(written.favouritedAt)
    }

    @Test
    fun migrate_carriesMyCreatedMealsThroughWithSameLifecycleAsFoodConsumed() = runTest {
        val sut = makeSUT()
        sut.dataProvider.stubbedDocumentsByCollection = mapOf(Constants.Firestore.myCreatedMeals("anon-1") to listOf(makeMeal("meal1")))

        sut.useCase.migrate("anon-1", makeCredential())

        assertEquals(
            "an anonymous user's created meals must survive sign-in exactly like their logged food",
            listOf("meal1"),
            sut.dataProvider.batchSavedItemsByCollection[Constants.Firestore.myCreatedMeals("target-1")]?.map { it.second },
        )
    }

    @Test
    fun migrate_carriesFoodItemPortionsThroughWithSameLifecycleAsFoodConsumed() = runTest {
        val sut = makeSUT()
        sut.dataProvider.stubbedDocumentsByCollection = mapOf(Constants.Firestore.foodItemPortions("anon-1") to listOf(makePortions("12345678")))

        sut.useCase.migrate("anon-1", makeCredential())

        assertEquals(
            "an anonymous user's personal portions must survive sign-in exactly like their logged food",
            listOf("12345678"),
            sut.dataProvider.batchSavedItemsByCollection[Constants.Firestore.foodItemPortions("target-1")]?.map { it.second },
        )
    }

    @Test
    fun migrate_signsInWithCredentialAfterSavingSnapshot() = runTest {
        val sut = makeSUT()
        sut.dataProvider.stubbedDocumentsByCollection = mapOf(Constants.Firestore.foodConsumed("anon-1") to listOf(makeFood("f1")))

        sut.useCase.migrate("anon-1", makeCredential())

        assertEquals(1, sut.authCommandProvider.signInCallCount)
        assertNull("the snapshot must be deleted once the merge is done", sut.snapshotStore.stubbedSnapshot)
    }

    @Test
    fun migrate_withEmptySource_writesNoItemsAndCleansUp() = runTest {
        val sut = makeSUT()

        sut.useCase.migrate("anon-1", makeCredential())

        assertEquals(0, sut.dataProvider.batchSavedItemsByCollection[Constants.Firestore.foodConsumed("target-1")]?.size)
        assertEquals(1, sut.snapshotStore.deleteCallCount)
    }

    @Test
    fun migrate_runTwice_isIdempotent() = runTest {
        val sut = makeSUT()
        sut.dataProvider.stubbedDocumentsByCollection = mapOf(
            Constants.Firestore.foodConsumed("anon-1") to listOf(makeFood("f1"), makeFood("f2")),
        )

        sut.useCase.migrate("anon-1", makeCredential())
        sut.useCase.migrate("anon-1", makeCredential())

        assertEquals(
            "writing the same ids again overwrites rather than duplicates",
            2,
            sut.dataProvider.batchSavedItemsByCollection[Constants.Firestore.foodConsumed("target-1")]?.size,
        )
    }

    @Test
    fun migrate_marksTheSourceAnonymousAccountOnTheTargetUser_becauseOnlyTheTargetCanWriteAfterSignIn() = runTest {
        val sut = makeSUT(currentUserId = "target-1")

        sut.useCase.migrate("anon-1", makeCredential())

        assertEquals(Constants.Firestore.mergedAnonymousAccounts("target-1"), sut.dataProvider.setSavedCollection)
        assertEquals("anon-1", sut.dataProvider.setSavedId)
    }

    @Test
    fun resumeIfNeeded_whenAlreadyOnTargetUid_marksTheSourceAnonymousAccount() = runTest {
        val sut = makeSUT(currentUserId = "target-1")
        sut.snapshotStore.stubbedSnapshot = PendingMergeSnapshot(sourceAnonymousUserId = "anon-1", foodConsumed = emptyList())

        sut.useCase.resumeIfNeeded()

        assertEquals("anon-1", sut.dataProvider.setSavedId)
    }

    @Test
    fun resumeIfNeeded_whenStillOnSourceUid_marksNothing_becauseTheMergeNeverHappened() = runTest {
        val sut = makeSUT(currentUserId = "anon-1")
        sut.snapshotStore.stubbedSnapshot = PendingMergeSnapshot(sourceAnonymousUserId = "anon-1", foodConsumed = emptyList())

        sut.useCase.resumeIfNeeded()

        assertEquals(null, sut.dataProvider.setSavedId)
    }

    @Test
    fun resumeIfNeeded_withNoSnapshot_doesNothing() = runTest {
        val sut = makeSUT()

        sut.useCase.resumeIfNeeded()

        assertEquals(emptyMap<String, Any>(), sut.dataProvider.batchSavedItemsByCollection)
        assertEquals(0, sut.authCommandProvider.signInCallCount)
    }

    @Test
    fun resumeIfNeeded_whenStillOnSourceUid_discardsSnapshotWithoutWriting() = runTest {
        val sut = makeSUT(currentUserId = "anon-1")
        sut.snapshotStore.stubbedSnapshot = PendingMergeSnapshot(sourceAnonymousUserId = "anon-1", foodConsumed = listOf(makeFood("f1")))

        sut.useCase.resumeIfNeeded()

        assertEquals(emptyMap<String, Any>(), sut.dataProvider.batchSavedItemsByCollection)
        assertEquals(1, sut.snapshotStore.deleteCallCount)
    }

    @Test
    fun resumeIfNeeded_whenAlreadyOnTargetUid_finishesWriteAndCleansUp() = runTest {
        val sut = makeSUT(currentUserId = "target-1")
        sut.snapshotStore.stubbedSnapshot = PendingMergeSnapshot(sourceAnonymousUserId = "anon-1", foodConsumed = listOf(makeFood("f1")))

        sut.useCase.resumeIfNeeded()

        assertEquals(1, sut.dataProvider.batchSavedItemsByCollection[Constants.Firestore.foodConsumed("target-1")]?.size)
        assertEquals(1, sut.snapshotStore.deleteCallCount)
    }

    @Test
    fun migrate_bodyWeights_accountWinsEveryDayBothHave_andAnonymousOnlyDaysAreAdded() = runTest {
        val sut = makeSUT()
        sut.dataProvider.stubbedDocumentsByCollection = mapOf(
            Constants.Firestore.bodyWeights("anon-1") to listOf(makeWeight("2026-10-01", 80.0), makeWeight("2026-10-02", 81.0)),
            Constants.Firestore.bodyWeights("target-1") to listOf(makeWeight("2026-10-02", 70.0)),
        )

        sut.useCase.migrate("anon-1", makeCredential())

        assertEquals(
            "a blind write would overwrite the account's own weight for 2026-10-02",
            listOf("2026-10-01"),
            sut.dataProvider.batchSavedItemsByCollection[Constants.Firestore.bodyWeights("target-1")]?.map { it.second },
        )
    }

    @Test
    fun migrate_bodyWeights_resumeAfterPartialFailure_equalsFullRun() = runTest {
        val sut = makeSUT()
        sut.snapshotStore.stubbedSnapshot = PendingMergeSnapshot(
            sourceAnonymousUserId = "anon-1",
            foodConsumed = emptyList(),
            bodyWeights = listOf(makeWeight("2026-10-01", 80.0), makeWeight("2026-10-02", 81.0)),
        )
        sut.dataProvider.stubbedDocumentsByCollection = mapOf(Constants.Firestore.bodyWeights("target-1") to listOf(makeWeight("2026-10-01", 80.0)))

        sut.useCase.resumeIfNeeded()

        assertEquals(
            listOf("2026-10-02"),
            sut.dataProvider.batchSavedItemsByCollection[Constants.Firestore.bodyWeights("target-1")]?.map { it.second },
        )
    }

    @Test
    fun migrate_settings_writtenOnlyWhenAccountHasNone() = runTest {
        val sut = makeSUT()
        sut.dataProvider.stubbedDocumentByCollectionAndId = mapOf(
            (Constants.Firestore.settings("anon-1") to "app") to AppSettingsDTO(AppSettingsDomain(showBodyWeight = false, bodyWeightUnit = BodyWeightUnit.LB)),
        )

        sut.useCase.migrate("anon-1", makeCredential())

        assertTrue(sut.dataProvider.setSavedPairs.contains(Constants.Firestore.settings("target-1") to "app"))
    }

    @Test
    fun migrate_settings_accountSettingsAreNeverOverwritten() = runTest {
        val sut = makeSUT()
        sut.dataProvider.stubbedDocumentByCollectionAndId = mapOf(
            (Constants.Firestore.settings("anon-1") to "app") to AppSettingsDTO(AppSettingsDomain(showBodyWeight = false, bodyWeightUnit = BodyWeightUnit.LB)),
            (Constants.Firestore.settings("target-1") to "app") to AppSettingsDTO(AppSettingsDomain.defaults),
        )

        sut.useCase.migrate("anon-1", makeCredential())

        assertFalse(sut.dataProvider.setSavedPairs.any { it.first == Constants.Firestore.settings("target-1") })
    }

    @Test
    fun migrate_goals_writtenOnlyWhenAccountHasNone() = runTest {
        val sut = makeSUT()
        sut.dataProvider.stubbedDocumentByCollectionAndId = mapOf(
            (Constants.Firestore.settings("anon-1") to "goals") to makeGoals(),
        )

        sut.useCase.migrate("anon-1", makeCredential())

        assertTrue(sut.dataProvider.setSavedPairs.contains(Constants.Firestore.settings("target-1") to "goals"))
    }

    @Test
    fun migrate_goals_accountGoalsAreNeverOverwritten() = runTest {
        val sut = makeSUT()
        sut.dataProvider.stubbedDocumentByCollectionAndId = mapOf(
            (Constants.Firestore.settings("anon-1") to "goals") to makeGoals(),
            (Constants.Firestore.settings("target-1") to "goals") to makeGoals(),
        )

        sut.useCase.migrate("anon-1", makeCredential())

        assertFalse(sut.dataProvider.setSavedPairs.any { it.first == Constants.Firestore.settings("target-1") })
    }

    @Test
    fun migrate_goals_capturedInSnapshotBeforeSignIn() = runTest {
        val sut = makeSUT()
        sut.dataProvider.stubbedDocumentByCollectionAndId = mapOf(
            (Constants.Firestore.settings("anon-1") to "goals") to makeGoals(),
        )

        sut.useCase.migrate("anon-1", makeCredential())

        assertTrue(sut.dataProvider.loadedIdCollections.contains(Constants.Firestore.settings("anon-1")))
    }

    @Test
    fun migrate_withoutBodyWeights_readsNothingFromTheAccount() = runTest {
        val sut = makeSUT()

        sut.useCase.migrate("anon-1", makeCredential())

        assertFalse(sut.dataProvider.loadedCollections.contains(Constants.Firestore.bodyWeights("target-1")))
    }

    @Test
    fun migrate_cancelledBySigningIn_stillWritesEverythingAndDeletesSnapshot() = runTest {
        val sut = makeSUT()
        sut.dataProvider.stubbedDocumentsByCollection = mapOf(
            Constants.Firestore.foodConsumed("anon-1") to listOf(makeFood("f1")),
            Constants.Firestore.bodyWeights("anon-1") to listOf(makeWeight("2026-10-01", 80.0)),
        )
        sut.dataProvider.stubbedDocumentByCollectionAndId = mapOf(
            (Constants.Firestore.settings("anon-1") to "goals") to makeGoals(),
            sourceFavouritesKey to makeFavouritesDocument(listOf(makeFavourite("fav1"))),
        )
        sut.dataProvider.onBatchSet = { yield() }
        lateinit var merge: Job
        sut.authCommandProvider.onSignIn = { merge.cancel() }

        merge = launch { sut.useCase.migrate("anon-1", makeCredential()) }
        merge.join()

        assertEquals(
            "signing in disposes the screen that started the merge, which must not cut the writes off",
            listOf("fav1"),
            sut.dataProvider.setEntriesSavedItems.map { it.second },
        )
        assertEquals(
            listOf("2026-10-01"),
            sut.dataProvider.batchSavedItemsByCollection[Constants.Firestore.bodyWeights("target-1")]?.map { it.second },
        )
        assertTrue(sut.dataProvider.setSavedPairs.contains(Constants.Firestore.settings("target-1") to "goals"))
        assertEquals("anon-1", sut.dataProvider.setSavedId)
        assertNull("a snapshot left behind blocks linking and is replayed at the next launch", sut.snapshotStore.stubbedSnapshot)
    }

    // MARK: - Helpers

    private fun makeGoals() = DailyGoalsDTO(DailyGoalHistory(listOf(DailyGoalDomain("2026-11-01", kcalGoal = 2000.0))))

    private fun makeWeight(key: String, kilograms: Double) = BodyWeightDTO(BodyWeightDomain(dayKey = key, kilograms = kilograms))

    private class Fixture(
        val useCase: MigrateAnonymousDataUseCase,
        val dataProvider: FirestoreDataProviderFake,
        val authCommandProvider: AuthCommandProviderFake,
        val snapshotStore: PendingMergeSnapshotStoreFake,
    )

    private fun makeSUT(currentUserId: String? = "target-1"): Fixture {
        val dataProvider = FirestoreDataProviderFake()
        val authCommandProvider = AuthCommandProviderFake()
        val snapshotStore = PendingMergeSnapshotStoreFake()
        val useCase = MigrateAnonymousDataUseCase(
            dataProvider = dataProvider,
            authProvider = AuthProviderFake(userId = currentUserId),
            authCommandProvider = authCommandProvider,
            snapshotStore = snapshotStore,
        )
        return Fixture(useCase, dataProvider, authCommandProvider, snapshotStore)
    }

    private fun makeCredential(): AuthCredential = GoogleAuthProvider.getCredential("id-token", null)

    private fun makeFood(id: String) = FoodConsumedDTO(
        id = id,
        foodItemId = id,
        foodItemKind = FoodItemKind.CATALOGUE,
        czName = "Test",
        skName = "Test",
        engName = "Test",
        weight = 100.0,
        date = Instant.now().epochSecond.toDouble(),
        calories = 100,
        protein = 1.0,
        carbohydrate = 1.0,
        carbohydrateSugar = 1.0,
        fat = 1.0,
        fatUnsaturated = 1.0,
        fiber = 1.0,
        salt = 1.0,
    )

    private fun makeFavourite(id: String, favouritedAt: Instant? = Instant.now(), recommendedOrder: Int? = null) = FavouriteFoodDTO(
        item = FoodItemDomain(
            id = id,
            kind = FoodItemKind.CATALOGUE,
            czName = "Test",
            skName = "Test",
            engName = "Test",
            weight = 100.0,
            date = Instant.now(),
            energyKJ = 400.0,
            caloriesPerHundredGrams = 100.0,
            fat = 1.0,
            fatSaturated = 1.0,
            fatUnsaturatedFattyAcids = 1.0,
            carbohydrate = 1.0,
            carbohydratePureSugar = 1.0,
            fiber = 1.0,
            protein = 1.0,
            salt = 1.0,
        ),
        favouritedAt = favouritedAt,
        recommendedOrder = recommendedOrder,
    )

    private fun makeMeal(id: String) = MyCreatedMealDTO(
        MyCreatedMealDomain(
            id = id,
            name = "Test",
            ingredients = listOf(
                MyCreatedMealIngredientDomain(
                    foodItemId = "12345",
                    czName = "Test",
                    skName = "Test",
                    engName = "Test",
                    grams = 50.0,
                    nutrition = FoodNutritionValues(
                        energyKJ = 400.0,
                        caloriesPerHundredGrams = 100.0,
                        fat = 1.0,
                        fatSaturated = 1.0,
                        fatUnsaturatedFattyAcids = 1.0,
                        carbohydrate = 1.0,
                        carbohydratePureSugar = 1.0,
                        fiber = 1.0,
                        protein = 1.0,
                        salt = 1.0,
                    ),
                ),
            ),
            createdAt = Instant.now(),
            updatedAt = Instant.now(),
        ),
    )

    private fun makePortions(id: String) = FoodItemPersonalPortionsDTO(
        id = id,
        portions = listOf(FoodPortionDTO(FoodPortionDomain(name = "1 balení", grams = 33.0))),
    )
}
