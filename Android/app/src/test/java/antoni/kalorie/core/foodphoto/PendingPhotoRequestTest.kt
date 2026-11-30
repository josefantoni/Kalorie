package antoni.kalorie.core.foodphoto

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingPhotoRequestTest {

    // MARK: - Tests

    @Test
    fun acceptsCameraResult_onlyForThePathTheDraftRequested() {
        val request: PendingPhotoRequest? = PendingPhotoRequest.Camera("/cache/photos/a.jpg")

        assertTrue(request.acceptsCameraResult("/cache/photos/a.jpg"))
        assertFalse("another capture must not fill this form", request.acceptsCameraResult("/cache/photos/b.jpg"))
    }

    @Test
    fun acceptsCameraResult_neverForAnEmptyRequestOrAMissingPath() {
        val none: PendingPhotoRequest? = null

        assertFalse(none.acceptsCameraResult("/cache/photos/a.jpg"))
        assertFalse(PendingPhotoRequest.Camera("/cache/photos/a.jpg").acceptsCameraResult(null))
    }

    @Test
    fun acceptsCameraResult_neverForALibraryRequest() {
        val request: PendingPhotoRequest? = PendingPhotoRequest.Library("token-1")

        assertFalse(request.acceptsCameraResult("token-1"))
    }

    @Test
    fun acceptsLibraryResult_onlyForTheTokenTheDraftHolds() {
        val request: PendingPhotoRequest? = PendingPhotoRequest.Library("token-1")

        assertTrue(request.acceptsLibraryResult("token-1"))
        assertFalse("a picker opened by another photo source has another token", request.acceptsLibraryResult("token-2"))
    }

    @Test
    fun acceptsLibraryResult_neverWithoutARequestOrWithoutAToken() {
        val none: PendingPhotoRequest? = null

        assertFalse(none.acceptsLibraryResult("token-1"))
        assertFalse(PendingPhotoRequest.Library("token-1").acceptsLibraryResult(null))
    }
}
