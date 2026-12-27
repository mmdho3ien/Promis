package app.promise.core.data.sync

sealed interface SyncStatus {
    data object LocalOnly : SyncStatus
    data object Syncing : SyncStatus
    data class Idle(val lastSyncEpochMs: Long) : SyncStatus
    data class OfflinePending(val pendingCount: Int, val lastSyncEpochMs: Long) : SyncStatus
    data class Error(val message: String, val pendingCount: Int) : SyncStatus
}

data class RemoteSyncDocument(
    val collectionName: String,
    val documentId: String,
    val payloadJson: String,
    val updatedAtEpochMs: Long,
    val isDeleted: Boolean = false,
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

sealed interface SyncRunOutcome {
    data class Success(val pushedCount: Int, val pulledCount: Int, val syncedAtEpochMs: Long) : SyncRunOutcome
    data object SkippedLocalOnly : SyncRunOutcome
    data class TransientFailure(val message: String) : SyncRunOutcome
}

interface CloudSyncRemoteDataSource {
    fun isAvailable(): Boolean

    suspend fun pushDocuments(
        userId: String,
        documents: List<RemoteSyncDocument>,
    )

    suspend fun pullDocumentsSince(
        userId: String,
        collectionName: String,
        sinceEpochMs: Long,
    ): List<RemoteSyncDocument>
}

interface SyncScheduler {
    fun requestImmediateSync()
    fun schedulePeriodicSync()
    fun cancelAllSync()
}
