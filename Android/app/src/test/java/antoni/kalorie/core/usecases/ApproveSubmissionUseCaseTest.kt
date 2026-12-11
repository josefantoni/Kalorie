package antoni.kalorie.core.usecases

import antoni.kalorie.core.auth.AuthError
import antoni.kalorie.core.auth.AuthProviderFake
import antoni.kalorie.core.models.FoodItemDomain
import antoni.kalorie.core.models.FoodItemFormPhoto
import antoni.kalorie.core.models.FoodItemKind
import antoni.kalorie.core.models.FoodItemSubmissionDomain
import antoni.kalorie.core.models.FoodItemSubmissionStatus
import antoni.kalorie.core.networking.FirestoreDataProviderFake
import antoni.kalorie.core.networking.FoodItemSubmissionDTO
import antoni.kalorie.core.networking.StorageDataProviderFake
import antoni.kalorie.core.utils.Constants
import antoni.kalorie.textkit.FoodNames
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.Instant

class ApproveSubmissionUseCaseTest {

    // MARK: - Properties

    private val localPhoto = FoodItemFormPhoto.Local(byteArrayOf(1, 2, 3))

    // MARK: - Tests

    @Test
    fun approve_whenNotAuthenticated_throwsAuthError() = runTest {
        val (sut, _, _, _) = makeSUT(userId = null)
        val submission = makeSubmission()

        try {
            sut(submission, submission.item, localPhoto)
            fail("Expected notAuthenticated error")
        } catch (_: AuthError.NotAuthenticated) {
        }
    }

    @Test
    fun approve_fillsEveryBlankNameWithTheEditedOriginalName() = runTest {
        val (sut, dataProvider, createFoodItem, _) = makeSUT()
        val submission = makeSubmission(nameLanguage = "sk", names = FoodNames(czech = "", slovak = "Snikers", english = ""))
        dataProvider.stubbedServerDocument = makeDTO(submission)
        val edited = submission.item.withNames(FoodNames(czech = "", slovak = "Snickers", english = " "))

        sut(submission, edited, localPhoto)

        val created = createFoodItem.receivedItem ?: error("no catalogue item was created")
        assertEquals("Snickers", created.skName)
        assertEquals("a name the maintainer left empty takes the original, with the typo fix applied", "Snickers", created.czName)
        assertEquals("Snickers", created.engName)
    }

    @Test
    fun approve_keepsNamesTheMaintainerFilledIn() = runTest {
        val (sut, dataProvider, createFoodItem, _) = makeSUT()
        val submission = makeSubmission(nameLanguage = "sk", names = FoodNames(czech = "", slovak = "Mlieko", english = ""))
        dataProvider.stubbedServerDocument = makeDTO(submission)
        val edited = submission.item.withNames(FoodNames(czech = "Mléko", slovak = "Mlieko", english = ""))

        sut(submission, edited, localPhoto)

        val created = createFoodItem.receivedItem ?: error("no catalogue item was created")
        assertEquals("Mléko", created.czName)
        assertEquals("Mlieko", created.skName)
        assertEquals("Mlieko", created.engName)
    }

    @Test
    fun approve_withValidSubmission_createsCatalogueItemThenDeletesSubmission() = runTest {
        val (sut, dataProvider, createFoodItem, _) = makeSUT()
        val submission = makeSubmission()
        dataProvider.stubbedServerDocument = makeDTO(submission)

        sut(submission, submission.item, localPhoto)

        assertEquals(submission.item.id, createFoodItem.receivedItem?.id)
        assertEquals(submission.id, dataProvider.deletedId)
        assertEquals(Constants.Firestore.FOOD_ITEM_SUBMISSIONS, dataProvider.deletedFromCollection)
    }

    @Test
    fun approve_whenBarcodeEnteredCatalogueAfterSubmissionWasFiled_refusesAndKeepsSubmission() = runTest {
        val (sut, dataProvider, createFoodItem, _) = makeSUT()
        val submission = makeSubmission()
        dataProvider.stubbedServerDocument = makeDTO(submission)
        createFoodItem.errorToThrow = CreateFoodItemError.ItemAlreadyExists

        try {
            sut(submission, submission.item, localPhoto)
            fail("Expected itemAlreadyExists error")
        } catch (_: CreateFoodItemError.ItemAlreadyExists) {
        }

        assertNull(dataProvider.deletedId)
    }

    @Test
    fun approve_whenSubmissionNoLongerExists_throwsAlreadyResolvedAndNeverCreates() = runTest {
        val (sut, dataProvider, createFoodItem, _) = makeSUT()
        val submission = makeSubmission()
        dataProvider.stubbedServerDocument = null

        try {
            sut(submission, submission.item, localPhoto)
            fail("Expected alreadyResolved error")
        } catch (_: ApproveSubmissionError.AlreadyResolved) {
        }

        assertNull(createFoodItem.receivedItem)
    }

