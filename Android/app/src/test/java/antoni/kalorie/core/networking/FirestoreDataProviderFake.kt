package antoni.kalorie.core.networking

import antoni.kalorie.core.utils.Constants
import kotlinx.serialization.KSerializer
import java.util.concurrent.ConcurrentHashMap

@Suppress("UNCHECKED_CAST")
class FirestoreDataProviderFake : FirestoreDataProviderProtocol {

    // MARK: - Properties

    var stubbedDocuments: List<Any> = emptyList()
    var stubbedDocumentIdsByCollection: Map<String, List<String>> = emptyMap()
    var stubbedDecodingError: Exception? = null
    var stubbedDocumentsByCollection: Map<String, List<Any>> = emptyMap()
    var batchSavedItemsByCollection: Map<String, List<Pair<Any?, String>>> = emptyMap()
    var deletedIdsByCollection: Map<String, List<String>> = emptyMap()
    var deletionCollectionOrder: List<String> = emptyList()
    val allDeletedIdsByCollection: Map<String, List<String>>
        get() = (deletedIdsByCollection.keys + batchDeletedIdsByCollection.keys)
            .associateWith { deletedIdsByCollection[it].orEmpty() + batchDeletedIdsByCollection[it].orEmpty() }
    var stubbedServerDocuments: List<Any> = emptyList()
    var stubbedRangeDocuments: (Double, Double) -> List<Any> = { _, _ -> emptyList() }
    var stubbedLessThanOrEqualDocuments: (String, Int) -> List<Any> = { _, _ -> emptyList() }
    var stubbedGreaterThanDocuments: (String, Int) -> List<Any> = { _, _ -> emptyList() }
    var stubbedRangeByKeyDocuments: (String, String) -> List<Any> = { _, _ -> emptyList() }
    val lessThanOrEqualQueries: MutableList<Triple<String, String, Int>> = java.util.Collections.synchronizedList(mutableListOf())
    val greaterThanQueries: MutableList<Triple<String, String, Int>> = java.util.Collections.synchronizedList(mutableListOf())
    val rangeQueries: MutableList<Triple<String, String, String>> = java.util.Collections.synchronizedList(mutableListOf())
    var stubbedByPrefixField: Map<String, List<Any>> = emptyMap()
    var stubbedByArrayContainsField: Map<String, List<Any>> = emptyMap()
    val arrayContainsValuesByField = ConcurrentHashMap<String, String>()
    val arrayContainsLimitsByField = ConcurrentHashMap<String, Int>()
    val queriedSearchFields: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf())
    var stubbedByDocumentIds: List<Any> = emptyList()
    var queriedDocumentIds: List<String> = emptyList()
    var stubbedDocument: Any? = null
    var stubbedServerDocument: Any? = null
    var stubbedServerDocumentSequence: List<Any?> = emptyList()
    var stubbedServerReadError: Exception? = null
    var serverReadsBeforeError = 0
    private var serverReadAttempts = 0
    var stubbedSetError: Exception? = null
    var stubbedDeleteError: Exception? = null
    var stubbedBatchError: Exception? = null
    var stubbedMergeError: Exception? = null
    var stubbedBatchDeleteError: Exception? = null
    var mergedCollection: String? = null
    var mergedId: String? = null
    var mergedItem: Any? = null
    val mergedFields = mutableListOf<Set<String>>()
    var stubbedUpdateError: Exception? = null
    var updatedItem: Any? = null
    var updatedId: String? = null
    var updatedCollection: String? = null
    var batchDeletedIdsByCollection: Map<String, List<String>> = emptyMap()
    private var serverReadCount = 0
    var stubbedByField: List<Any> = emptyList()
    var stubbedByFieldByCollection: Map<String, List<Any>> = emptyMap()
    var queriedField: String? = null
    var queriedValue: String? = null
    var queriedServerId: String? = null
    var queriedServerCollection: String? = null
    var stubbedDocumentByCollection: Map<String, Any?> = emptyMap()
    var stubbedDocumentByCollectionAndId: Map<Pair<String, String>, Any?> = emptyMap()
    var loadedIdCollections: List<String> = emptyList()
    var queriedCollection: String? = null
    var queriedOrderByField: String? = null
    var queriedDescending: Boolean? = null
    var queriedLimit: Int? = null
    var lastQueriedId: String? = null
    var lastQueriedCollection: String? = null
    var stubbedError: Exception? = null
    var batchSavedCollection: String? = null
    var batchSavedCount = 0
    var batchSavedItems: List<Pair<Any?, String>> = emptyList()
    var setSavedCollection: String? = null
    var setSavedId: String? = null
    var setSavedItem: Any? = null
    val setSavedPairs: MutableList<Pair<String, String>> = java.util.Collections.synchronizedList(mutableListOf())
    val loadedCollections: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf())
    var deletedFromCollection: String? = null
    var deletedId: String? = null
    var stubbedIncrementError: Exception? = null
    var stubbedDeleteEntriesError: Exception? = null
    var incrementedItem: Any? = null
    var incrementedEntryId: String? = null
    var incrementedLastLoggedAt: Double? = null
    var incrementedDocumentId: String? = null
    var incrementedCollection: String? = null
    var deletedEntryIds: List<String> = emptyList()
    var setEntriesSavedItems: List<Pair<Any?, String>> = emptyList()
    var setEntriesCollection: String? = null
    var setEntriesDocumentId: String? = null
    var stubbedCountsByCollection: Map<String, Int> = emptyMap()
    var stubbedResolvedCountsByCollection: Map<String, Int> = emptyMap()
    var stubbedCountError: Exception? = null
    var stubbedNewDocumentIds: List<String> = emptyList()
    private var generatedDocumentIdCount = 0
    val newDocumentIdCollections: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf())
    val equalityQueries: MutableList<EqualityQuery> = java.util.Collections.synchronizedList(mutableListOf())
    val anonymisedTickets: MutableList<Triple<String, String, String>> = java.util.Collections.synchronizedList(mutableListOf())
    var stubbedAnonymiseError: Exception? = null
    var onBatchSet: suspend () -> Unit = {}

    data class EqualityQuery(
        val from: String,
        val filters: List<Pair<String, String>>,
        val isHidden: Boolean?,
        val orderBy: String?,
        val descending: Boolean?,
        val limit: Int?,
    )

    // MARK: - Functions

    override fun newDocumentId(inCollection: String): String {
        newDocumentIdCollections.add(inCollection)
        return stubbedNewDocumentIds.getOrNull(newDocumentIdCollections.size - 1) ?: "generated-id-${generatedDocumentIdCount++}"
    }

    override suspend fun <T> loadAsync(from: String, whereEqualTo: List<Pair<String, String>>, limit: Int, serializer: KSerializer<T>): List<T> {
        stubbedError?.let { throw it }
        equalityQueries.add(EqualityQuery(from, whereEqualTo, null, null, null, limit))
        return (stubbedByFieldByCollection[from] ?: stubbedByField) as List<T>
    }

    override suspend fun <T> loadAsync(
        from: String,
        whereEqualTo: List<Pair<String, String>>,
        isHidden: Boolean,
        orderBy: String,
        descending: Boolean,
        serializer: KSerializer<T>,
    ): List<T> {
        stubbedError?.let { throw it }
        equalityQueries.add(EqualityQuery(from, whereEqualTo, isHidden, orderBy, descending, null))
        return (stubbedByFieldByCollection[from] ?: stubbedByField) as List<T>
    }

    override suspend fun anonymiseAsync(id: String, ownerField: String, inCollection: String) {
        stubbedAnonymiseError?.let { throw it }
        anonymisedTickets.add(Triple(id, ownerField, inCollection))
    }

    override suspend fun loadDocumentIdsAsync(from: String): List<String> {
        stubbedError?.let { throw it }
        loadedCollections.add(from)
        return stubbedDocumentIdsByCollection[from].orEmpty()
    }

    override suspend fun loadDocumentIdsAsync(from: String, field: String, isEqualTo: String): List<String> {
        stubbedError?.let { throw it }
        loadedCollections.add(from)
        queriedCollection = from
        queriedField = field
        queriedValue = isEqualTo
        return stubbedDocumentIdsByCollection[from].orEmpty()
    }

    override suspend fun <T> loadAsync(from: String, serializer: KSerializer<T>): List<T> {
        stubbedError?.let { throw it }
        stubbedDecodingError?.let { throw it }
        loadedCollections.add(from)
        return (stubbedDocumentsByCollection[from] ?: stubbedDocuments) as List<T>
    }

    override suspend fun <T> loadAsync(id: String, from: String, serializer: KSerializer<T>): T? {
        stubbedError?.let { throw it }
        lastQueriedId = id
        lastQueriedCollection = from
        loadedIdCollections = loadedIdCollections + from
        if (stubbedDocumentByCollectionAndId.containsKey(from to id)) return stubbedDocumentByCollectionAndId[from to id] as T?
        return (if (stubbedDocumentByCollection.containsKey(from)) stubbedDocumentByCollection[from] else stubbedDocument) as T?
    }

    override suspend fun <T> loadAsync(from: String, orderBy: String, descending: Boolean, limit: Int, serializer: KSerializer<T>): List<T> {
        stubbedError?.let { throw it }
        queriedCollection = from
        queriedOrderByField = orderBy
        queriedDescending = descending
        queriedLimit = limit
        return stubbedDocuments as List<T>
    }

    override suspend fun <T> loadAsync(from: String, whereDocumentIdIn: List<String>, serializer: KSerializer<T>): List<T> {
        stubbedError?.let { throw it }
        queriedCollection = from
        queriedDocumentIds = whereDocumentIdIn
        return stubbedByDocumentIds as List<T>
    }

    override suspend fun <T> loadAsync(
        from: String,
        field: String,
        isEqualTo: String,
        orderBy: String,
        descending: Boolean,
        serializer: KSerializer<T>,
    ): List<T> {
        stubbedError?.let { throw it }
        stubbedDecodingError?.let { throw it }
        queriedCollection = from
        queriedField = field
        queriedValue = isEqualTo
        queriedOrderByField = orderBy
        queriedDescending = descending
        return (stubbedByFieldByCollection[from] ?: stubbedByField) as List<T>
    }

    override suspend fun <T> loadFromServerAsync(id: String, from: String, serializer: KSerializer<T>): T? {
        stubbedError?.let { throw it }
        stubbedServerReadError?.let { if (serverReadAttempts++ >= serverReadsBeforeError) throw it }
        queriedServerId = id
        queriedServerCollection = from
        if (stubbedServerDocumentSequence.isNotEmpty()) {
            return stubbedServerDocumentSequence[minOf(serverReadCount++, stubbedServerDocumentSequence.lastIndex)] as T?
        }
        return stubbedServerDocument as T?
    }

    override suspend fun <T> loadFromServerAsync(from: String, serializer: KSerializer<T>): List<T> {
        stubbedError?.let { throw it }
        return stubbedServerDocuments as List<T>
    }

    override suspend fun <T> loadAsync(
        from: String,
        field: String,
        isGreaterThanOrEqualTo: Double,
        isLessThan: Double,
        serializer: KSerializer<T>,
    ): List<T> = stubbedRangeDocuments(isGreaterThanOrEqualTo, isLessThan) as List<T>

    override suspend fun <T> loadLessThanOrEqualAsync(
        from: String,
        field: String,
        value: String,
        limit: Int,
        serializer: KSerializer<T>,
    ): List<T> {
        stubbedError?.let { throw it }
        lessThanOrEqualQueries.add(Triple(from, value, limit))
        return stubbedLessThanOrEqualDocuments(value, limit) as List<T>
    }

    override suspend fun <T> loadGreaterThanAsync(
        from: String,
        field: String,
        value: String,
        limit: Int,
        serializer: KSerializer<T>,
    ): List<T> {
        stubbedError?.let { throw it }
        greaterThanQueries.add(Triple(from, value, limit))
        return stubbedGreaterThanDocuments(value, limit) as List<T>
    }

    override suspend fun <T> loadRangeAsync(
        from: String,
        field: String,
        lowerBound: String,
        upperBound: String,
        serializer: KSerializer<T>,
    ): List<T> {
        stubbedError?.let { throw it }
        rangeQueries.add(Triple(from, lowerBound, upperBound))
        return stubbedRangeByKeyDocuments(lowerBound, upperBound) as List<T>
    }

    override suspend fun <T> loadHasPrefixAsync(
        from: String,
        field: String,
        hasPrefix: String,
        limit: Int,
        serializer: KSerializer<T>,
    ): List<T> {
        queriedSearchFields.add(field)
        return stubbedByPrefixField[field].orEmpty() as List<T>
    }

    override suspend fun <T> loadArrayContainsAsync(
        from: String,
        field: String,
        arrayContains: String,
        limit: Int,
        serializer: KSerializer<T>,
    ): List<T> {
        arrayContainsValuesByField[field] = arrayContains
        arrayContainsLimitsByField[field] = limit
        queriedSearchFields.add(field)
        return stubbedByArrayContainsField[field].orEmpty() as List<T>
    }

    override suspend fun <T> setAsync(item: T, id: String, inCollection: String, serializer: KSerializer<T>) {
        stubbedSetError?.let { throw it }
        setSavedItem = item
        setSavedId = id
        setSavedCollection = inCollection
        setSavedPairs.add(inCollection to id)
    }

    override suspend fun <T> mergeAsync(item: T, id: String, inCollection: String, serializer: KSerializer<T>) {
        stubbedMergeError?.let { throw it }
        mergedItem = item
        mergedFields.add(FirestoreDataMapper.encode(item, serializer).keys)
        mergedId = id
        mergedCollection = inCollection
    }

    override suspend fun <T> updateAsync(item: T, id: String, inCollection: String, serializer: KSerializer<T>) {
        stubbedUpdateError?.let { throw it }
        updatedItem = item
        updatedId = id
        updatedCollection = inCollection
    }

    override suspend fun <T> batchSetAsync(items: List<Pair<T, String>>, inCollection: String, serializer: KSerializer<T>) {
        stubbedBatchError?.let { throw it }
        batchSavedItems = items
        batchSavedItemsByCollection = batchSavedItemsByCollection + (inCollection to items)
        batchSavedCollection = inCollection
        batchSavedCount = items.size
        onBatchSet()
    }

    override suspend fun deleteAsync(id: String, from: String) {
        stubbedDeleteError?.let { throw it }
        deletedId = id
        deletedFromCollection = from
        deletedIdsByCollection = deletedIdsByCollection + (from to (deletedIdsByCollection[from].orEmpty() + id))
        deletionCollectionOrder = deletionCollectionOrder + from
    }

    override suspend fun batchDeleteAsync(ids: List<String>, from: String) {
        stubbedBatchDeleteError?.let { throw it }
        batchDeletedIdsByCollection = batchDeletedIdsByCollection + (from to (batchDeletedIdsByCollection[from].orEmpty() + ids))
        if (ids.isNotEmpty()) deletionCollectionOrder = deletionCollectionOrder + from
    }

    override suspend fun <T> incrementEntryAsync(
        item: T,
        entryId: String,
        lastLoggedAt: Double,
        documentId: String,
        inCollection: String,
        serializer: KSerializer<T>,
    ) {
        stubbedIncrementError?.let { throw it }
        incrementedItem = item
        incrementedEntryId = entryId
        incrementedLastLoggedAt = lastLoggedAt
        incrementedDocumentId = documentId
        incrementedCollection = inCollection
    }

    override suspend fun deleteEntriesAsync(ids: List<String>, documentId: String, inCollection: String) {
        stubbedDeleteEntriesError?.let { throw it }
        deletedEntryIds = ids
    }

    override suspend fun <T> setEntriesAsync(items: List<Pair<T, String>>, documentId: String, inCollection: String, serializer: KSerializer<T>) {
        setEntriesSavedItems = setEntriesSavedItems + items
        setEntriesCollection = inCollection
        setEntriesDocumentId = documentId
    }

    override suspend fun countAsync(from: String): Int {
        stubbedCountError?.let { throw it }
        return (stubbedCountsByCollection[from] ?: 0) + (stubbedResolvedCountsByCollection[from] ?: 0)
    }

    override suspend fun countAsync(from: String, field: String, isEqualTo: String): Int {
        stubbedCountError?.let { throw it }
        if (field != Constants.Firestore.Field.STATUS) return 0
        val counts = if (isEqualTo == Constants.Firestore.PENDING_STATUS) stubbedCountsByCollection else stubbedResolvedCountsByCollection
        return counts[from] ?: 0
    }
}
