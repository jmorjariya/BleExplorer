package com.example.bleexplorer.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "TextExport"

/**
 * Saves a log as a text file wherever the user chooses.
 *
 * @param text produces the content, once a file has been chosen.
 * @param onResult receives a message that says whether it worked.
 * @return opens the file picker with the given name as a suggestion.
 */
@Composable
fun rememberLogExport(text: () -> String, onResult: suspend (String) -> Unit): (String) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            // Empty when Android restarted the app while the picker was open.
            val content = text()
            scope.launch {
                val message = when {
                    content.isEmpty() -> "Nothing to export"
                    withContext(Dispatchers.IO) { context.writeText(uri, content) } -> "Log exported"
                    else -> "Export failed"
                }
                onResult(message)
            }
        }
    return { fileName ->
        try {
            picker.launch(fileName)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No file picker", e)
            scope.launch { onResult("No app to save files with") }
        }
    }
}

/**
 * Replaces the content of a document the user picked.
 *
 * @param uri target document.
 * @param text new content.
 * @return `false` when the document could not be written.
 */
internal fun Context.writeText(uri: Uri, text: String): Boolean = runCatching {
    // "wt" also drops the rest of a longer file. There is no stream when the storage app fails.
    checkNotNull(contentResolver.openOutputStream(uri, "wt")) { "No stream to write to" }
        .use { it.write(text.toByteArray()) }
}.onFailure { Log.w(TAG, "Could not write the export", it) }.isSuccess
