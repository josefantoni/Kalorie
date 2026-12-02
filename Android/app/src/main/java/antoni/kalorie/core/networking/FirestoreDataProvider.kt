package antoni.kalorie.core.networking

import antoni.kalorie.core.utils.Constants
import antoni.kalorie.core.utils.Log
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializer

sealed class FirestoreDataProviderError : Exception() {
    data object Unreachable : FirestoreDataProviderError()
    data object NotFound : FirestoreDataProviderError()
}

interface FirestoreDataProviderProtocol {
    suspend fun <T> loadAsync(from: String, serializer: KSerializer<T>): List<T>
    suspend fun <T> loadAsync(id: String, from: String, serializer: KSerializer<T>): T?
    suspend fun <T> loadAsync(from: String, whereDocumentIdIn: List<String>, serializer: KSerializer<T>): List<T>
    suspend fun <T> loadAsync(
        from: String,
        field: String,
        isEqualTo: String,
        orderBy: String,
        descending: Boolean,
        serializer: KSerializer<T>,
    ): List<T>
    suspend fun <T> loadFromServerAsync(id: String, from: String, serializer: KSerializer<T>): T?
    suspend fun <T> loadFromServerAsync(from: String, serializer: KSerializer<T>): List<T>
    suspend fun <T> loadAsync(from: String, orderBy: String, descending: Boolean, limit: Int, serializer: KSerializer<T>): List<T>
    suspend fun <T> loadAsync(
        from: String,
        field: String,
        isGreaterThanOrEqualTo: Double,
        isLessThan: Double,
        serializer: KSerializer<T>,
    ): List<T>
    suspend fun <T> loadHasPrefixAsync(from: String, field: String, hasPrefix: String, limit: Int, serializer: KSerializer<T>): List<T>
    suspend fun <T> loadArrayContainsAsync(from: String, field: String, arrayContains: String, limit: Int, serializer: KSerializer<T>): List<T>
    suspend fun <T> loadLessThanOrEqualAsync(from: String, field: String, value: String, limit: Int, serializer: KSerializer<T>): List<T>
    suspend fun <T> loadGreaterThanAsync(from: String, field: String, value: String, limit: Int, serializer: KSerializer<T>): List<T>
    suspend fun <T> loadRangeAsync(from: String, field: String, lowerBound: String, upperBound: String, serializer: KSerializer<T>): List<T>
    suspend fun <T> setAsync(item: T, id: String, inCollection: String, serializer: KSerializer<T>)
    suspend fun <T> mergeAsync(item: T, id: String, inCollection: String, serializer: KSerializer<T>)
    suspend fun <T> updateAsync(item: T, id: String, inCollection: String, serializer: KSerializer<T>)
    suspend fun <T> batchSetAsync(items: List<Pair<T, String>>, inCollection: String, serializer: KSerializer<T>)
    suspend fun deleteAsync(id: String, from: String)
    suspend fun batchDeleteAsync(ids: List<String>, from: String)
    suspend fun loadDocumentIdsAsync(from: String): List<String>
    suspend fun loadDocumentIdsAsync(from: String, field: String, isEqualTo: String): List<String>
    suspend fun <T> incrementEntryAsync(
        item: T,
        entryId: String,
        lastLoggedAt: Double,
        documentId: String,
        inCollection: String,
        serializer: KSerializer<T>,
    )
    suspend fun deleteEntriesAsync(ids: List<String>, documentId: String, inCollection: String)
    suspend fun <T> setEntriesAsync(items: List<Pair<T, String>>, documentId: String, inCollection: String, serializer: KSerializer<T>)
    suspend fun countAsync(from: String): Int
    suspend fun countAsync(from: String, field: String, isEqualTo: String): Int
    fun newDocumentId(inCollection: String): String
    suspend fun <T> loadAsync(from: String, whereEqualTo: List<Pair<String, String>>, limit: Int, serializer: KSerializer<T>): List<T>
    suspend fun <T> loadAsync(
        from: String,
        whereEqualTo: List<Pair<String, String>>,
        isHidden: Boolean,
        orderBy: String,
        descending: Boolean,
        serializer: KSerializer<T>,
    ): List<T>
    suspend fun anonymiseAsync(id: String, ownerField: String, inCollection: String)
}

