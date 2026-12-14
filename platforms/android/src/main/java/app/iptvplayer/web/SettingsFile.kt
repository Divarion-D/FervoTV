package app.iptvplayer.web

import android.Manifest
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import app.iptvplayer.R
import app.iptvplayer.inLanguage
import app.iptvplayer.core.Repository
import app.iptvplayer.core.backup.BACKUP_EXTENSION
import app.iptvplayer.core.model.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Same BAK-011 file format and Downloads fallback, reached from WebView settings. */
internal class SettingsFile(private val activity: ComponentActivity, private val repository: () -> Repository,
                            private val choiceDone: () -> Unit, private val restored: () -> Unit) {
    private val repo get() = repository()
    private val context get() = activity.inLanguage(repo.settings.language)
    private var withPassword = false
    private var busy = false
    private var afterPermission: (() -> Unit)? = null
    private val create = activity.registerForActivityResult(ActivityResultContracts.CreateDocument(MIME)) { uri ->
        if (uri != null) write(displayName(context, uri)) { activity.contentResolver.openOutputStream(uri) } else busy = false
    }
    private val sourceFile = activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && uri.scheme == "content") activity.lifecycleScope.launch {
            try {
                activity.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val source = repo.recognize(Source.M3u(uri.toString()))
                val title = displayName(context, uri).take(80).ifBlank { context.getString(R.string.source_local_file) }
                val entry = repo.addSource(title, title.take(32), source)
                repo.loadSource(entry.id)
                restored()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { failure(e) }
            finally { busy = false }
        } else {
            busy = false
            choiceDone()
        }
    }
    private val open = activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) read { activity.contentResolver.openInputStream(uri) } else busy = false
    }
    private val permission = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = afterPermission
        afterPermission = null
        if (granted) action?.invoke() else busy = false
    }
    private fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    private fun withStorage(action: () -> Unit) {
        if (Build.VERSION.SDK_INT in 23..28 && activity.checkSelfPermission(STORAGE) != PackageManager.PERMISSION_GRANTED) {
            afterPermission = action
            permission.launch(STORAGE)
        } else action()
    }
    fun action(action: String) {
        require(action in setOf("source-file", "save-file", "load-file"))
        check(!busy)
        busy = true
        when (action) {
            "source-file" -> try { sourceFile.launch(arrayOf("*/*")) }
                catch (e: ActivityNotFoundException) { failure(e) }
            "save-file" -> {
                withPassword = false
                val xtream = repo.sources.value.entries.any { it.source is Source.Xtream }
                AlertDialog.Builder(activity).setOnCancelListener { busy = false }.setTitle(context.getString(R.string.settings_file_save))
                    .setMessage(context.getString(R.string.settings_file_save_text))
                    .setPositiveButton(context.getString(R.string.save)) { _, _ ->
                        if (xtream) AlertDialog.Builder(activity).setOnCancelListener { busy = false }
                            .setTitle(context.getString(R.string.settings_file_with_password))
                            .setMessage(context.getString(R.string.settings_file_password_warning))
                            .setPositiveButton(context.getString(R.string.settings_file_with_password)) { _, _ -> withPassword = true; save() }
                            .setNegativeButton(context.getString(R.string.settings_file_without_password)) { _, _ -> save() }.show()
                        else save()
                    }.setNegativeButton(context.getString(R.string.cancel)) { _, _ -> busy = false }.show()
            }
            "load-file" -> try { open.launch(arrayOf("*/*")) } catch (_: ActivityNotFoundException) {
                withStorage { activity.lifecycleScope.launch {
                    val list = withContext(Dispatchers.IO) { runCatching { listDownloads(context) }.getOrDefault(emptyList()) }
                    if (list.isEmpty()) { busy = false; toast(context.getString(R.string.settings_file_downloads_empty)) }
                    else AlertDialog.Builder(activity).setOnCancelListener { busy = false }.setTitle(context.getString(R.string.settings_file_downloads))
                        .setItems(list.map { it.first }.toTypedArray()) { _, n -> read { activity.contentResolver.openInputStream(list[n].second) } }
                        .setNegativeButton(context.getString(R.string.cancel)) { _, _ -> busy = false }.show()
                } }
            }
            else -> throw IllegalArgumentException()
        }
    }
    private fun save() {
        val name = "fervo-settings-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".$BACKUP_EXTENSION"
        try { create.launch(name) } catch (_: ActivityNotFoundException) {
            withStorage { write("${Environment.DIRECTORY_DOWNLOADS}/$name") { createInDownloads(context, name) } }
        }
    }
    private fun write(shown: String, open: () -> OutputStream?) {
        activity.lifecycleScope.launch {
            try {
                val out = withContext(Dispatchers.IO) { open() } ?: throw FileNotFoundException(shown)
                repo.saveSettingsFile(out, withPassword, appVersion(context))
                toast(context.getString(R.string.settings_file_saved, shown))
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { toast(context.getString(R.string.settings_file_save_failed, errorText(context, e))) }
            finally { busy = false }
        }
    }
    private fun read(open: () -> InputStream?) {
        activity.lifecycleScope.launch {
            try {
                val backup = repo.readSettingsFile(withContext(Dispatchers.IO) { open() } ?: throw FileNotFoundException())
                AlertDialog.Builder(activity).setOnCancelListener { busy = false }.setTitle(context.getString(R.string.settings_file_replace_title))
                    .setMessage(context.getString(R.string.settings_file_replace_text))
                    .setNegativeButton(context.getString(R.string.cancel)) { _, _ -> busy = false }
                    .setPositiveButton(context.getString(R.string.settings_file_replace)) { _, _ ->
                        activity.lifecycleScope.launch {
                            try { repo.restore(backup); toast(context.getString(R.string.settings_file_loaded)); restored() }
                            catch (e: CancellationException) { throw e }
                            catch (e: Exception) { failure(e) }
                            finally { busy = false }
                        }
                    }.show()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { failure(e) }
        }
    }
    private fun failure(error: Throwable) {
        busy = false
        AlertDialog.Builder(activity).setOnCancelListener { busy = false }.setTitle(context.getString(R.string.settings_file_load_failed))
            .setMessage(errorText(context, error)).setPositiveButton(context.getString(R.string.close), null).show()
    }
}

private const val MIME = "application/octet-stream"

/** The name the user gave the file in the document window. */
internal fun displayName(ctx: Context, uri: Uri): String =
    runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty()

/** Only asked on Android 6–9 (maxSdkVersion 28 in the manifest). */
private const val STORAGE = Manifest.permission.WRITE_EXTERNAL_STORAGE

internal fun appVersion(ctx: Context): String =
    @Suppress("DEPRECATION") ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty()

private fun downloadsDir(): File = @Suppress("DEPRECATION") Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

/** Without a document window: a new file in the public Downloads. */
private fun createInDownloads(ctx: Context, name: String): OutputStream? =
    if (Build.VERSION.SDK_INT >= 29) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME)
        }
        ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)?.let(ctx.contentResolver::openOutputStream)
    } else File(downloadsDir().apply { mkdirs() }, name).outputStream()

/**
 * Settings files in Downloads, newest first. ponytail: Android 11+ lists only the files this installation wrote
 * (a reinstall can't see older ones without the document window); add a QR/network transfer (BAK-005) for those boxes.
 */
private fun listDownloads(ctx: Context): List<Pair<String, Uri>> =
    if (Build.VERSION.SDK_INT >= 29) {
        val uri = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        ctx.contentResolver.query(
            uri, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
            "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?", arrayOf("%.$BACKUP_EXTENSION"),
            "${MediaStore.MediaColumns.DATE_MODIFIED} DESC",
        )?.use { c ->
            buildList { while (c.moveToNext()) add(c.getString(1) to ContentUris.withAppendedId(uri, c.getLong(0))) }
        }.orEmpty()
    } else {
        downloadsDir().listFiles { f -> f.name.endsWith(".$BACKUP_EXTENSION") }.orEmpty()
            .sortedByDescending { it.lastModified() }.map { it.name to Uri.fromFile(it) }
    }
