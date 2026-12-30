package com.eggfine.hypergo.ui.screens.modules

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.flymeui.*
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.*
import com.eggfine.hypergo.data.BackupAndRestoreHelper
import com.eggfine.hypergo.ui.designsystem.*
import com.eggfine.hypergo.ui.share.CodeSquares
import com.eggfine.hypergo.ui.share.QrCode
import com.eggfine.hypergo.ui.share.SharedConfig
import com.eggfine.hypergo.ui.share.SharedConfigCodec
import com.eggfine.hypergo.ui.share.SharedFiles
import com.google.zxing.common.BitMatrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val INK = Color(0xFF14181D)
private val SOFT = Color(0xFF5B636D)

/** Passes a wallpaper of the user on, as a code or as a picture that has the code in it. */
@Composable
internal fun AliveShareSheet(design: AliveDesign?, dismiss: () -> Unit) {
    // Stays the same while the sheet goes away.
    var last by remember { mutableStateOf(design) }
    SideEffect { if (design != null) last = design }
    val shown = design ?: last
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = flymeToast()
    FlymeSheet(design != null, stringResource(R.string.run_share), dismiss, gap = 14.dp, toasts = true) {
        if (shown == null) return@FlymeSheet
        val code = remember(shown) { SharedConfigCodec.encode(SharedConfig(name = shown.name, wallpapers = listOf(shown))) }
        val squares = remember(code) { QrCode.of(code) }
        val layer = rememberGraphicsLayer()
        val stills = AliveScene.entries.map { still(shown, it) }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Card(shown, stills, squares, layer)
        }
        val notes = listOfNotNull(
            // The card shows the photo, but the code does not have it.
            if (shown.series == AliveSeries.PHOTO) stringResource(R.string.alive_share_photo) else stringResource(R.string.share_without_files).takeIf { shown.hasFiles },
            stringResource(R.string.share_too_long).takeIf { squares == null }
        )
        if (notes.isNotEmpty()) Text(notes.joinToString("\n"), Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 10.dp),
            color = LocalHyperGoColors.current.secondaryText, fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FlymePanelButton(stringResource(R.string.share_copy_code), {
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(shown.name, code))
                dismiss()
                toast(R.string.share_code_copied, true)
            }, Modifier.weight(1f), primary = false, destructive = false, enabled = true)
            // The picture is only complete once the wallpaper has drawn all three.
            FlymePanelButton(stringResource(R.string.alive_share_picture), {
                scope.launch {
                    val done = runCatching { share(context, shown.name, layer) }.getOrDefault(false)
                    if (done) dismiss() else toast(R.string.share_failed, false)
                }
            }, Modifier.weight(1f), primary = true, destructive = false, enabled = squares != null && stills.all { it != null })
        }
    }
}

@Composable
private fun still(design: AliveDesign, scene: AliveScene): Bitmap? {
    val context = LocalContext.current
    val (w, h) = with(LocalDensity.current) { SHOT.roundToPx() to (SHOT * TALL).roundToPx() }
    return produceState<Bitmap?>(null, design, scene, w) { value = AliveSnapshots.take(context, design.wallpaper(), scene, false, w, h) }.value
}

/** Always light, as a QR code has to be dark on light. What is on the screen is also what goes into the picture. */
@Composable
private fun Card(design: AliveDesign, stills: List<Bitmap?>, code: BitMatrix?, layer: GraphicsLayer) {
    Column(Modifier.width(300.dp).clip(RoundedCornerShape(12.dp)).drawWithContent {
        layer.record { this@drawWithContent.drawContent() }
        drawLayer(layer)
    }.background(Color(0xFFF1F3F6)).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(design.wallpaper().title(), Modifier.fillMaxWidth(), color = INK, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(stringResource(R.string.alive_title), Modifier.fillMaxWidth(), color = SOFT, fontSize = 13.sp, lineHeight = 18.sp)
        Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            stills.forEach { picture ->
                Box(Modifier.size(SHOT, SHOT * TALL).clip(RoundedCornerShape(10.dp)).background(Color(0xFFDDE1E6))) {
                    if (picture != null) Image(remember(picture) { picture.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
        }
        if (code != null) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.White).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            CodeSquares(code, 236.dp)
            Text(stringResource(R.string.alive_share_hint), Modifier.padding(top = 10.dp), color = SOFT, fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center)
        }
    }
}

private suspend fun share(context: Context, name: String, layer: GraphicsLayer): Boolean {
    val picture = layer.toImageBitmap().asAndroidBitmap()
    val file = withContext(Dispatchers.IO) {
        SharedFiles.write(context, name, "png") { file ->
            file.outputStream().use { picture.copy(Bitmap.Config.ARGB_8888, false).compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    return SharedFiles.share(context, file, "image/png")
}

/** Asks where a wallpaper of somebody else comes from, and hands over what is in it. */
@Composable
internal fun AliveImportSheet(show: Boolean, dismiss: () -> Unit, found: (List<AliveDesign>) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun read(text: suspend () -> String?) = scope.launch {
        found(withContext(Dispatchers.IO) { runCatching { text()?.let(SharedConfigCodec::parse)?.wallpapers }.getOrNull().orEmpty() })
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) read { textIn(context, uri) } }
    FlymeActionSheet(show, stringResource(R.string.alive_import_wallpaper), listOf(
        FlymeMenuItem(stringResource(R.string.import_paste)) {
            val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
            val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
            read { text }
            Unit
        },
        FlymeMenuItem(stringResource(R.string.import_open)) { picker.launch(arrayOf("*/*")) }
    ), dismiss)
}

private fun textIn(context: Context, uri: Uri): String? =
    if (context.contentResolver.getType(uri)?.startsWith("image/") == true) QrCode.read(context, uri) else BackupAndRestoreHelper.readText(context, uri)

private val SHOT = 84.dp
private const val TALL = 2.16f