suspend inline fun <reified T> FirestoreDataProviderProtocol.loadAsync(from: String): List<T> = loadAsync(from, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.loadAsync(id: String, from: String): T? = loadAsync(id, from, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.loadAsync(
    from: String,
    orderBy: String,
    descending: Boolean,
    limit: Int,
): List<T> = loadAsync(from, orderBy, descending, limit, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.loadAsync(
    from: String,
    whereDocumentIdIn: List<String>,
): List<T> = loadAsync(from, whereDocumentIdIn, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.loadAsync(
    from: String,
    field: String,
    isEqualTo: String,
    orderBy: String,
    descending: Boolean,
): List<T> = loadAsync(from, field, isEqualTo, orderBy, descending, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.loadAsync(
    from: String,
    whereEqualTo: List<Pair<String, String>>,
    limit: Int,
): List<T> = loadAsync(from, whereEqualTo, limit, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.loadAsync(
    from: String,
    whereEqualTo: List<Pair<String, String>>,
    isHidden: Boolean,
    orderBy: String,
    descending: Boolean,
): List<T> = loadAsync(from, whereEqualTo, isHidden, orderBy, descending, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.loadFromServerAsync(id: String, from: String): T? = loadFromServerAsync(id, from, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.loadFromServerAsync(from: String): List<T> = loadFromServerAsync(from, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.loadAsync(
    from: String,
    field: String,
    isGreaterThanOrEqualTo: Double,
    isLessThan: Double,
): List<T> = loadAsync(from, field, isGreaterThanOrEqualTo, isLessThan, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.loadHasPrefixAsync(
    from: String,
    field: String,
    hasPrefix: String,
    limit: Int,
): List<T> = loadHasPrefixAsync(from, field, hasPrefix, limit, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.loadArrayContainsAsync(
    from: String,
    field: String,
    arrayContains: String,
    limit: Int,
): List<T> = loadArrayContainsAsync(from, field, arrayContains, limit, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.loadLessThanOrEqualAsync(
    from: String,
    field: String,
    value: String,
    limit: Int,
): List<T> = loadLessThanOrEqualAsync(from, field, value, limit, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.loadGreaterThanAsync(
    from: String,
    field: String,
    value: String,
    limit: Int,
): List<T> = loadGreaterThanAsync(from, field, value, limit, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.loadRangeAsync(
    from: String,
    field: String,
    lowerBound: String,
    upperBound: String,
): List<T> = loadRangeAsync(from, field, lowerBound, upperBound, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.setAsync(
    item: T,
    id: String,
    inCollection: String,
): Unit = setAsync(item, id, inCollection, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.mergeAsync(
    item: T,
    id: String,
    inCollection: String,
): Unit = mergeAsync(item, id, inCollection, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.updateAsync(
    item: T,
    id: String,
    inCollection: String,
): Unit = updateAsync(item, id, inCollection, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.batchSetAsync(
    items: List<Pair<T, String>>,
    inCollection: String,
): Unit = batchSetAsync(items, inCollection, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.setEntriesAsync(
    items: List<Pair<T, String>>,
    documentId: String,
    inCollection: String,
): Unit = setEntriesAsync(items, documentId, inCollection, serializer<T>())

suspend inline fun <reified T> FirestoreDataProviderProtocol.incrementEntryAsync(
    item: T,
    entryId: String,
    lastLoggedAt: Double,
    documentId: String,
    inCollection: String,
): Unit = incrementEntryAsync(item, entryId, lastLoggedAt, documentId, inCollection, serializer<T>())

internal suspend fun <R> performFirestoreCall(block: suspend () -> R): R = try {
    block()
} catch (error: CancellationException) {
    throw error
} catch (error: Exception) {
    Log.warning(error, Constants.LogCategory.FIRESTORE)
    val isUnavailable = error is FirebaseFirestoreException && error.code == FirebaseFirestoreException.Code.UNAVAILABLE
    if (isUnavailable) throw FirestoreDataProviderError.Unreachable
    throw error
}

class FirestoreDataProvider(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : FirestoreDataProviderProtocol {

    // MARK: - Functions

    override suspend fun <T> loadAsync(from: String, serializer: KSerializer<T>): List<T> = performFirestoreCall {
        val snapshot = firestore.collection(from).get().await()
        snapshot.documents.map { it.decoded(serializer) }
    }

    override suspend fun <T> loadAsync(id: String, from: String, serializer: KSerializer<T>): T? = performFirestoreCall {
        val snapshot = firestore.collection(from).document(id).get().await()
        snapshot.takeIf { it.data != null }?.decoded(serializer)
    }

    override suspend fun <T> loadAsync(from: String, whereDocumentIdIn: List<String>, serializer: KSerializer<T>): List<T> = performFirestoreCall {
        whereDocumentIdIn.chunked(Constants.Firestore.IN_QUERY_LIMIT).flatMap { chunk ->
            val snapshot = firestore.collection(from).whereIn(FieldPath.documentId(), chunk).get().await()
            snapshot.documents.map { it.decoded(serializer) }
        }
    }

    override suspend fun <T> loadAsync(
        from: String,
        field: String,
        isEqualTo: String,
        orderBy: String,
        descending: Boolean,
        serializer: KSerializer<T>,
    ): List<T> = performFirestoreCall {
        val direction = if (descending) Query.Direction.DESCENDING else Query.Direction.ASCENDING
        val snapshot = firestore.collection(from).whereEqualTo(field, isEqualTo).orderBy(orderBy, direction).get().await()
        snapshot.documents.map { it.decoded(serializer) }
    }

    override suspend fun <T> loadFromServerAsync(id: String, from: String, serializer: KSerializer<T>): T? = performFirestoreCall {
        val snapshot = firestore.collection(from).document(id).get(Source.SERVER).await()
        snapshot.takeIf { it.data != null }?.decoded(serializer)
    }

    override suspend fun <T> loadFromServerAsync(from: String, serializer: KSerializer<T>): List<T> = performFirestoreCall {
        val snapshot = firestore.collection(from).get(Source.SERVER).await()
        snapshot.documents.map { it.decoded(serializer) }
    }

    override suspend fun <T> loadAsync(from: String, orderBy: String, descending: Boolean, limit: Int, serializer: KSerializer<T>): List<T> = performFirestoreCall {
        val direction = if (descending) Query.Direction.DESCENDING else Query.Direction.ASCENDING
        val snapshot = firestore.collection(from).orderBy(orderBy, direction).limit(limit.toLong()).get().await()
        snapshot.documents.map { it.decoded(serializer) }
    }

    override suspend fun <T> loadAsync(
        from: String,
        field: String,
        isGreaterThanOrEqualTo: Double,
        isLessThan: Double,
        serializer: KSerializer<T>,
    ): List<T> = performFirestoreCall {
        val snapshot = firestore
            .collection(from)
            .whereGreaterThanOrEqualTo(field, isGreaterThanOrEqualTo)
            .whereLessThan(field, isLessThan)
            .get()
            .await()
        snapshot.documents.map { it.decoded(serializer) }
    }

    override suspend fun <T> loadLessThanOrEqualAsync(
        from: String,
        field: String,
        value: String,
        limit: Int,
        serializer: KSerializer<T>,
    ): List<T> = performFirestoreCall {
        val snapshot = firestore
            .collection(from)
            .whereLessThanOrEqualTo(field, value)
            .orderBy(field, Query.Direction.DESCENDING)
            .limit(limit.toLong())
            .get()
            .await()
        snapshot.documents.map { it.decoded(serializer) }
    }

    override suspend fun <T> loadGreaterThanAsync(
        from: String,
        field: String,
        value: String,
        limit: Int,
        serializer: KSerializer<T>,
    ): List<T> = performFirestoreCall {
        val snapshot = firestore
            .collection(from)
            .whereGreaterThan(field, value)
            .orderBy(field, Query.Direction.ASCENDING)
            .limit(limit.toLong())
            .get()
            .await()
        snapshot.documents.map { it.decoded(serializer) }
    }

    override suspend fun <T> loadRangeAsync(
        from: String,
        field: String,
        lowerBound: String,
        upperBound: String,
        serializer: KSerializer<T>,
    ): List<T> = performFirestoreCall {
        val snapshot = firestore
            .collection(from)
            .whereGreaterThanOrEqualTo(field, lowerBound)
            .whereLessThanOrEqualTo(field, upperBound)
            .orderBy(field, Query.Direction.DESCENDING)
            .get()
            .await()
        snapshot.documents.map { it.decoded(serializer) }
    }

    override suspend fun <T> loadHasPrefixAsync(
        from: String,
        field: String,
        hasPrefix: String,
        limit: Int,
        serializer: KSerializer<T>,
    ): List<T> = performFirestoreCall {
        val snapshot = firestore
            .collection(from)
            .whereGreaterThanOrEqualTo(field, hasPrefix)
            .whereLessThan(field, hasPrefix + PREFIX_UPPER_BOUND)
            .limit(limit.toLong())
            .get()
            .await()
        snapshot.documents.map { it.decoded(serializer) }
    }

    override suspend fun <T> loadArrayContainsAsync(
        from: String,
        field: String,
        arrayContains: String,
        limit: Int,
        serializer: KSerializer<T>,
    ): List<T> = performFirestoreCall {
        val snapshot = firestore
            .collection(from)
            .whereArrayContains(field, arrayContains)
            .limit(limit.toLong())
            .get()
            .await()
        snapshot.documents.map { it.decoded(serializer) }
    }

    override suspend fun <T> setAsync(item: T, id: String, inCollection: String, serializer: KSerializer<T>) {
        performFirestoreCall {
            firestore.collection(inCollection).document(id).set(FirestoreDataMapper.encode(item, serializer)).await()
        }
    }

    override suspend fun <T> mergeAsync(item: T, id: String, inCollection: String, serializer: KSerializer<T>) {
        performFirestoreCall {
            firestore.collection(inCollection).document(id).set(FirestoreDataMapper.encode(item, serializer), SetOptions.merge()).await()
        }
    }

    override suspend fun <T> updateAsync(item: T, id: String, inCollection: String, serializer: KSerializer<T>) {
        performFirestoreCall {
            val fields = FirestoreDataMapper.encode(item, serializer).entries.mapNotNull { (key, value) -> value?.let { key to it } }.toMap()
            try {
                firestore.collection(inCollection).document(id).update(fields).await()
            } catch (error: FirebaseFirestoreException) {
                if (error.code == FirebaseFirestoreException.Code.NOT_FOUND) throw FirestoreDataProviderError.NotFound
                throw error
            }
        }
    }

    override suspend fun <T> batchSetAsync(items: List<Pair<T, String>>, inCollection: String, serializer: KSerializer<T>) {
        performFirestoreCall {
            for (chunk in items.chunked(Constants.Firestore.BATCH_WRITE_LIMIT)) {
                val batch = firestore.batch()
                for ((item, id) in chunk) {
                    batch.set(firestore.collection(inCollection).document(id), FirestoreDataMapper.encode(item, serializer))
                }
                batch.commit().await()
            }
        }
    }

    override suspend fun deleteAsync(id: String, from: String) {
        performFirestoreCall {
            firestore.collection(from).document(id).delete().await()
        }
    }

    override suspend fun loadDocumentIdsAsync(from: String): List<String> = performFirestoreCall {
        firestore.collection(from).get().await().documents.map { it.id }
    }

    override suspend fun loadDocumentIdsAsync(from: String, field: String, isEqualTo: String): List<String> = performFirestoreCall {
        firestore.collection(from).whereEqualTo(field, isEqualTo).get().await().documents.map { it.id }
    }

    override suspend fun countAsync(from: String): Int = performFirestoreCall {
        firestore.collection(from).count().get(AggregateSource.SERVER).await().count.toInt()
    }

    override suspend fun countAsync(from: String, field: String, isEqualTo: String): Int = performFirestoreCall {
        firestore.collection(from).whereEqualTo(field, isEqualTo).count().get(AggregateSource.SERVER).await().count.toInt()
    }

    override fun newDocumentId(inCollection: String): String = firestore.collection(inCollection).document().id

    override suspend fun <T> loadAsync(
        from: String,
        whereEqualTo: List<Pair<String, String>>,
        limit: Int,
        serializer: KSerializer<T>,
    ): List<T> = performFirestoreCall {
        val query = whereEqualTo.fold(firestore.collection(from) as Query) { query, (field, value) -> query.whereEqualTo(field, value) }
        val snapshot = query.limit(limit.toLong()).get(Source.SERVER).await()
        snapshot.documents.map { it.decoded(serializer) }
    }

    override suspend fun <T> loadAsync(
        from: String,
        whereEqualTo: List<Pair<String, String>>,
        isHidden: Boolean,
        orderBy: String,
        descending: Boolean,
        serializer: KSerializer<T>,
    ): List<T> = performFirestoreCall {
        val direction = if (descending) Query.Direction.DESCENDING else Query.Direction.ASCENDING
        val query = whereEqualTo.fold(firestore.collection(from) as Query) { query, (field, value) -> query.whereEqualTo(field, value) }
        val snapshot = query
            .whereEqualTo(Constants.Firestore.Field.HIDDEN, isHidden)
            .orderBy(orderBy, direction)
            .get(Source.SERVER)
            .await()
        snapshot.documents.map { it.decoded(serializer) }
    }

    override suspend fun anonymiseAsync(id: String, ownerField: String, inCollection: String) {
        performFirestoreCall {
            firestore.collection(inCollection).document(id)
                .update(ownerField, FieldValue.delete(), Constants.Firestore.Field.AUTHOR_DELETED, true)
                .await()
        }
    }

    override suspend fun batchDeleteAsync(ids: List<String>, from: String) {
        performFirestoreCall {
            for (chunk in ids.chunked(Constants.Firestore.BATCH_WRITE_LIMIT)) {
                val batch = firestore.batch()
                for (id in chunk) {
                    batch.delete(firestore.collection(from).document(id))
                }
                batch.commit().await()
            }
        }
    }

    override suspend fun <T> incrementEntryAsync(
        item: T,
        entryId: String,
        lastLoggedAt: Double,
        documentId: String,
        inCollection: String,
        serializer: KSerializer<T>,
    ) {
        performFirestoreCall {
            val itemData = FirestoreDataMapper.encode(item, serializer)
            val document = firestore.collection(inCollection).document(documentId)
            try {
                document.update(
                    FieldPath.of(Constants.Firestore.FoodFrequency.ENTRIES, entryId, Constants.Firestore.FoodFrequency.ITEM),
                    itemData,
                    FieldPath.of(Constants.Firestore.FoodFrequency.ENTRIES, entryId, Constants.Firestore.FoodFrequency.LAST_LOGGED_AT),
                    lastLoggedAt,
                    FieldPath.of(Constants.Firestore.FoodFrequency.ENTRIES, entryId, Constants.Firestore.FoodFrequency.COUNT),
                    FieldValue.increment(1),
                ).await()
            } catch (error: FirebaseFirestoreException) {
                if (error.code != FirebaseFirestoreException.Code.NOT_FOUND) throw error
                document.set(
                    mapOf(Constants.Firestore.FoodFrequency.ENTRIES to mapOf(entryId to mapOf(Constants.Firestore.FoodFrequency.ITEM to itemData, Constants.Firestore.FoodFrequency.LAST_LOGGED_AT to lastLoggedAt, Constants.Firestore.FoodFrequency.COUNT to 1L))),
                    SetOptions.merge(),
                ).await()
            }
        }
    }

    override suspend fun deleteEntriesAsync(ids: List<String>, documentId: String, inCollection: String) {
        if (ids.isEmpty()) return
        performFirestoreCall {
            val rest = ids.drop(1).flatMap { listOf(FieldPath.of(Constants.Firestore.FoodFrequency.ENTRIES, it), FieldValue.delete()) }.toTypedArray()
            firestore.collection(inCollection).document(documentId)
                .update(FieldPath.of(Constants.Firestore.FoodFrequency.ENTRIES, ids.first()), FieldValue.delete(), *rest)
                .await()
        }
    }

    override suspend fun <T> setEntriesAsync(items: List<Pair<T, String>>, documentId: String, inCollection: String, serializer: KSerializer<T>) {
        if (items.isEmpty()) return
        performFirestoreCall {
            val entries = items.associate { (item, id) -> id to FirestoreDataMapper.encode(item, serializer) }
            val paths = items.map { (_, id) -> FieldPath.of(Constants.Firestore.FoodFrequency.ENTRIES, id) }
            firestore.collection(inCollection).document(documentId)
                .set(mapOf(Constants.Firestore.FoodFrequency.ENTRIES to entries), SetOptions.mergeFieldPaths(paths))
                .await()
        }
    }

    // MARK: - Private

    // A stored "id" field wins, so only documents without one (tickets) get the document id.
    private fun <T> DocumentSnapshot.decoded(serializer: KSerializer<T>): T = FirestoreDataMapper.decode(mapOf(Constants.Firestore.Field.ID to id) + data.orEmpty(), serializer)

    private companion object {
        const val PREFIX_UPPER_BOUND = "\uF8FF"
    }
}
