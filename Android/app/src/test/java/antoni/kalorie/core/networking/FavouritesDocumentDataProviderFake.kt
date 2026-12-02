package antoni.kalorie.core.networking

import antoni.kalorie.core.utils.Constants
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

private val json = Json { explicitNulls = false }

fun makeFavouritesDocument(entries: Collection<FavouriteFoodDTO>): FavouritesDocumentDTO = FavouritesDocumentDTO(entries = entries.associate { it.id to json.encodeToJsonElement(FavouriteFoodDTO.serializer(), it) })

@Suppress("UNCHECKED_CAST")
class FavouritesDocumentDataProviderFake(
    entries: List<FavouriteFoodDTO>? = null,
    private val catalogue: FoodItemDTO? = null,
    private val base: FirestoreDataProviderFake = FirestoreDataProviderFake(),
) : FirestoreDataProviderProtocol by base {

    // MARK: - Properties

    private var entries: Map<String, FavouriteFoodDTO>? = entries?.associateBy { it.id }
    val loadedCollections: MutableList<String> = mutableListOf()
    var writtenCollection: String? = null
    var writtenDocumentId: String? = null
    val writtenEntries: MutableList<FavouriteFoodDTO> = mutableListOf()
    val deletedEntryIds: MutableList<String> = mutableListOf()

    // MARK: - Functions

    override suspend fun <T> loadAsync(id: String, from: String, serializer: KSerializer<T>): T? {
        loadedCollections.add(from)
        if (from == Constants.Firestore.FOOD_ITEMS) return catalogue as T?
        val stored = entries
        if (id != Constants.Firestore.FAVOURITES_DOCUMENT_ID || stored == null) return null
        return makeFavouritesDocument(stored.values) as T
    }

    override suspend fun <T> setEntriesAsync(items: List<Pair<T, String>>, documentId: String, inCollection: String, serializer: KSerializer<T>) {
        writtenCollection = inCollection
        writtenDocumentId = documentId
        for ((item, id) in items) {
            val entry = item as? FavouriteFoodDTO ?: continue
            writtenEntries.add(entry)
            entries = entries.orEmpty() + (id to entry)
        }
    }

    override suspend fun deleteEntriesAsync(ids: List<String>, documentId: String, inCollection: String) {
        writtenCollection = inCollection
        writtenDocumentId = documentId
        deletedEntryIds.addAll(ids)
        entries = entries?.minus(ids.toSet())
    }
}
