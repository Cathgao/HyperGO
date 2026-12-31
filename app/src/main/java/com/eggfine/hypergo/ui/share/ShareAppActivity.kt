package com.eggfine.hypergo.ui.share

import android.app.Application
import android.content.Context
import android.os.Bundle
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator as M3LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.HyperGoPreferences
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogButton
import com.eggfine.hypergo.ui.designsystem.HyperGoModalDialog
import com.eggfine.hypergo.ui.designsystem.HyperGoTheme
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold

/**
 * Opens the share sheet with the package of an app that was chosen on the home screen. Only the system starts it, see
 * `ShareAppStrategy`. An app in one file goes out at once and nothing of this is seen; the parts of a split one are first
 * put into one file.
 */
class ShareAppActivity : ComponentActivity() {
    private val packing: AppPacking by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = AppPackage.from(intent) ?: return finish()
        if (app.files.any { !it.canRead() }) return finishWith(getString(R.string.share_app_unreadable))
        if (!app.isBundle) {
            share(app, app.files.single())
            return finish()
        }
        packing.start(app)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        setContent { Progress(app) }
        lifecycleScope.launch {
            // Android lets nothing open the share sheet from the background, so it waits for the user to come back.
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                packing.state.collect { state ->
                    when (state) {
                        is Packing.Running -> Unit
                        is Packing.Done -> {
                            if (share(app, state.file)) toast(getString(R.string.share_app_bundle_hint))
                            finish()
                        }
                        is Packing.NoSpace ->
                            finishWith(getString(R.string.share_app_no_space, Formatter.formatShortFileSize(this@ShareAppActivity, state.needed)))
                        Packing.Failed -> finishWith(getString(R.string.share_app_failed))
                    }
                }
            }
        }
    }

    private fun share(app: AppPackage, file: File): Boolean {
        val address = AppFileProvider.addressOf(this, file, app.fileName)
        return SharedFiles.share(this, address, app.fileName, AppFileProvider.typeOf(app.fileName))
            .also { if (!it) toast(getString(R.string.share_app_failed)) }
    }

    private fun toast(text: String) = Toast.makeText(applicationContext, text, Toast.LENGTH_LONG).show()

    private fun finishWith(text: String) {
        toast(text)
        finish()
    }

    @Composable
    private fun Progress(app: AppPackage) {
        val state by packing.state.collectAsStateWithLifecycle()
        val preferences = remember { HyperGoPreferences(this) }
        HyperGoTheme(remember { preferences.readAppearance() }, remember { preferences.themeMode }) {
            // The dialogs of Miuix need its scaffold around them. Here it is only a frame to look through.
            MiuixScaffold(Modifier.fillMaxSize(), containerColor = Color.Transparent) { _ ->
                PackingDialog(app.label, app.files.size, (state as? Packing.Running)?.progress ?: 1f, ::finish)
            }
        }
    }
}

@Composable
internal fun PackingDialog(label: String, count: Int, progress: Float, onCancel: () -> Unit) = HyperGoModalDialog(
    show = true,
    title = stringResource(R.string.share_app_packing, label),
    summary = stringResource(R.string.share_app_packing_summary, count),
    onDismissRequest = onCancel,
    content = {
        if (LocalUiStyle.current == UiStyle.MIUIX) LinearProgressIndicator(progress = progress)
        else M3LinearProgressIndicator({ progress }, Modifier.fillMaxWidth())
    },
    actions = { HyperGoDialogButton(stringResource(R.string.cancel), onCancel, Modifier.weight(1f)) }
)

internal sealed interface Packing {
    data class Running(val progress: Float) : Packing
    data class Done(val file: File) : Packing
    data class NoSpace(val needed: Long) : Packing
    data object Failed : Packing
}

/** Goes on while the activity is made anew, as for a turned screen, and ends when it is closed. */
internal class AppPacking(application: Application) : AndroidViewModel(application) {
    val state = MutableStateFlow<Packing>(Packing.Running(0f))
    private var isStarted = false

    fun start(app: AppPackage) {
        if (isStarted) return
        isStarted = true
        viewModelScope.launch(Dispatchers.IO) {
            val folder = File(Bundles.folder(getApplication()), System.currentTimeMillis().toString())
            var isDone = false
            try {
                Bundles.tidy(getApplication(), Bundles.RECENT)
                folder.mkdirs()
                val needed = app.size + SPARE
                if (folder.usableSpace < needed) {
                    state.value = Packing.NoSpace(needed)
                    return@launch
                }
                val file = File(folder, "app.apks")
                val all = (app.size * 2).coerceAtLeast(1)
                AppPackage.bundle(app.files, file.outputStream()) { read ->
                    ensureActive()
                    state.value = Packing.Running(read.toFloat() / all)
                }
                isDone = true
                state.value = Packing.Done(file)
            } catch (stopped: CancellationException) {
                throw stopped
            } catch (_: Exception) {
                state.value = Packing.Failed
            } finally {
                if (!isDone) folder.deleteRecursively()
            }
        }
    }

    private companion object {
        const val SPARE = 32L shl 20
    }
}

/** The bundles that were put together. The receiver may read one long after the share sheet is gone, so they stay a while. */
internal object Bundles {
    val RECENT = TimeUnit.MINUTES.toMillis(30)
    private val DAY = TimeUnit.DAYS.toMillis(1)

    fun folder(context: Context) = File(context.cacheDir, "shared_apps")

    fun tidy(context: Context, age: Long, now: Long = System.currentTimeMillis()) {
        folder(context).listFiles()?.filter { isOld(it.name, age, now) }?.forEach { it.deleteRecursively() }
    }

    /** By the name, which is the time it was made. One from more than a day ahead is from before the clock was set right. */
    fun isOld(name: String, age: Long, now: Long): Boolean = (name.toLongOrNull() ?: return true) !in now - age..now + DAY

    fun tidyLater(context: Context) {
        if (folder(context).exists()) thread(name = "shared-apps") { runCatching { tidy(context, DAY) } }
    }
}
