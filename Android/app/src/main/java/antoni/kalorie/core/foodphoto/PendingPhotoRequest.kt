package antoni.kalorie.core.foodphoto

import kotlinx.serialization.Serializable

@Serializable
sealed interface PendingPhotoRequest {

    @Serializable
    data class Camera(val path: String) : PendingPhotoRequest

    @Serializable
    data class Library(val token: String) : PendingPhotoRequest
}

fun PendingPhotoRequest?.acceptsCameraResult(path: String?): Boolean = this is PendingPhotoRequest.Camera && path != null && path == this.path

fun PendingPhotoRequest?.acceptsLibraryResult(token: String?): Boolean = this is PendingPhotoRequest.Library && token != null && token == this.token
