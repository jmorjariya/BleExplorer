package com.example.bleexplorer.ui.components

import android.content.ActivityNotFoundException
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import java.io.File

/** Writing an export to the document the user picked. */
@RunWith(AndroidJUnit4::class)
class TextExportTest {

    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** Verifies: an older, longer export is replaced completely, without leaving its tail behind. */
    @Test
    fun exportReplacesALongerFile() {
        val file = folder.newFile("log.txt").apply { writeText("a much longer log from last week") }

        assertTrue(context.writeText(Uri.fromFile(file), "new log"))

        assertEquals("new log", file.readText())
    }

    /** Verifies: a document that cannot be opened is reported as a failure. */
    @Test
    fun missingFolderIsReportedAsFailure() {
        assertFalse(context.writeText(Uri.fromFile(File(folder.root, "missing/log.txt")), "log"))
    }

    /** Verifies: a storage app that provides nothing to write to is reported as a failure. */
    @Test
    fun missingStreamIsReportedAsFailure() {
        Robolectric.setupContentProvider(BrokenStorage::class.java, "broken.storage")

        assertFalse(context.writeText(Uri.parse("content://broken.storage/log.txt"), "log"))
    }

    /** Verifies: a finished export is confirmed. */
    @Test
    fun successfulExportIsConfirmed() {
        val file = folder.newFile("log.txt")

        assertEquals("Log exported", messageAfterExport("line 1", FilePicker(Uri.fromFile(file))))
        assertEquals("line 1", file.readText())
    }

    /** Verifies: a failed export is not mistaken for a finished one. */
    @Test
    fun failedExportIsReported() {
        val picker = FilePicker(Uri.fromFile(File(folder.root, "missing/log.txt")))

        assertEquals("Export failed", messageAfterExport("line 1", picker))
    }

    /** Verifies: an empty log, e.g. after Android restarted the app, is not reported as exported. */
    @Test
    fun emptyLogIsNotReportedAsExported() {
        val picker = FilePicker(Uri.fromFile(folder.newFile("log.txt")))

        assertEquals("Nothing to export", messageAfterExport("", picker))
    }

    /** Verifies: devices without a file picker explain the problem instead of crashing. */
    @Test
    fun missingFilePickerIsReported() {
        assertEquals("No app to save files with", messageAfterExport("line 1", FilePicker(installed = false)))
    }

    /** Verifies: closing the picker is not an error. */
    @Test
    fun cancelledExportSaysNothing() {
        assertNull(messageAfterExport("line 1", FilePicker(chosen = null)))
    }

    /** Exports [text] with the given file picker and returns what the user is told. */
    private fun messageAfterExport(text: String, picker: FilePicker): String? {
        var message: String? = null
        lateinit var export: (String) -> Unit
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                export = rememberLogExport({ text }) { message = it }
            }
        }
        compose.runOnIdle { export("log.txt") }
        if (picker.answers) compose.waitUntil { message != null }
        compose.waitForIdle()
        return message
    }

    /** Stands in for the system's file picker and answers at once. */
    private class FilePicker(chosen: Uri? = null, installed: Boolean = true) : ActivityResultRegistryOwner {
        val answers = chosen != null || !installed
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                if (!installed) throw ActivityNotFoundException()
                dispatchResult(requestCode, chosen)
            }
        }
    }

    /** Accepts every request but never opens a file. */
    class BrokenStorage : ContentProvider() {
        override fun onCreate() = true
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? = null
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
        override fun query(uri: Uri, columns: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor? = null
    }
}
