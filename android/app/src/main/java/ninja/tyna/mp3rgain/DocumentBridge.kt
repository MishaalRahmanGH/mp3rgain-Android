package ninja.tyna.mp3rgain

import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import android.view.DragAndDropPermissions
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/**
 * Bridges Android's Storage Access Framework (`content://` documents, trees,
 * drag-and-drop URIs, and `ACTION_VIEW`/`ACTION_SEND` URIs) with `mp3rgain`'s
 * POSIX file-based processing pipeline.
 *
 * Audio files are staged into a per-window directory tree inside `cacheDir`
 * that preserves both the logical folder hierarchy (so `AlbumGrouping::Folder`
 * and Path/File display work identically to desktop) and original timestamps.
 * After any mutating operation (`apply`, `album_minmax`, `undo`, `delete_tags`),
 * `syncBack` writes the updated bytes back to the original `content://` URI and
 * restores mtime on a best-effort basis via `futimens`.
 */
class DocumentBridge(private val context: Context) {

    data class StagedFile(
        val stagedPath: String,
        val displayPath: String,
    )

    private data class StagedRecord(
        val uri: Uri,
        val parentUri: Uri?,
        val stagedFile: File,
        val displayPath: String,
        val uriKey: String,
    )

    private val instanceId: String = UUID.randomUUID().toString().substring(0, 8)
    val stagedRoot: File = File(context.cacheDir, "staged/$instanceId").apply { mkdirs() }

    private val recordsByPath = ConcurrentHashMap<String, StagedRecord>()
    private val recordsByUri = ConcurrentHashMap<String, StagedRecord>()
    private val dropPermissions = CopyOnWriteArrayList<DragAndDropPermissions>()
    private val ioExecutor = Executors.newFixedThreadPool(
        Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
    )

    companion object {
        private const val TAG = "mp3rgui.DocumentBridge"
        private val SUPPORTED_EXTENSIONS = setOf("mp3", "m4a", "aac", "mp4")

        fun isSupportedAudioName(name: String): Boolean {
            if (name.startsWith("._")) return false
            val dot = name.lastIndexOf('.')
            if (dot <= 0 || dot == name.length - 1) return false
            return name.substring(dot + 1).lowercase() in SUPPORTED_EXTENSIONS
        }

        private fun shortHash(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
            return digest.take(6).joinToString("") { "%02x".format(it) }
        }

        private fun sanitizeSegment(segment: String): String {
            val cleaned = segment
                .replace('\\', '_')
                .replace('/', '_')
                .replace("\u0000", "")
                .trim()
            return when {
                cleaned.isEmpty() || cleaned == "." || cleaned == ".." -> "_"
                else -> cleaned
            }
        }
    }

    fun retainDropPermissions(permissions: DragAndDropPermissions?) {
        if (permissions != null) {
            dropPermissions.add(permissions)
        }
    }