    @Test
    fun approve_whenSubmissionWasResubmittedSinceReview_throwsChangedSinceReviewAndNeverCreates() = runTest {
        val (sut, dataProvider, createFoodItem, _) = makeSUT()
        val submission = makeSubmission()
        dataProvider.stubbedServerDocument = makeDTO(submission, submittedAt = submission.submittedAt.plusSeconds(60))

        try {
            sut(submission, submission.item, localPhoto)
            fail("Expected changedSinceReview error")
        } catch (_: ApproveSubmissionError.ChangedSinceReview) {
        }

        assertNull(createFoodItem.receivedItem)
    }

    @Test
    fun approve_whenSubmissionWasWrittenWithSubMillisecondPrecision_createsTheItemInsteadOfReportingAChange() = runTest {
        val (sut, dataProvider, createFoodItem, _) = makeSUT()
        val stored = makeDTO(makeSubmission()).copy(submittedAt = 1_758_800_000.123456)
        val submission = stored.asDomain()
        dataProvider.stubbedServerDocument = stored

        sut(submission, submission.item, localPhoto)

        assertEquals(submission.item.id, createFoodItem.receivedItem?.id)
    }

    @Test
    fun approve_whenSubmissionDeleteFailsAfterCreate_swallowsTheErrorSinceTheCatalogueWriteAlreadySucceeded() = runTest {
        val (sut, dataProvider, createFoodItem, _) = makeSUT()
        val submission = makeSubmission()
        dataProvider.stubbedServerDocument = makeDTO(submission)
        dataProvider.stubbedDeleteError = RuntimeException("delete failed")

        sut(submission, submission.item, localPhoto)

        assertEquals(submission.item.id, createFoodItem.receivedItem?.id)
    }

    @Test
    fun approve_withoutPhoto_throwsPhotoMissingAndCreatesNothing() = runTest {
        val (sut, dataProvider, createFoodItem, storage) = makeSUT()
        val submission = makeSubmission()
        dataProvider.stubbedServerDocument = makeDTO(submission)

        try {
            sut(submission, submission.item, FoodItemFormPhoto.None)
            fail("Expected photoMissing error")
        } catch (_: ApproveSubmissionError.PhotoMissing) {
        }

        assertNull(createFoodItem.receivedItem)
        assertTrue(storage.uploadedPaths.isEmpty())
    }

    @Test
    fun approve_copiesTheAuthorsPhotoIntoCatalogPhotosAndNeverPointsTheCatalogueAtTheSubmissionFile() = runTest {
        val (sut, dataProvider, createFoodItem, storage) = makeSUT()
        val authorFile = storage.uploadAsync(byteArrayOf(7, 7), "submissionPhotos/some-user/a.jpg", "image/jpeg")
        val submission = makeSubmission(photoUrl = authorFile)
        dataProvider.stubbedServerDocument = makeDTO(submission)

        sut(submission, submission.item, FoodItemFormPhoto.Remote(authorFile))

        val catalogueUrl = checkNotNull(createFoodItem.receivedItem?.photoUrl)
        assertTrue("the author can delete submissionPhotos files, so the catalogue must own its copy", catalogueUrl.contains("catalogPhotos"))
        assertNotEquals(authorFile, catalogueUrl)
        assertArrayEquals(byteArrayOf(7, 7), storage.files[catalogueUrl])
        assertNull("the submission's own file goes away with the submission", storage.files[authorFile])
    }

    @Test
    fun approve_withMaintainersReplacementPhoto_publishesItAndStillRemovesTheAuthorsFile() = runTest {
        val (sut, dataProvider, createFoodItem, storage) = makeSUT()
        val authorFile = storage.uploadAsync(byteArrayOf(7), "submissionPhotos/some-user/a.jpg", "image/jpeg")
        val submission = makeSubmission(photoUrl = authorFile)
        dataProvider.stubbedServerDocument = makeDTO(submission)

        sut(submission, submission.item, FoodItemFormPhoto.Local(byteArrayOf(5)))

        val catalogueUrl = checkNotNull(createFoodItem.receivedItem?.photoUrl)
        assertArrayEquals(byteArrayOf(5), storage.files[catalogueUrl])
        assertNull(storage.files[authorFile])
    }

    @Test
    fun approve_whenTheCatalogueWriteFails_deletesTheCopiedFileAndKeepsTheAuthorsOne() = runTest {
        val (sut, dataProvider, createFoodItem, storage) = makeSUT()
        val authorFile = storage.uploadAsync(byteArrayOf(7), "submissionPhotos/some-user/a.jpg", "image/jpeg")
        val submission = makeSubmission(photoUrl = authorFile)
        dataProvider.stubbedServerDocument = makeDTO(submission)
        createFoodItem.errorToThrow = CreateFoodItemError.ItemAlreadyExists

        try {
            sut(submission, submission.item, FoodItemFormPhoto.Remote(authorFile))
        } catch (_: CreateFoodItemError.ItemAlreadyExists) {
        }

        assertEquals(listOf(authorFile), storage.files.keys.toList())
    }

