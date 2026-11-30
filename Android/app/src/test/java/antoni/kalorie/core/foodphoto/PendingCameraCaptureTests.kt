package antoni.kalorie.core.foodphoto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PendingCameraCaptureTests {
    // MARK: - Properties

    @get:Rule
    val folder = TemporaryFolder()

    // MARK: - Tests

    @Test
    fun finishCamera_whenThisInstanceDidNotBegin_discardsResultAndDeletesFile() {
        val orphan = folder.newFile("orphan.jpg")

        val result = PendingCameraCapture().finishCamera(isSaved = true, path = orphan.absolutePath)

        assertNull(result)
        assertFalse(orphan.exists())
    }

    @Test
    fun begin_deletesOrphanedCaptures() {
        val directory = folder.newFolder("photos")
        val orphan = directory.resolve("orphan.jpg").apply { createNewFile() }

        val file = PendingCameraCapture().begin(directory)

        assertFalse(orphan.exists())
        assertEquals(directory, file.parentFile)
        assertNotEquals(orphan.name, file.name)
    }

    @Test
    fun finishLibrary_whenThisInstanceDidNotBegin_isFalse() {
        assertFalse(PendingCameraCapture().finishLibrary())
    }

    @Test
    fun finishPermission_whenNotRequested_isFalse() {
        assertFalse(PendingCameraCapture().finishPermission())
    }

    @Test
    fun finishCamera_afterBegin_returnsFile() {
        val sut = PendingCameraCapture()
        val file = sut.begin(folder.root.resolve("photos")).apply { createNewFile() }

        val result = sut.finishCamera(isSaved = true, path = file.absolutePath)

        assertEquals(file.absoluteFile, result)
    }

    @Test
    fun finishCamera_whenNotSaved_deletesFile() {
        val sut = PendingCameraCapture()
        val file = sut.begin(folder.root.resolve("photos")).apply { createNewFile() }

        val result = sut.finishCamera(isSaved = false, path = file.absolutePath)

        assertNull(result)
        assertFalse(file.exists())
    }

    @Test
    fun finishCamera_calledTwice_secondIsDiscarded() {
        val sut = PendingCameraCapture()
        val file = sut.begin(folder.root.resolve("photos")).apply { createNewFile() }
        sut.finishCamera(isSaved = true, path = file.absolutePath)

        val result = sut.finishCamera(isSaved = true, path = file.absolutePath)

        assertNull(result)
    }

    @Test
    fun finishCamera_whenTheRestoredDraftRequestedThisPath_acceptsTheResultAfterProcessDeath() {
        val photo = folder.newFile("requested.jpg")

        val result = PendingCameraCapture().finishCamera(isSaved = true, path = photo.absolutePath, isRestored = true)

        assertEquals(photo.absolutePath, result?.absolutePath)
    }

    @Test
    fun finishCamera_whenNoRestoredRequestMatches_discardsEvenIfTheFileWasSaved() {
        val photo = folder.newFile("unrequested.jpg")

        val result = PendingCameraCapture().finishCamera(isSaved = true, path = photo.absolutePath, isRestored = false)

        assertNull(result)
        assertFalse(photo.exists())
    }
}