    fun importDocumentUrisAsync(
        uris: List<Uri>,
        recursive: Boolean,
        onStatus: (String) -> Unit,
        onImported: (List<StagedFile>) -> Unit,
    ) {
        if (uris.isEmpty()) return
        ioExecutor.execute {
            try {
                onStatus("Importing files...")
                val staged = mutableListOf<StagedFile>()
                for (uri in uris) {
                    if (isDirectoryUri(uri)) {
                        staged.addAll(stageTreeOrDirectory(uri, recursive))
                    } else {
                        stageSingleUri(uri, parentUri = null, forcedRelDir = null)?.let {
                            staged.add(it)
                        }
                    }
                }
                if (staged.isEmpty()) {
                    onStatus("No supported MP3/AAC files found")
                } else {
                    onImported(staged)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Import failed", e)
                onStatus("Import failed: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun importTreeUriAsync(
        treeUri: Uri,
        recursive: Boolean,
        onStatus: (String) -> Unit,
        onImported: (List<StagedFile>) -> Unit,
    ) {
        ioExecutor.execute {
            try {
                onStatus("Scanning folder...")
                val staged = stageTreeOrDirectory(treeUri, recursive)
                if (staged.isEmpty()) {
                    onStatus("No supported MP3/AAC files found in folder")
                } else {
                    onImported(staged)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Folder import failed", e)
                onStatus("Folder import failed: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    private fun isDirectoryUri(uri: Uri): Boolean {
        if (uri.scheme == "file") {
            return uri.path?.let { File(it).isDirectory } == true
        }
        if (DocumentsContract.isTreeUri(uri) && !DocumentsContract.isDocumentUri(context, uri)) {
            return true
        }
        return try {
            val mime = context.contentResolver.getType(uri)
            mime == DocumentsContract.Document.MIME_TYPE_DIR
        } catch (_: Exception) {
            false
        }
    }

    private fun stageTreeOrDirectory(uri: Uri, recursive: Boolean): List<StagedFile> {
        if (uri.scheme == "file") {
            val dir = uri.path?.let { File(it) } ?: return emptyList()
            return stagePosixDirectory(dir, recursive)
        }
        val rootDocId = if (DocumentsContract.isTreeUri(uri)) {
            DocumentsContract.getTreeDocumentId(uri)
        } else if (DocumentsContract.isDocumentUri(context, uri)) {
            DocumentsContract.getDocumentId(uri)
        } else {
            return emptyList()
        }
        val rootLabel = logicalPathFromDocId(uri.authority, rootDocId)
            ?: queryDisplayName(uri)
            ?: "Folder"
        val results = mutableListOf<StagedFile>()
        walkDocumentTree(uri, rootDocId, rootLabel, recursive, results)
        return results
    }

    private fun stagePosixDirectory(dir: File, recursive: Boolean): List<StagedFile> {
        val results = mutableListOf<StagedFile>()
        val entries = dir.listFiles() ?: return results
        for (entry in entries.sortedBy { it.name.lowercase() }) {
            if (entry.isDirectory && recursive) {
                results.addAll(stagePosixDirectory(entry, true))
            } else if (entry.isFile && isSupportedAudioName(entry.name)) {
                results.add(StagedFile(entry.absolutePath, entry.absolutePath))
            }
        }
        return results
    }

    private fun walkDocumentTree(
        treeUri: Uri,
        parentDocId: String,
        logicalDir: String,
        recursive: Boolean,
        out: MutableList<StagedFile>,
    ) {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val subdirs = mutableListOf<Pair<String, String>>()
        val files = mutableListOf<Triple<String, String, Long>>()

        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val mtimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (cursor.moveToNext()) {
                val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                val name = if (nameIdx >= 0) cursor.getString(nameIdx) else continue
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else ""
                val mtime = if (mtimeIdx >= 0 && !cursor.isNull(mtimeIdx)) {
                    cursor.getLong(mtimeIdx)
                } else {
                    0L
                }
                if (docId.isNullOrEmpty() || name.isNullOrEmpty()) continue
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    if (recursive) {
                        subdirs.add(docId to "$logicalDir/$name")
                    }
                } else if (isSupportedAudioName(name)) {
                    files.add(Triple(docId, name, mtime))
                }
            }
        }

        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        for ((docId, name, mtime) in files.sortedBy { it.second.lowercase() }) {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            stageDocumentInternal(
                uri = docUri,
                parentUri = parentDocUri,
                logicalDir = logicalDir,
                displayName = name,
                lastModified = mtime,
            )?.let { out.add(it) }
        }
        for ((subDocId, subLogicalDir) in subdirs.sortedBy { it.second.lowercase() }) {
            walkDocumentTree(treeUri, subDocId, subLogicalDir, true, out)
        }
    }

    private fun stageSingleUri(
        uri: Uri,
        parentUri: Uri?,
        forcedRelDir: String?,
    ): StagedFile? {
        if (uri.scheme == "file") {
            val file = uri.path?.let { File(it) } ?: return null
            if (!file.isFile || !isSupportedAudioName(file.name)) return null
            return StagedFile(file.absolutePath, file.absolutePath)
        }

        val (queriedName, lastModified) = queryDocumentMetadata(uri)
        val docId = if (DocumentsContract.isDocumentUri(context, uri)) {
            try {
                DocumentsContract.getDocumentId(uri)
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }

        val logicalFull = docId?.let { logicalPathFromDocId(uri.authority, it) }
        val displayName = queriedName
            ?: logicalFull?.substringAfterLast('/')
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: return null

        if (!isSupportedAudioName(displayName)) {
            return null
        }

        val logicalDir = forcedRelDir
            ?: logicalFull?.substringBeforeLast('/', missingDelimiterValue = "")
                ?.takeIf { it.isNotEmpty() }
            ?: "Documents"

        val derivedParent = parentUri ?: deriveParentDocumentUri(uri, docId)
        return stageDocumentInternal(
            uri = uri,
            parentUri = derivedParent,
            logicalDir = logicalDir,
            displayName = displayName,
            lastModified = lastModified,
        )
    }

    private fun stageDocumentInternal(
        uri: Uri,
        parentUri: Uri?,
        logicalDir: String,
        displayName: String,
        lastModified: Long,
    ): StagedFile? {
        val uriKey = uri.toString()
        recordsByUri[uriKey]?.let { existing ->
            if (existing.stagedFile.isFile) {
                return StagedFile(existing.stagedFile.absolutePath, existing.displayPath)
            }
        }

        val safeRelDir = logicalDir
            .split('/')
            .filter { it.isNotEmpty() }
            .joinToString("/") { sanitizeSegment(it) }
        val safeName = sanitizeSegment(displayName)
        val dirHash = shortHash(uri.authority.orEmpty() + ":" + logicalDir)
        val targetDir = File(stagedRoot, "$dirHash/$safeRelDir").apply { mkdirs() }

        var stagedFile = File(targetDir, safeName)
        // Avoid colliding two distinct URIs that share the same logical folder and filename.
        if (stagedFile.exists()) {
            val existingRecord = recordsByPath[stagedFile.absolutePath]
            if (existingRecord != null && existingRecord.uriKey != uriKey) {
                val uniqueDir = File(targetDir, shortHash(uriKey)).apply { mkdirs() }
                stagedFile = File(uniqueDir, safeName)
            }
        }

        val tmpFile = File(stagedFile.parentFile, ".stage_${System.nanoTime()}.tmp")
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Could not open input stream for $displayName")
            input.use { src ->
                FileOutputStream(tmpFile).use { dst ->
                    src.copyTo(dst, bufferSize = 64 * 1024)
                    dst.flush()
                }
            }
            if (stagedFile.exists()) {
                stagedFile.delete()
            }
            if (!tmpFile.renameTo(stagedFile)) {
                tmpFile.copyTo(stagedFile, overwrite = true)
                tmpFile.delete()
            }
            if (lastModified > 0L) {
                stagedFile.setLastModified(lastModified)
            }
        } catch (e: Exception) {
            tmpFile.delete()
            Log.e(TAG, "Failed to stage $uri", e)
            return null
        }

        val displayPath = if (logicalDir.isEmpty()) displayName else "$logicalDir/$displayName"
        val record = StagedRecord(
            uri = uri,
            parentUri = parentUri,
            stagedFile = stagedFile,
            displayPath = displayPath,
            uriKey = uriKey,
        )
        recordsByUri[uriKey] = record
        recordsByPath[stagedFile.absolutePath] = record
        try {
            recordsByPath[stagedFile.canonicalPath] = record
        } catch (_: Exception) {
        }
        return StagedFile(stagedFile.absolutePath, displayPath)
    }

    /**
     * Write a modified staged file back to its backing SAF `content://` URI.
     * Returns `null` on success, or a human-readable error message on failure.
     */
    fun syncBackFile(stagedPath: String, preserveTimestamp: Boolean): String? {
        val stagedFile = File(stagedPath)
        val record = lookupRecord(stagedFile)
            ?: return null // Direct POSIX file (not SAF-staged)

        if (!stagedFile.isFile) {
            return "Staged file missing: ${stagedFile.name}"
        }

        val targetMtime = stagedFile.lastModified()
        return try {
            writeBackViaPfd(record.uri, stagedFile, preserveTimestamp, targetMtime)
            null
        } catch (sec: SecurityException) {
            Log.w(TAG, "Read-only URI on write-back: ${record.uri}", sec)
            "No write permission for this file — open it via Add Files or Add Folder"
        } catch (e: Exception) {
            // Some DocumentsProviders only support openOutputStream("wt" / "w") rather than "rw".
            try {
                writeBackViaStream(record.uri, stagedFile)
                null
            } catch (sec2: SecurityException) {
                Log.w(TAG, "Read-only URI on stream write-back: ${record.uri}", sec2)
                "No write permission for this file — open it via Add Files or Add Folder"
            } catch (e2: Exception) {
                Log.e(TAG, "Write-back failed for ${record.uri}", e2)
                "Failed to save changes to original file: ${e2.message ?: e.message ?: "I/O error"}"
            }
        }
    }

    private fun writeBackViaPfd(
        uri: Uri,
        stagedFile: File,
        preserveTimestamp: Boolean,
        targetMtime: Long,
    ) {
        val pfd = context.contentResolver.openFileDescriptor(uri, "rw")
            ?: throw IllegalStateException("Provider returned null ParcelFileDescriptor")
        pfd.use { descriptor ->
            FileOutputStream(descriptor.fileDescriptor).use { out ->
                val outChannel = out.channel
                outChannel.position(0)
                FileInputStream(stagedFile).use { src ->
                    val inChannel = src.channel
                    var transferred = 0L
                    val size = inChannel.size()
                    while (transferred < size) {
                        val n = inChannel.transferTo(transferred, size - transferred, outChannel)
                        if (n <= 0) break
                        transferred += n
                    }
                }
                // Truncate any stale tail bytes if tag deletion or undo shrank the file.
                outChannel.truncate(stagedFile.length())
                out.flush()
                try {
                    descriptor.fileDescriptor.sync()
                } catch (_: Exception) {
                }
                if (preserveTimestamp && targetMtime > 0L) {
                    try {
                        NativeEngine.setFdMtime(descriptor.fd, targetMtime)
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    private fun writeBackViaStream(uri: Uri, stagedFile: File) {
        val stream = try {
            context.contentResolver.openOutputStream(uri, "wt")
        } catch (_: Exception) {
            context.contentResolver.openOutputStream(uri, "w")
        } ?: throw IllegalStateException("Could not open output stream")

        stream.use { out ->
            FileInputStream(stagedFile).use { src ->
                src.copyTo(out, bufferSize = 64 * 1024)
            }
            out.flush()
        }
    }

    /**
     * Build a [ClipData] containing `FileProvider` `content://` URIs for cross-app
     * drag-and-drop (`DRAG_FLAG_GLOBAL | DRAG_FLAG_GLOBAL_URI_READ`).
     *
     * Virtual paths (`virtual://...`, `memory://...`) or non-existent files are
     * skipped safely so drag initiation never crashes.
     */
    fun buildShareableClipData(paths: List<String>): ClipData? {
        return buildFileProviderClipData(context, paths)
    }

    /**
     * Open the Googlebook / Android Files app focused on the file's parent
     * folder (or the document itself if no parent folder URI is known).
     */
    fun revealInFileManager(stagedPath: String): String? {
        val stagedFile = File(stagedPath)
        val record = lookupRecord(stagedFile)
            ?: return "File location is unavailable"

        val candidates = mutableListOf<Intent>()
        record.parentUri?.let { parent ->
            candidates.add(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(parent, DocumentsContract.Document.MIME_TYPE_DIR)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
        candidates.add(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(record.uri, context.contentResolver.getType(record.uri) ?: "audio/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )

        for (intent in candidates) {
            try {
                context.startActivity(intent)
                return null
            } catch (_: Exception) {
            }
        }
        return "No Files app available to open this location"
    }

    fun removeStagedFiles(paths: Array<String>) {
        if (paths.isEmpty()) return
        ioExecutor.execute {
            for (path in paths) {
                val file = File(path)
                val record = recordsByPath.remove(path)
                    ?: try {
                        recordsByPath.remove(file.canonicalPath)
                    } catch (_: Exception) {
                        null
                    }
                if (record != null) {
                    recordsByUri.remove(record.uriKey)
                    recordsByPath.remove(record.stagedFile.absolutePath)
                    try {
                        recordsByPath.remove(record.stagedFile.canonicalPath)
                    } catch (_: Exception) {
                    }
                    record.stagedFile.delete()
                }
            }
        }
    }

    fun shutdown() {
        for (perm in dropPermissions) {
            try {
                perm.release()
            } catch (_: Exception) {
            }
        }
        dropPermissions.clear()
        recordsByPath.clear()
        recordsByUri.clear()
        ioExecutor.shutdownNow()
        try {
            stagedRoot.deleteRecursively()
        } catch (_: Exception) {
        }
    }

    private fun lookupRecord(file: File): StagedRecord? {
        recordsByPath[file.absolutePath]?.let { return it }
        return try {
            recordsByPath[file.canonicalPath]
        } catch (_: Exception) {
            null
        }
    }

    private fun queryDisplayName(uri: Uri): String? = queryDocumentMetadata(uri).first

    private fun queryDocumentMetadata(uri: Uri): Pair<String?, Long> {
        val projection = arrayOf(
            OpenableColumns.DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        return try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return null to 0L
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val mtimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val name = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) cursor.getString(nameIdx) else null
                val mtime = if (mtimeIdx >= 0 && !cursor.isNull(mtimeIdx)) cursor.getLong(mtimeIdx) else 0L
                name to mtime
            } ?: (null to 0L)
        } catch (_: Exception) {
            null to 0L
        }
    }

    private fun logicalPathFromDocId(authority: String?, docId: String): String? {
        if (authority == "com.android.externalstorage.documents") {
            val colon = docId.indexOf(':')
            if (colon >= 0) {
                val volume = docId.substring(0, colon)
                val rel = docId.substring(colon + 1).trimStart('/')
                return if (volume.equals("primary", ignoreCase = true)) {
                    rel.ifEmpty { "Internal Storage" }
                } else {
                    if (rel.isEmpty()) volume else "$volume/$rel"
                }
            }
        }
        if (docId.contains('/')) {
            return docId.substringAfter(':').trimStart('/').ifEmpty { null }
        }
        return null
    }

    private fun deriveParentDocumentUri(uri: Uri, docId: String?): Uri? {
        if (docId == null || uri.authority != "com.android.externalstorage.documents") {
            return null
        }
        val slash = docId.lastIndexOf('/')
        val parentDocId = if (slash > 0) {
            docId.substring(0, slash)
        } else {
            val colon = docId.indexOf(':')
            if (colon > 0) docId.substring(0, colon + 1) else return null
        }
        return DocumentsContract.buildDocumentUri(uri.authority, parentDocId)
    }
}

/**
 * Generates a [ClipData] containing `FileProvider` `content://` URIs for real
 * local/staged audio files while safely skipping virtual (`virtual://`, `memory://`,
 * `smb://`, `webdav://`, `ftp://`) or missing paths.
 */
internal fun buildFileProviderClipData(
    context: Context,
    paths: List<String>,
    authority: String = "${context.packageName}.fileprovider",
): ClipData? {
    if (paths.isEmpty()) return null
    val items = mutableListOf<Pair<Uri, String>>()
    for (raw in paths) {
        val trimmed = raw.trim()
        if (
            trimmed.isEmpty() ||
            trimmed.contains("://") && !trimmed.startsWith("file://")
        ) {
            continue
        }
        val localPath = if (trimmed.startsWith("file://")) {
            Uri.parse(trimmed).path ?: continue
        } else {
            trimmed
        }
        val file = File(localPath)
        if (!file.isFile) continue
        val uri = runCatching {
            FileProvider.getUriForFile(context, authority, file)
        }.getOrNull() ?: continue
        val mime = when (file.extension.lowercase()) {
            "mp3" -> "audio/mpeg"
            "m4a", "mp4" -> "audio/mp4"
            "aac" -> "audio/aac"
            else -> "audio/*"
        }
        items += uri to mime
    }
    if (items.isEmpty()) return null
    val mimeTypes = items.map { it.second }.distinct().toTypedArray()
    val description = ClipDescription(
        if (items.size == 1) items[0].first.lastPathSegment ?: "Audio file" else "${items.size} audio files",
        mimeTypes,
    )
    val clipData = ClipData(description, ClipData.Item(items[0].first))
    for (i in 1 until items.size) {
        clipData.addItem(ClipData.Item(items[i].first))
    }
    return clipData
}

