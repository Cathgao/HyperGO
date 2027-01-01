package com.eggfine.hypergo.ui.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.outgoingFolder
import com.eggfine.hypergo.ui.HomeCategory
import com.eggfine.hypergo.ui.byWholePage
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.preview.CompactStatusBar
import com.eggfine.hypergo.ui.screens.engineering.PageText
import com.eggfine.hypergo.ui.shownPage
import com.eggfine.hypergo.ui.titleInList
import com.google.zxing.common.BitMatrix
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A picture that shows shared settings and has them in it, as a QR code. */
class SharePicture internal constructor(
    val name: String,
    internal val config: ConfigSnapshot,
    internal val showsStatusBar: Boolean,
    internal val lines: List<Pair<String, String>>,
    internal val moreCount: Int,
    internal val code: BitMatrix,
    internal val layer: GraphicsLayer
) {
    suspend fun toBitmap(): Bitmap = layer.toImageBitmap().asAndroidBitmap()
}

private const val MAX_LINES = 7
private val INK = Color(0xFF14181D)
private val SOFT = Color(0xFF5B636D)

/** `null` when the settings do not fit into a QR code. */
@Composable
fun rememberSharePicture(draft: ShareDraft): SharePicture? {
    val layer = rememberGraphicsLayer()
    val resources = LocalResources.current
    val lightNames = draft.lights.filter { it.id in draft.selectedLights }.map { it.name }
    val lightLabel = stringResource(R.string.page_light_workshop)
    val wallpaperNames = draft.wallpapers.filter { it.id in draft.selectedWallpapers }.map { it.name }
    val wallpaperLabel = stringResource(R.string.alive_title)
    val separator = stringResource(R.string.list_separator)
    return remember(draft) {
        val code = QrCode.of(SharedConfigCodec.encode(Sharing.create(draft))) ?: return@remember null
        // One line for each page: many values only say that something is "custom".
        val others = lightNames.size + wallpaperNames.size
        val pages = draft.selected.groupBy { it.shownPage }.toList().takeIf { it.size + others <= MAX_LINES } ?: draft.selected.byWholePage()
        val lines = pages.map { (page, entries) ->
            page.titleInList(resources) to entries.map { it.title(resources) }.distinct().joinToString(separator)
        } + lightNames.map { lightLabel to it } + wallpaperNames.map { wallpaperLabel to it }
        SharePicture(
            name = draft.name,
            config = draft.shown,
            showsStatusBar = draft.selected.any { it.page in HomeCategory.STATUS_BAR.subPages },
            lines = lines.take(MAX_LINES),
            moreCount = (lines.size - MAX_LINES).coerceAtLeast(0),
            code = code,
            layer = layer
        )
    }
}

/** Always light, as a QR code has to be dark on light. Drawn on screen and, at the same time, into the picture. */
@Composable
fun SharePictureCard(picture: SharePicture) {
    Column(
        Modifier
            .width(340.dp)
            .drawWithContent {
                picture.layer.record { this@drawWithContent.drawContent() }
                drawLayer(picture.layer)
            }
            .background(Color(0xFFEAF1F6))
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.fillMaxWidth()) {
            PageText(picture.name.ifBlank { stringResource(R.string.share_picture_title) }, INK, 21.sp, FontWeight.SemiBold)
            if (picture.name.isNotBlank()) PageText(stringResource(R.string.share_picture_title), SOFT, 13.sp)
        }
        if (picture.showsStatusBar) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
            ) {
                for ((background, ink) in listOf(Color.White to Color(0xFF1D1F23), Color(0xFF14171E) to Color.White)) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(background)
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                            .height(38.dp),
                        contentAlignment = Alignment.Center
                    ) { CompactStatusBar(picture.config.statusBar, ink, Modifier.fillMaxWidth()) }
                }
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            for ((title, value) in picture.lines) PageText(stringResource(R.string.setting_group_value, title, value), INK, 13.sp, maxLines = 2)
            if (picture.moreCount > 0) PageText(stringResource(R.string.share_picture_more, picture.moreCount), SOFT, 13.sp)
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White)
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CodeSquares(picture.code)
            PageText(stringResource(R.string.share_picture_hint), SOFT, 12.sp, modifier = Modifier, align = TextAlign.Center)
        }
    }
}

@Composable
internal fun CodeSquares(code: BitMatrix, side: Dp = 268.dp) = Canvas(Modifier.size(side)) {
    // Whole pixels only, so that no square is wider than another.
    val square = (size.width / code.width).toInt().coerceAtLeast(1).toFloat()
    val start = ((size.width - square * code.width) / 2f).toInt().toFloat()
    for (y in 0 until code.height) {
        var x = 0
        while (x < code.width) {
            val from = x
            while (x < code.width && code[x, y]) x++
            if (x > from) drawRect(Color.Black, Offset(start + from * square, start + y * square), Size((x - from) * square, square))
            x++
        }
    }
}

/** Files that leave the app. */
internal object SharedFiles {
    fun write(context: Context, name: String, extension: String, write: (File) -> Unit): File {
        val stamp = SimpleDateFormat("MMdd_HHmm", Locale.US).format(Date())
        val title = name.filter { it.isLetterOrDigit() || it == ' ' || it == '-' }.trim().ifEmpty { stamp }
        return File(outgoingFolder(context), "HyperGO_$title.$extension").apply { delete() }.also(write)
    }

    /**
     * Writes [file] to what the user picked, which the picker has already made.
     *
     * @return the name it has there, which the user may have changed; `null` when it could not be written
     */
    fun save(context: Context, file: File?, target: Uri): String? {
        val resolver = context.contentResolver
        fun <T> ask(column: String, read: (Cursor) -> T): T? = runCatching {
            resolver.query(target, arrayOf(column), null, null, null)?.use { if (it.moveToFirst() && !it.isNull(0)) read(it) else null }
        }.getOrNull()
        val isWritten = writeOrRemove(
            isNew = ask(OpenableColumns.SIZE) { it.getLong(0) } == 0L,
            write = {
                // It may replace a longer file.
                file!!.inputStream().use { from -> resolver.openOutputStream(target, "wt")!!.use { from.copyTo(it) } }
            },
            remove = { DocumentsContract.deleteDocument(resolver, target) }
        )
        return if (isWritten) ask(OpenableColumns.DISPLAY_NAME) { it.getString(0) } ?: file?.name else null
    }

    fun share(context: Context, file: File, type: String): Boolean =
        runCatching { FileProvider.getUriForFile(context, "${context.packageName}.updates", file) }.getOrNull()
            ?.let { share(context, it, file.name, type) } == true

    fun share(context: Context, uri: Uri, name: String, type: String): Boolean = runCatching {
        val send = Intent(Intent.ACTION_SEND)
            .setType(type)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(name, uri)
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}

/** Leaves no empty or half file behind. One that the user wanted to replace is theirs, and is never taken away. */
internal fun writeOrRemove(isNew: Boolean, write: () -> Unit, remove: () -> Unit): Boolean {
    if (runCatching(write).isSuccess) return true
    if (isNew) runCatching(remove)
    return false
}
