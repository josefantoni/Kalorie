package antoni.kalorie.features.addfoodsheet

import androidx.lifecycle.SavedStateHandle
import antoni.kalorie.components.FoodItemFormField
import antoni.kalorie.components.FoodPortionDraft
import antoni.kalorie.core.foodphoto.PendingPhotoRequest
import antoni.kalorie.core.models.FoodItemFormPhoto
import antoni.kalorie.core.models.FoodMeasure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AddFoodDraftStoreTest {

    // MARK: - Properties

    @get:Rule
    val folder = TemporaryFolder()

    // MARK: - Tests

    @Test
    fun savedDraft_isReadBackByAStoreOnTheSameSavedState_afterTheViewModelIsRecreated() {
        val handle = SavedStateHandle()
        val draft = makeDraft(pendingPhotoRequest = PendingPhotoRequest.Library(token = "token-1"))

        SavedStateAddFoodDraftStore(handle, photoDirectory = null).save(draft)

        assertEquals(draft, SavedStateAddFoodDraftStore(handle, photoDirectory = null).load())
    }

    @Test
    fun formSnapshot_keepsEveryTypedValueExceptThePhotoBytes() {
        val input = FoodItemFormInput(
            czName = "Tvaroh",
            weightOfProduct = 250.0,
            fatSaturated = null,
            fiber = 1.5,
            measure = FoodMeasure.MILLILITRES,
            alcoholByVolume = 4.5,
            portions = listOf(FoodPortionDraft(name = "lžíce", gramsText = "20"), FoodPortionDraft(name = "", gramsText = "")),
            photo = FoodItemFormPhoto.Local(byteArrayOf(1, 2, 3)),
        )

        val restored = FoodFormDraft.from(input).toInput(photo = FoodItemFormPhoto.None)

        assertEquals("Tvaroh", restored.czName)
        assertEquals(250.0, restored.weightOfProduct, 0.0)
        assertNull(restored.fatSaturated)
        assertEquals(1.5, restored.fiber ?: -1.0, 0.0)
        assertEquals(FoodMeasure.MILLILITRES, restored.measure)
        assertEquals(4.5, restored.alcoholByVolume ?: -1.0, 0.0)
        assertEquals(listOf("lžíce", ""), restored.portions.map { it.name })
        assertEquals(listOf("20", ""), restored.portions.map { it.gramsText })
        assertEquals(FoodItemFormPhoto.None, restored.photo)
    }

    @Test
    fun clear_removesTheDraftAndEveryPhotoFileInItsFolder() {
        val photos = folder.newFolder("foodFormDraft")
        val store = SavedStateAddFoodDraftStore(SavedStateHandle(), photoDirectory = photos)
        store.save(makeDraft())
        val path = checkNotNull(store.writePhoto(byteArrayOf(9), replacing = null))

        store.clear()

        assertNull(store.load())
        assertFalse("a dismissed form must not leave its photo in storage", java.io.File(path).exists())
    }

    @Test
    fun writePhoto_replacingAnEarlierPhoto_deletesTheEarlierFile() {
        val photos = folder.newFolder("foodFormDraft")
        val store = SavedStateAddFoodDraftStore(SavedStateHandle(), photoDirectory = photos)
        val first = checkNotNull(store.writePhoto(byteArrayOf(1), replacing = null))

        val second = checkNotNull(store.writePhoto(byteArrayOf(2), replacing = first))

        assertFalse(java.io.File(first).exists())
        assertTrue(store.readPhoto(second)?.contentEquals(byteArrayOf(2)) == true)
    }

    @Test
    fun load_treatsAnUnreadableDraftAsNoDraft_soAnOlderFormatCannotBlockTheSheet() {
        val handle = SavedStateHandle()
        handle["addFoodDraft"] = "{not json"

        assertNull(SavedStateAddFoodDraftStore(handle, photoDirectory = null).load())
    }

    // MARK: - Functions

    private fun makeDraft(pendingPhotoRequest: PendingPhotoRequest? = null) = AddFoodDraft(
        mode = AddFoodSheetMode.NEW_ITEM,
        isReviewPushed = true,
        recognizedFields = setOf(FoodItemFormField.NAME),
        rejectionReasonBeingEdited = "Wrong calories",
        editingSubmissionId = "sub-1",
        previousPhotoUrl = "https://storage.fake/old.jpg",
        form = FoodFormDraft.from(FoodItemFormInput(czName = "Tvaroh", portions = listOf(FoodPortionDraft(name = "lžíce", gramsText = "20")))),
        photo = DraftPhoto.Remote("https://storage.fake/old.jpg"),
        pendingPhotoRequest = pendingPhotoRequest,
    )
}
