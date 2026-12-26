package com.vknxworks.jellyctrl.data.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.vknxworks.jellyctrl.data.api.BaseItemDto
import com.vknxworks.jellyctrl.data.api.UserItemData
import com.vknxworks.jellyctrl.data.realtime.sameId
import com.vknxworks.jellyctrl.data.api.JellyfinJson
import com.vknxworks.jellyctrl.data.api.PlainJson
import com.vknxworks.jellyctrl.data.crypto.DataKeyStore
import com.vknxworks.jellyctrl.data.crypto.Kept
import com.vknxworks.jellyctrl.data.crypto.KeptFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import com.vknxworks.jellyctrl.R
import com.vknxworks.jellyctrl.str

enum class DownloadStatus { QUEUED, RUNNING, DONE, FAILED, PAUSED }

@Serializable
data class DownloadEntry(
    val itemId: String,
    val accountKey: String,
    val name: String,
    val type: String?,
    val seriesName: String? = null,
    val itemJson: String,
    val fileName: String,
    val posterFile: String? = null,
    val totalBytes: Long = 0,
    val downloadedBytes: Long = 0,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val error: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    /** Bits per second the server converted it to; 0 = the original file. */
    val bitrate: Long = 0,
    /** Subtitles saved next to it, for offline playback. */
    val subtitles: List<DownloadedSub> = emptyList(),
    /** Where watching it on this phone last stopped, once the server knew; what it doesn't know yet waits in [OfflineProgressStore]. */
    val lastPlace: PendingProgress? = null,
) {
    val converted: Boolean get() = bitrate > 0
    val item: BaseItemDto
        get() = runCatching { JellyfinJson.decodeFromString(BaseItemDto.serializer(), itemJson) }.getOrElse { BaseItemDto(id = itemId, name = name) }

    /** Marked as watched, or not, by hand at [at]: places from before that don't count any more. */
    fun marked(played: Boolean, at: Long): DownloadEntry {
        val i = runCatching { JellyfinJson.decodeFromString(BaseItemDto.serializer(), itemJson) }.getOrNull() ?: return this
        val ud = (i.userData ?: UserItemData()).copy(played = played, playbackPositionTicks = 0, playedPercentage = null, lastPlayedDate = java.time.Instant.ofEpochMilli(at).toString())
        return copy(itemJson = JellyfinJson.encodeToString(BaseItemDto.serializer(), i.copy(userData = ud)))
    }

    /** It is [id], or part of that season, series or album. */
    fun isPartOf(id: String): Boolean = sameId(itemId, id) || item.let { i -> listOf(i.seasonId, i.seriesId, i.albumId).any { sameId(it, id) } }

    val progress: Float
        get() = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
}

/**
 * Offline copies of media, stored in app-private storage with a small JSON index. The index (titles and
 * details of what was downloaded) is encrypted at rest with the app's data key ([KeptFile]); the media
 * files, posters and subtitles next to it are ordinary files, because the players open them directly.
 */
class DownloadRepository(private val context: Context, private val scope: CoroutineScope, keys: DataKeyStore) {
    val dir: File = File(context.getExternalFilesDir(null) ?: context.filesDir, "downloads").apply { mkdirs() }
    private val _entries = MutableStateFlow<List<DownloadEntry>>(emptyList())
    val entries: StateFlow<List<DownloadEntry>> = _entries.asStateFlow()

    private val kept = Kept(
        KeptFile(dir, "index.json", keys, emptyList(), ::listOf, { PlainJson.encodeToString(ListSerializer(DownloadEntry.serializer()), it) }, ::together),
        emptyList(), keys, scope, onChange = { _entries.value = it },
    ).also { it.start() }

    /** The index was read from disk (or found unreadable): until then [entries] is empty because nothing is known yet. */
    val loaded: StateFlow<Boolean> = kept.ready

    /**
     * The index is encrypted and can't be opened (the key in the phone's secure storage is gone or changed, or
     * the file is damaged). It is left exactly as it is, nothing is written over it, and the app says so.
     */
    val unreadable: StateFlow<Boolean> = kept.unreadable
    val mayStartEmpty: StateFlow<Boolean> = kept.mayStartEmpty

    /** Waits until the index was read. A worker can start the app cold and must not look before that. */
    suspend fun awaitLoaded() {
        kept.ready.first { it }
    }

    /** "Try again" after [unreadable]: reads the index once more. */
    fun reload() = kept.retry()

    /**
     * "Start empty" after [unreadable]: the index that can't be opened is kept under another name
     * (`index.json.unreadable-…`) and the list starts empty. The media files stay where they are, and are listed again if
     * the old index ever opens.
     */
    suspend fun startEmpty(): Boolean = kept.startEmpty()

    fun file(entry: DownloadEntry): File = safeFile(entry.fileName) ?: File(dir, "invalid")
    fun poster(entry: DownloadEntry): File? = entry.posterFile?.let { safeFile(it) }

    /**
     * Resolves a stored file name inside [dir], or null if it would escape it. Existing downloads were saved
     * as "<itemId>.<ext>" and keep working as long as that name stays inside the downloads folder.
     */
    fun safeFile(name: String): File? {
        if (name.isBlank() || name == "." || name == ".." || name.contains('/') || name.contains('\\') || name.contains('\u0000')) return null
        val f = File(dir, name)
        return f.takeIf { it.canonicalPath.startsWith(dir.canonicalPath + File.separator) }
    }

    fun find(itemId: String): DownloadEntry? = _entries.value.firstOrNull { it.itemId == itemId }

    fun completedFile(itemId: String): File? =
        find(itemId)?.takeIf { it.status == DownloadStatus.DONE }?.let { file(it) }?.takeIf { it.exists() }