    @Test
    fun approve_whenTheSubmissionDeleteFails_keepsTheAuthorsFileForTheSubmissionThatSurvives() = runTest {
        val (sut, dataProvider, _, storage) = makeSUT()
        val authorFile = storage.uploadAsync(byteArrayOf(7), "submissionPhotos/some-user/a.jpg", "image/jpeg")
        val submission = makeSubmission(photoUrl = authorFile)
        dataProvider.stubbedServerDocument = makeDTO(submission)
        dataProvider.stubbedDeleteError = RuntimeException("delete failed")

        sut(submission, submission.item, FoodItemFormPhoto.Remote(authorFile))

        assertNotNull(storage.files[authorFile])
    }

    @Test
    fun approve_whenTheScreenIsLeftDuringTheCatalogueWrite_stillFinishesAndKeepsTheCataloguePhoto() = runTest {
        val (sut, dataProvider, createFoodItem, storage) = makeSUT()
        val submission = makeSubmission()
        dataProvider.stubbedServerDocument = makeDTO(submission)
        val write = CompletableDeferred<Unit>()
        createFoodItem.pendingWrite = write
        val approval = launch { sut(submission, submission.item, localPhoto) }
        runCurrent()

        approval.cancel()
        runCurrent()
        write.complete(Unit)
        approval.join()

        val catalogueUrl = checkNotNull(createFoodItem.receivedItem?.photoUrl)
        assertNotNull("the server finishes the write anyway, so its photo has to survive", storage.files[catalogueUrl])
        assertEquals(submission.id, dataProvider.deletedId)
    }

    // MARK: - Helpers

    private class Fixture(
        val dataProvider: FirestoreDataProviderFake,
        val createFoodItem: RecordingCreateFoodItemUseCase,
        val storage: StorageDataProviderFake,
        val sut: ApproveSubmissionUseCase,
    ) {
        operator fun component1() = sut
        operator fun component2() = dataProvider
        operator fun component3() = createFoodItem
        operator fun component4() = storage
    }

    private fun makeSUT(userId: String? = "maintainer-user"): Fixture {
        val dataProvider = FirestoreDataProviderFake()
        val createFoodItem = RecordingCreateFoodItemUseCase()
        val storage = StorageDataProviderFake()
        val sut = ApproveSubmissionUseCase(
            dataProvider = dataProvider,
            authProvider = AuthProviderFake(userId = userId),
            createFoodItem = createFoodItem,
            downloadFoodPhoto = DownloadFoodPhotoUseCase(storage),
            uploadFoodPhoto = UploadFoodPhotoUseCase(storage),
            deleteFoodPhoto = DeleteFoodPhotoUseCase(storage),
        )
        return Fixture(dataProvider, createFoodItem, storage, sut)
    }

    private fun makeSubmission(
        id: String = "sub-1",
        barcode: String = "12345678",
        photoUrl: String? = null,
        nameLanguage: String = "cs",
        names: FoodNames = FoodNames(czech = "Tvaroh", slovak = "", english = ""),
    ): FoodItemSubmissionDomain = FoodItemSubmissionDomain(
        id = id,
        barcode = barcode,
        submittedBy = "some-user",
        status = FoodItemSubmissionStatus.PENDING,
        submittedAt = Instant.now(),
        rejectReason = null,
        nameLanguage = nameLanguage,
        item = FoodItemDomain(
            id = barcode,
            kind = FoodItemKind.CATALOGUE,
            czName = names.czech,
            skName = names.slovak,
            engName = names.english,
            weight = 200.0,
            date = Instant.now(),
            energyKJ = 335.0,
            caloriesPerHundredGrams = 80.0,
            fat = 0.5,
            fatSaturated = 0.3,
            fatUnsaturatedFattyAcids = 0.2,
            carbohydrate = 4.0,
            carbohydratePureSugar = 3.0,
            fiber = 0.0,
            protein = 13.0,
            salt = 0.1,
            photoUrl = photoUrl,
        ),
    )

    private fun makeDTO(submission: FoodItemSubmissionDomain, submittedAt: Instant = submission.submittedAt): FoodItemSubmissionDTO = FoodItemSubmissionDTO(
        id = submission.id,
        barcode = submission.barcode,
        submittedBy = submission.submittedBy,
        status = submission.status,
        submittedAt = submittedAt,
        rejectReason = submission.rejectReason,
        nameLanguage = submission.nameLanguage,
        item = submission.item,
    )
}

private class RecordingCreateFoodItemUseCase : CreateFoodItemUseCaseProtocol {

    // MARK: - Properties

    var errorToThrow: Exception? = null
    var pendingWrite: CompletableDeferred<Unit>? = null
    var receivedItem: FoodItemDomain? = null

    // MARK: - Functions

    override suspend fun invoke(item: FoodItemDomain): FoodItemDomain {
        receivedItem = item
        pendingWrite?.await()
        errorToThrow?.let { throw it }
        return item
    }
}
