package antoni.kalorie.features.addfoodsheet

import androidx.lifecycle.SavedStateHandle
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.util.UUID

private const val DRAFT_KEY = "addFoodDraft"
private val draftJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

interface AddFoodDraftStore {
    fun load(): AddFoodDraft?
    fun save(draft: AddFoodDraft)
    fun clear()
    fun forgetDraft()
    fun writePhoto(data: ByteArray, replacing: String?): String?
    fun readPhoto(path: String): ByteArray?
    fun deletePhoto(path: String)
}

class SavedStateAddFoodDraftStore(
    private val savedStateHandle: SavedStateHandle,
    private val photoDirectory: File?,
) : AddFoodDraftStore {

    // MARK: - Functions

    override fun load(): AddFoodDraft? {
        val encoded = savedStateHandle.get<String>(DRAFT_KEY) ?: return null
        return try {
            draftJson.decodeFromString(AddFoodDraft.serializer(), encoded)
        } catch (error: IllegalArgumentException) {
            null
        }
    }

    override fun save(draft: AddFoodDraft) {
        savedStateHandle[DRAFT_KEY] = draftJson.encodeToString(AddFoodDraft.serializer(), draft)
    }

    override fun forgetDraft() {
        savedStateHandle.remove<String>(DRAFT_KEY)
    }

    override fun clear() {
        forgetDraft()
        photoDirectory?.listFiles()?.forEach { it.delete() }
    }

    override fun writePhoto(data: ByteArray, replacing: String?): String? {
        val directory = photoDirectory ?: return null
        replacing?.let { deletePhoto(it) }
        directory.mkdirs()
        val file = File(directory, "${UUID.randomUUID()}.jpg")
        try {
            file.writeBytes(data)
        } catch (error: IOException) {
            file.delete()
            throw error
        }
        return file.absolutePath
    }

    override fun readPhoto(path: String): ByteArray? = File(path).takeIf { it.isFile }?.readBytes()

    override fun deletePhoto(path: String) {
        File(path).delete()
    }
}
