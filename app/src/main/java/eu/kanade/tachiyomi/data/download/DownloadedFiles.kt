package eu.kanade.tachiyomi.data.download

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.util.size
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * AniTenshi: the folder of a title that holds downloads, as the download cache knows it: the folder and the names
 * its episodes or chapters are saved under (a folder's name, or a file's without the extension).
 */
class DownloadedFolder(
    val dir: UniFile?,
    val itemNames: Set<String>,
)

/** AniTenshi: how much an episode or chapter takes on disk, and when it was saved. */
data class DownloadedFileInfo(
    val size: Long,
    val lastModified: Long,
)

/**
 * AniTenshi: reads how much space downloads take, for the "Downloaded" page.
 *
 * The download cache only knows names, and [UniFile.size] walks every file: in a folder picked with the system
 * picker it asks the document provider twice for each file (is it a folder? how long is it?), seconds for a few
 * hundred files. Here one query lists name, type, size and date of everything in a folder, so a title takes one
 * query, plus one for each episode or chapter saved as a folder. What was read is kept while the folder holds the
 * same names, so opening the page again is immediate; when they change (a download done or deleted) only the new
 * ones are read again.
 */
object DownloadedFiles {

    private val known = ConcurrentHashMap<String, Pair<Set<String>, Map<String, DownloadedFileInfo>>>()

    /** What was read last time for [folder], if it still holds the same episodes or chapters. */
    fun peek(folder: DownloadedFolder): Map<String, DownloadedFileInfo>? {
        val key = folder.dir?.uri?.toString() ?: return null
        return known[key]?.takeIf { it.first == folder.itemNames }?.second
    }

    /**
     * What each episode or chapter of [folder] takes, keyed as in [DownloadedFolder.itemNames]. Empty when the
     * folder can't be read. Reads the disk: call it off the main thread.
     */
    fun read(context: Context, folder: DownloadedFolder): Map<String, DownloadedFileInfo> {
        peek(folder)?.let { return it }
        val dir = folder.dir ?: return emptyMap()
        val previous = known[dir.uri.toString()]?.second.orEmpty()
        val infos = try {
            measure(context, dir, previous)
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Can't read the size of the downloads in ${dir.name}" }
            return emptyMap()
        }
        known[dir.uri.toString()] = folder.itemNames to infos
        return infos
    }

    /** Reads what's in [dir]; what's in [previous] isn't read again. */
    private fun measure(
        context: Context,
        dir: UniFile,
        previous: Map<String, DownloadedFileInfo>,
    ): Map<String, DownloadedFileInfo> {
        val uri = dir.uri
        return when {
            uri.scheme == ContentResolver.SCHEME_CONTENT && DocumentsContract.isTreeUri(uri) -> {
                val parentId = if (DocumentsContract.isDocumentUri(context, uri)) {
                    DocumentsContract.getDocumentId(uri)
                } else {
                    DocumentsContract.getTreeDocumentId(uri)
                }
                buildMap {
                    queryChildren(context, uri, parentId).forEach { child ->
                        val name = itemName(child.name, child.isDirectory) ?: return@forEach
                        put(
                            name,
                            if (child.isDirectory) {
                                previous[name] ?: folderInfo(context, uri, child.documentId)
                            } else {
                                DownloadedFileInfo(child.size, child.lastModified)
                            },
                        )
                    }
                }
            }

            uri.scheme == ContentResolver.SCHEME_FILE && uri.path != null -> {
                buildMap {
                    File(uri.path!!).listFiles().orEmpty().forEach { file ->
                        val name = itemName(file.name, file.isDirectory) ?: return@forEach
                        previous[name]?.let {
                            put(name, it)
                            return@forEach
                        }
                        val files = if (file.isDirectory) file.walk().filter { it.isFile }.toList() else listOf(file)
                        put(
                            name,
                            DownloadedFileInfo(
                                size = files.sumOf { it.length() },
                                lastModified = files.maxOfOrNull { it.lastModified() } ?: file.lastModified(),
                            ),
                        )
                    }
                }
            }

            else -> {
                buildMap {
                    dir.listFiles().orEmpty().forEach { file ->
                        val name = itemName(file.name ?: return@forEach, file.isDirectory) ?: return@forEach
                        put(name, previous[name] ?: DownloadedFileInfo(file.size(), file.lastModified()))
                    }
                }
            }
        }
    }

    /** Everything inside a folder saved as one episode or chapter: the sum of the sizes and the newest date. */
    private fun folderInfo(context: Context, treeUri: Uri, documentId: String): DownloadedFileInfo {
        var size = 0L
        var lastModified = 0L
        queryChildren(context, treeUri, documentId).forEach { child ->
            val info = if (child.isDirectory) {
                folderInfo(context, treeUri, child.documentId)
            } else {
                DownloadedFileInfo(child.size, child.lastModified)
            }
            size += info.size
            lastModified = maxOf(lastModified, info.lastModified)
        }
        return DownloadedFileInfo(size, lastModified)
    }

    private class Child(
        val documentId: String,
        val name: String,
        val isDirectory: Boolean,
        val size: Long,
        val lastModified: Long,
    )

    private fun queryChildren(context: Context, treeUri: Uri, parentId: String): List<Child> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        return context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    add(
                        Child(
                            documentId = id,
                            name = name,
                            isDirectory = cursor.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR,
                            size = if (cursor.isNull(3)) 0L else cursor.getLong(3).coerceAtLeast(0L),
                            lastModified = if (cursor.isNull(4)) 0L else cursor.getLong(4),
                        ),
                    )
                }
            }
        }.orEmpty()
    }

    /**
     * The name the download cache gives to what's in a title's folder, or null for what it doesn't count: the same
     * rules as the anime and manga caches (folders, and mp4, mkv and cbz files, not downloads still in progress).
     */
    private fun itemName(name: String, isDirectory: Boolean): String? {
        if (name.endsWith(TMP_SUFFIX)) return null
        if (isDirectory) return name
        val extension = name.substringAfterLast('.', "")
        return if (extension in ITEM_EXTENSIONS) name.substringBeforeLast('.') else null
    }

    private const val TMP_SUFFIX = "_tmp"
    private val ITEM_EXTENSIONS = setOf("mp4", "mkv", "cbz")
}
