package antoni.kalorie.core.foodphoto

import java.io.File
import java.util.UUID

class PendingCameraCapture {
    // MARK: - Properties

    private var isInFlight = false

    // MARK: - Functions

    fun begin(directory: File): File {
        directory.listFiles()?.forEach { it.delete() }
        directory.mkdirs()
        isInFlight = true
        return File(directory, "${UUID.randomUUID()}.jpg")
    }

    fun finishCamera(isSaved: Boolean, path: String?, isRestored: Boolean = false): File? {
        val wasInFlight = finish()
        val isExpected = wasInFlight || isRestored
        val file = path?.let { File(it) } ?: return null
        if (isExpected && isSaved) return file
        file.delete()
        return null
    }

    fun beginLibrary() {
        isInFlight = true
    }

    fun finishLibrary(): Boolean = finish()

    fun requestPermission() {
        isInFlight = true
    }

    fun finishPermission(): Boolean = finish()

    private fun finish(): Boolean = isInFlight.also { isInFlight = false }
}
