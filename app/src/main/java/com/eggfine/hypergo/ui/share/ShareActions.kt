package com.eggfine.hypergo.ui.share

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.AliveSettings
import com.eggfine.hypergo.data.BackupAndRestoreHelper
import com.eggfine.hypergo.data.HyperGoPreferences
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.ui.HyperGoPreset
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoUiState
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lets settings out of the app and reads what comes in: codes, pictures, files and backups. It changes no setting;
 * what the user takes over of an [ImportDraft] is up to `HyperGoViewModel.applyImport`.
 */
internal class ShareActions(
    private val app: Application,
    private val scope: CoroutineScope,
    private val localState: MutableStateFlow<HyperGoUiState>,
    private val prefs: HyperGoPreferences,
    private val openSubPage: (HyperGoSubPage) -> Unit,
    private val showMessage: (String) -> Unit
) {
    private val alive get() = AliveSettings.of(app)

    fun exportBackupToUri(uri: Uri) {
        scope.launch {
            // A provider may well be a cloud.
            val res = withContext(Dispatchers.IO) { BackupAndRestoreHelper.exportToUri(app, prefs, uri) }
            val msg = res.fold(
                onSuccess = { count -> HyperGoApp.str(R.string.settings_exported_items, count) },
                onFailure = { e -> HyperGoApp.str(R.string.export_failed, e.message ?: e.javaClass.simpleName) }
            )
            showMessage(msg)
        }
    }

    /** Opens the page to share settings from; [page] is where they belong, `null` offers all of them. */
    fun openShare(page: HyperGoSubPage?) {
        val state = localState.value
        localState.value = state.copy(shareDraft = Sharing.draft(state.config, page, state.lights, alive.designs))
        openSubPage(HyperGoSubPage.SHARE_SETTINGS)
    }

    fun updateShare(draft: ShareDraft) {
        localState.value = localState.value.copy(shareDraft = draft)
    }

    /** The code of what is chosen, for the clipboard. */
    fun shareCode(): String? = localState.value.shareDraft?.let { SharedConfigCodec.encode(Sharing.create(it)) }

    fun shareAsFile() {
        val draft = localState.value.shareDraft ?: return
        val code = shareCode() ?: return
        shareFile("text/plain") { app -> SharedFiles.write(app, draft.name, "txt") { it.writeText(code) } }
    }

    fun shareAsPicture(picture: SharePicture) {
        scope.launch {
            val bitmap = runCatching { picture.toBitmap() }.getOrNull()
                ?: return@launch showMessage(HyperGoApp.str(R.string.share_failed))
            shareFile("image/png") { app ->
                SharedFiles.write(app, picture.name, "png") { file ->
                    file.outputStream().use { bitmap.copy(Bitmap.Config.ARGB_8888, false).compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }
        }
    }

    private fun shareFile(type: String, write: (Application) -> File) {
        scope.launch {
            val file = withContext(Dispatchers.IO) { runCatching { write(app) }.getOrNull() }
            if (file == null || !SharedFiles.share(app, file, type)) showMessage(HyperGoApp.str(R.string.share_failed))
        }
    }

    /** Shows what the settings in [text] would change; nothing is taken over before the user has seen it. */
    fun readShared(text: String?) {
        scope.launch {
            val shared = withContext(Dispatchers.Default) { text?.let(SharedConfigCodec::parse) }
            if (shared == null) return@launch showMessage(HyperGoApp.str(R.string.import_no_code))
            openImport(Sharing.preview(shared, localState.value.config))
        }
    }

    /** The same for a picture with a code, a file with one, or a full backup. */
    fun readSharedFrom(uri: Uri) {
        scope.launch {
            val isPicture = app.contentResolver.getType(uri)?.startsWith("image/") == true
            val text = withContext(Dispatchers.IO) {
                runCatching { if (isPicture) QrCode.read(app, uri) else BackupAndRestoreHelper.readText(app, uri) }.getOrNull()
            }
            val backup = text?.takeIf { it.trimStart().startsWith("{") }?.let(BackupAndRestoreHelper::parse)
            if (backup != null) {
                val stored = prefs.readAllLocalPrefsSnapshot() + (PrefKeys.MODULE_ENABLED to localState.value.moduleEnabled)
                openImport(Sharing.preview(backup, localState.value.config, stored, alive.differs(backup.alive)))
            } else {
                readShared(text)
            }
        }
    }

    /** The same for what [preset] has in store. */
    fun openPreset(preset: HyperGoPreset) {
        val draft = Sharing.preview(preset, localState.value.config)
        if (draft.changes.isEmpty()) showMessage(HyperGoApp.str(R.string.preset_already_applied, HyperGoApp.str(preset.titleRes))) else openImport(draft)
    }

    fun openImport(draft: ImportDraft) {
        localState.value = localState.value.copy(importDraft = draft)
        openSubPage(HyperGoSubPage.IMPORT_SETTINGS)
    }

    fun updateImport(draft: ImportDraft) {
        localState.value = localState.value.copy(importDraft = draft)
    }
}