    /** Saved subtitle files of [entry] that are still there, with their files. */
    fun subtitleFiles(entry: DownloadEntry): List<Pair<DownloadedSub, File>> =
        entry.subtitles.mapNotNull { s -> safeFile(s.fileName)?.takeIf { it.isFile }?.let { s to it } }

    /**
     * Queues [item]. [bitrate] (bits per second) asks the server to convert it; 0 downloads the
     * original file.
     */
    fun enqueue(item: BaseItemDto, accountKey: String, wifiOnly: Boolean, bitrate: Long = 0) {
        // The list can't be opened, so a new download couldn't be saved in it either.
        if (unreadable.value) return
        val ext = if (bitrate > 0) DownloadPlan.convertedExtension(item) else (item.container ?: item.mediaSources.firstOrNull()?.container ?: "mkv").substringBefore(',')
            .trim().lowercase().takeIf { EXT_RE.matches(it) } ?: "mkv"
        // Local names come from a hash of the server's item id, never from the raw id, so a hostile server can't
        // point a download outside the folder. Re-downloads of an existing entry keep its stored names.
        val existing = find(item.id)
        val base = localBaseName(item.id)
        val entry = DownloadEntry(
            itemId = item.id,
            accountKey = accountKey,
            name = item.name ?: str(R.string.item),
            type = item.type,
            seriesName = item.seriesName,
            itemJson = JellyfinJson.encodeToString(BaseItemDto.serializer(), item),
            fileName = existing?.fileName?.takeIf { safeFile(it) != null && it.endsWith(".$ext") } ?: "$base.$ext",
            posterFile = existing?.posterFile?.takeIf { safeFile(it) != null } ?: "$base.jpg",
            bitrate = bitrate.coerceAtLeast(0),
        )
        // A finished download at another quality, or another file name, is replaced.
        if (existing != null && existing.fileName != entry.fileName) safeFile(existing.fileName)?.delete()
        scope.launch {
            upsert(entry)
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(workDataOf(DownloadWorker.KEY_ITEM_ID to item.id))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                        .setRequiresStorageNotLow(true)
                        .build()
                )
                .addTag(DownloadWorker.TAG)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(workName(item.id), ExistingWorkPolicy.KEEP, request)
        }
    }

    fun retry(itemId: String, wifiOnly: Boolean) {
        val e = find(itemId) ?: return
        enqueue(e.item, e.accountKey, wifiOnly, e.bitrate)
    }

    fun cancel(itemId: String) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(itemId))
        delete(itemId)
    }

    fun delete(itemId: String) {
        scope.launch {
            // The list can't be opened: it isn't known which files belong to what, so nothing is removed.
            if (unreadable.value) return@launch
            val e = find(itemId) ?: return@launch
            WorkManager.getInstance(context).cancelUniqueWork(workName(itemId))
            safeFile(e.fileName)?.delete()
            deleteParts(e)
            e.subtitles.forEach { s -> safeFile(s.fileName)?.delete() }
            e.posterFile?.let { safeFile(it)?.delete() }
            kept.change { list -> list.filterNot { it.itemId == itemId } }
        }
    }

    suspend fun upsert(entry: DownloadEntry) {
        kept.change { list -> list.filterNot { it.itemId == entry.itemId } + entry }
    }

    /** Watching stopped at [place], and the server knows: without a connection the next start is there too. */
    suspend fun reached(place: PendingProgress) {
        awaitLoaded()
        val e = find(place.itemId) ?: return
        if (e.accountKey == place.accountKey && (e.lastPlace?.at ?: 0L) < place.at) modify(place.itemId) { it.copy(lastPlace = place) }
    }

    /** [id], an item or a whole season, series or album, was marked by hand at [at], on the server too. Gives the downloads it holds for. */
    suspend fun marked(accountKey: String, id: String, played: Boolean, at: Long): List<String> {
        awaitLoaded()
        val parts = _entries.value.filter { it.accountKey == accountKey && it.isPartOf(id) }.map { it.itemId }
        if (parts.isNotEmpty()) kept.change { list -> list.map { if (it.accountKey == accountKey && it.itemId in parts) it.marked(played, at) else it } }
        return parts
    }

    suspend fun modify(itemId: String, persist: Boolean = true, change: (DownloadEntry) -> DownloadEntry) {
        kept.change(save = persist) { list -> list.map { if (it.itemId == itemId) change(it) else it } }
    }

    /** Something is queued or downloading. */
    fun busy(): Boolean = _entries.value.any { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.RUNNING }

    fun usedBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L

    /** Half-finished files of [e] (any quality). */
    fun deleteParts(e: DownloadEntry, keep: File? = null) {
        val prefix = e.fileName.substringBeforeLast('.') + "."
        dir.listFiles { f -> f.name.startsWith(prefix) && f.name.endsWith(".part") && f != keep }?.forEach { it.delete() }
    }

    companion object {
        /** The saved index. Anything that was mid-download when the app died is queued again by WorkManager. */
        fun listOf(json: String): List<DownloadEntry> = PlainJson.decodeFromString(ListSerializer(DownloadEntry.serializer()), json)
            .map { if (it.status == DownloadStatus.RUNNING) it.copy(status = DownloadStatus.QUEUED) else it }

        /** [now] with the downloads only [older] has. */
        fun together(now: List<DownloadEntry>, older: List<DownloadEntry>): List<DownloadEntry> {
            val known = now.map { it.itemId }.toSet()
            return older.filter { it.itemId !in known } + now
        }

        private val EXT_RE = Regex("^[a-z0-9]{1,5}$")

        fun localBaseName(itemId: String): String =
            java.security.MessageDigest.getInstance("SHA-256").digest(itemId.toByteArray())
                .joinToString("") { "%02x".format(it) }.take(32)

        fun workName(itemId: String) = "download-$itemId"
    }
}
