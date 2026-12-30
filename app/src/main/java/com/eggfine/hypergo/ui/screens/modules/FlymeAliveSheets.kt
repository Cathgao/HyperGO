package com.eggfine.hypergo.ui.screens.modules

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.flymeui.*
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.*
import com.eggfine.hypergo.ui.designsystem.*
import kotlinx.coroutines.delay

/** All wallpapers that can be changed. */
@Composable
internal fun AliveBaseSheet(show: Boolean, dismiss: () -> Unit, import: () -> Unit, choose: (AliveWallpaper) -> Unit) =
    FlymeSheet(show, stringResource(R.string.alive_make_from), dismiss, gap = 18.dp, foot = 0.dp) {
        val c = LocalHyperGoColors.current
        LazyVerticalGrid(GridCells.Adaptive(72.dp), Modifier.weight(1f, fill = false), contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AliveKnobs.SERIES.forEach { series ->
                item(series.name, { GridItemSpan(maxLineSpan) }) {
                    Text(series.heading(), Modifier.padding(top = 6.dp), color = c.secondaryText, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
                }
                items(AliveCatalog.of(series), { it.id }) { base ->
                    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { dismiss(); choose(base) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        AliveStill(base, 72.dp)
                        Text(stringResource(base.name), Modifier.padding(vertical = 6.dp), color = c.primaryText, fontSize = 12.sp, lineHeight = 16.sp,
                            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f)) { FlymeFootAction(stringResource(R.string.alive_import_short)) { dismiss(); import() } }
            Box(Modifier.weight(1f)) { FlymeFootAction(stringResource(R.string.cancel), dismiss) }
        }
    }

@Composable
internal fun AliveNameSheet(design: AliveDesign?, dismiss: () -> Unit, save: (String) -> Unit) {
    // The old name stays while the sheet goes away.
    var last by remember { mutableStateOf(design) }
    SideEffect { if (design != null) last = design }
    val shown = design ?: last
    var value by remember(shown?.id, shown?.name) { mutableStateOf(shown?.name.orEmpty().let { TextFieldValue(it, TextRange(it.length)) }) }
    val name = AliveDesign.cleanName(value.text)
    val focus = remember { FocusRequester() }
    FlymeSheet(design != null, stringResource(R.string.light_rename), dismiss) {
        LaunchedEffect(Unit) {
            // The window has to be there first.
            delay(150)
            runCatching { focus.requestFocus() }
        }
        FlymePanelInput(value, { if (it.text.length <= AliveDesign.MAX_NAME_LENGTH || it.text.length < value.text.length) value = it }, stringResource(R.string.light_name),
            KeyboardOptions(imeAction = ImeAction.Done), KeyboardActions { if (name.isNotEmpty()) save(name) }, singleLine = true,
            modifier = Modifier.padding(horizontal = 20.dp).focusRequester(focus))
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FlymePanelButton(stringResource(R.string.cancel), dismiss, Modifier.weight(1f), primary = false, destructive = false, enabled = true)
            FlymePanelButton(stringResource(R.string.ok), { save(name) }, Modifier.weight(1f), primary = true, destructive = false, enabled = name.isNotEmpty())
        }
    }
}
