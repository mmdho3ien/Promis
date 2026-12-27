package app.promise.core.data.sync

import android.content.Context
import app.promise.core.data.auth.FirebaseAuthRepository
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cloud Firestore remote sync implementation strictly scoped to `/users/{userId}/{collection}/{docId}`
 * per [firestore.rules] and Spark free-tier limits (batched <= 450 ops per commit).
 */
@Singleton
class FirestoreSyncRemoteDataSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : CloudSyncRemoteDataSource {

    private val firestore: FirebaseFirestore? = resolveFirestore(context)

    override fun isAvailable(): Boolean = firestore != null

    override suspend fun pushDocuments(
        userId: String,
        documents: List<RemoteSyncDocument>,
    ) {
        val db = firestore ?: return
        if (documents.isEmpty()) return

        // Firestore writeBatch hard limit is 500; chunk conservatively at 450
        for (chunk in documents.chunked(MAX_BATCH_SIZE)) {
            val batch = db.batch()
            for (doc in chunk) {
                val ref = db.collection(SyncCollections.USERS_ROOT)
                    .document(userId)
                    .collection(doc.collectionName)
                    .document(doc.documentId)

                val payload = mapOf(
                    FIELD_PAYLOAD_JSON to doc.payloadJson,
                    FIELD_UPDATED_AT to doc.updatedAtEpochMs,
                    FIELD_IS_DELETED to doc.isDeleted,
                    FIELD_SCHEMA_VERSION to doc.schemaVersion,
                )
                batch.set(ref, payload, SetOptions.merge())
            }
            batch.commit().await()
        }
    }

    override suspend fun pullDocumentsSince(
        userId: String,
        collectionName: String,
        sinceEpochMs: Long,
    ): List<RemoteSyncDocument> {
        val db = firestore ?: return emptyList()
        val collectionRef = db.collection(SyncCollections.USERS_ROOT)
            .document(userId)
            .collection(collectionName)

        val snapshot = if (sinceEpochMs > 0L) {
            collectionRef
                .whereGreaterThan(FIELD_UPDATED_AT, sinceEpochMs)
                .get()
                .await()
        } else {
            collectionRef.get().await()
        }

        return snapshot.documents.mapNotNull { doc ->
            val payloadJson = doc.getString(FIELD_PAYLOAD_JSON) ?: return@mapNotNull null
            val updatedAt = doc.getLong(FIELD_UPDATED_AT) ?: 0L
            val isDeleted = doc.getBoolean(FIELD_IS_DELETED) ?: false
            val schemaVersion = (doc.getLong(FIELD_SCHEMA_VERSION) ?: 1L).toInt()
            RemoteSyncDocument(
                collectionName = collectionName,
                documentId = doc.id,
                payloadJson = payloadJson,
                updatedAtEpochMs = updatedAt,
                isDeleted = isDeleted,
                schemaVersion = schemaVersion,
            )
        }
    }

    companion object {
        private const val MAX_BATCH_SIZE = 450
        private const val FIELD_PAYLOAD_JSON = "payloadJson"
        private const val FIELD_UPDATED_AT = "updatedAtEpochMs"
        private const val FIELD_IS_DELETED = "isDeleted"
        private const val FIELD_SCHEMA_VERSION = "schemaVersion"

        private fun resolveFirestore(context: Context): FirebaseFirestore? {
            if (!FirebaseAuthRepository.isFirebaseConfigured(context)) return null
            return runCatching { FirebaseFirestore.getInstance() }.getOrNull()
        }
    }
}
