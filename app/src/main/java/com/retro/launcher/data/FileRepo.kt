package com.retro.launcher.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import java.util.Locale

data class FileEntry(
    val id: Long,
    val name: String,
    val folder: String,
    val mimeType: String,
    val sizeBytes: Long,
    val extTag: String,
)

/** Pure formatting and categorization helpers for file search results. */
object FileSearchFormat {
    fun extTagFor(fileName: String, mimeType: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return when {
            ext == "pdf" || mimeType == "application/pdf" -> "PDF"
            ext in setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "bmp") || mimeType.startsWith("image/") -> "IMG"
            ext in setOf("mp4", "mkv", "mov", "webm", "avi") || mimeType.startsWith("video/") -> "VID"
            ext in setOf("mp3", "m4a", "flac", "wav", "ogg", "aac", "opus") || mimeType.startsWith("audio/") -> "AUD"
            ext in setOf("zip", "rar", "7z", "tar", "gz") -> "ZIP"
            ext == "apk" -> "APK"
            ext in setOf("doc", "docx", "odt", "rtf", "xls", "xlsx", "ppt", "pptx", "csv") -> "DOC"
            ext in setOf("txt", "md", "log", "json", "xml") -> "TXT"
            ext.isNotEmpty() && ext.length <= 4 -> ext.uppercase(Locale.US)
            else -> "FILE"
        }
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun folderLabel(relativePath: String?): String {
        val clean = relativePath?.trim()?.trimEnd('/', '\\').orEmpty()
        if (clean.isEmpty()) return "Storage"
        val last = clean.substringAfterLast('/').substringAfterLast('\\')
        return last.ifEmpty { "Storage" }
    }
}

/** Lightweight MediaStore.Files query helper for Home screen search. */
object FileSearchRepo {

    fun hasAllFilesAccess(): Boolean = try {
        Environment.isExternalStorageManager()
    } catch (_: Exception) {
        false
    }

    fun openAllFilesAccessSettings(context: Context) {
        try {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Exception) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (_: Exception) {
            }
        }
    }

    fun search(context: Context, query: String, limit: Int = 18): List<FileEntry> {
        val q = query.trim()
        if (q.isEmpty() || !hasAllFilesAccess()) return emptyList()

        val uri = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.RELATIVE_PATH,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.SIZE,
        )
        val escaped = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        val selection = "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ? ESCAPE '\\' AND " +
            "${MediaStore.Files.FileColumns.SIZE} > 0 AND " +
            "${MediaStore.Files.FileColumns.DISPLAY_NAME} NOT LIKE '.%'"
        val args = arrayOf("%$escaped%")
        val queryArgs = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC")
            putInt(ContentResolver.QUERY_ARG_LIMIT, limit.coerceIn(1, 40))
        }

        val out = ArrayList<FileEntry>(limit)
        try {
            context.contentResolver.query(uri, projection, queryArgs, null)?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameIdx = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val pathIdx = c.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH)
                val mimeIdx = c.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
                val sizeIdx = c.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                while (c.moveToNext()) {
                    val id = c.getLong(idIdx)
                    val name = c.getString(nameIdx)?.trim().orEmpty()
                    if (name.isEmpty() || name.startsWith(".Trashed", ignoreCase = true)) continue
                    val relPath = if (pathIdx >= 0) c.getString(pathIdx) else null
                    val mime = (if (mimeIdx >= 0) c.getString(mimeIdx) else null).orEmpty()
                    val size = if (sizeIdx >= 0) c.getLong(sizeIdx).coerceAtLeast(0L) else 0L
                    out.add(
                        FileEntry(
                            id = id,
                            name = name,
                            folder = FileSearchFormat.folderLabel(relPath),
                            mimeType = mime,
                            sizeBytes = size,
                            extTag = FileSearchFormat.extTagFor(name, mime),
                        ),
                    )
                }
            }
        } catch (_: Exception) {
        }
        return out
    }

    fun openFile(context: Context, file: FileEntry): Boolean {
        val contentUri = ContentUris.withAppendedId(MediaStore.Files.getContentUri("external"), file.id)
        val mime = file.mimeType.ifBlank { "*/*" }
        return tryLaunch(context, contentUri, mime) || (mime != "*/*" && tryLaunch(context, contentUri, "*/*"))
    }

    private fun tryLaunch(context: Context, uri: Uri, mime: String): Boolean = try {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }
}
