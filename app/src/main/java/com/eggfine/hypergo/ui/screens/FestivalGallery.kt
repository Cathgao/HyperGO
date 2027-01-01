package com.eggfine.hypergo.ui.screens

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.Appearance
import com.eggfine.hypergo.data.Festival
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.ModuleStatus
import com.eggfine.hypergo.ui.designsystem.HyperGoBottomSheet
import com.eggfine.hypergo.ui.designsystem.HyperGoSegmentedTabs
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.LocalIsOnLight
import com.eggfine.hypergo.ui.festive.Festivity
import com.eggfine.hypergo.ui.festive.LocalFestivity
import com.eggfine.hypergo.ui.festive.LocalSnowField
import com.eggfine.hypergo.ui.festive.SnowyPage
import com.eggfine.hypergo.ui.festive.catchesSnow
import com.eggfine.hypergo.ui.festive.festivalTouch
import com.eggfine.hypergo.ui.festive.rememberFestivity
import com.eggfine.hypergo.ui.light.Light
import com.eggfine.hypergo.ui.light.LightLook
import com.eggfine.hypergo.ui.light.LightPlace
import com.eggfine.hypergo.ui.light.LightScene
import com.eggfine.hypergo.ui.light.LocalLightCovered
import com.eggfine.hypergo.ui.nameSaver
import java.time.LocalDate
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val celebrations = listOf(Festival.BIRTHDAY, Festival.DEVELOPER_BIRTHDAY, Festival.ANNIVERSARY).let { birthdays ->
    birthdays + Festival.entries.filter { it.term < 0 && it !in birthdays }
}
private val terms = (0..23).map { index ->
    when (index) {
        6 -> Festival.QINGMING
        23 -> Festival.SOLSTICE
        else -> Festival.entries.first { it.term == index }
    }
}

@Composable
private fun Festival.label() = stringResource(titleRes).substringBefore('，')

/** An isolated stage: no changes to the clock, module status, birthday or automatic selection. */
@Composable
internal fun FestivalGallery(state: HyperGoUiState, dismiss: () -> Unit) {
    var selected by rememberSaveable(stateSaver = nameSaver(Festival.SPRING_FESTIVAL)) { mutableStateOf(state.today ?: Festival.SPRING_FESTIVAL) }
    var showTerms by rememberSaveable { mutableStateOf(selected.term >= 0) }
    val days = if (showTerms) terms else celebrations
    val index = days.indexOf(selected)
    var replay by remember(selected) { mutableIntStateOf(0) }
    val colors = LocalHyperGoColors.current
    val window = LocalWindowInfo.current.containerSize
    val height = with(LocalDensity.current) { window.height.toDp() }
    val locale = LocalConfiguration.current.locales[0]
    val compactNames = locale.language in listOf("zh", "ja", "ko")
    val columns = if (compactNames && LocalDensity.current.fontScale < 1.4f) 3 else 2
    val rowHeight = (if (compactNames) 48.dp else 54.dp) * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    val rows = ((height.value - 433f) / (rowHeight.value + 8)).toInt().coerceIn(1, 4)
    val grid = key(showTerms, columns) {
        rememberLazyGridState(initialFirstVisibleItemIndex = (index / columns * columns).coerceAtLeast(0))
    }
    val today = remember { LocalDate.now() }
    val monthDay = remember(locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale)
    }
    HyperGoBottomSheet(show = true, title = stringResource(R.string.festive_gallery), onDismiss = dismiss) {
        val next by produceState(emptyMap<Festival, ClosedRange<LocalDate>>(), today) {
            value = withContext(Dispatchers.Default) { Festival.previewDates(today) }
        }
        val dateLabel = when (selected) {
            Festival.BIRTHDAY -> state.birthday?.format(monthDay)
            Festival.DEVELOPER_BIRTHDAY -> MonthDay.of(8, 11).format(monthDay)
            else -> next[selected]?.let { period ->
                val start = period.start.format(monthDay)
                if (period.start == period.endInclusive) start else "$start – ${period.endInclusive.format(monthDay)}"
            }
        }
        val material = state.uiStyle == UiStyle.NATIVE
        val season = rememberFestivity(selected, replay = replay)
        val countdown = selected == Festival.NEW_YEAR
        LaunchedEffect(season, selected) {
            if (season == null) return@LaunchedEffect
            season.capy.inGallery = true
            if (selected == Festival.ANNIVERSARY) {
                val nextYear = if (MonthDay.from(today) > MonthDay.of(12, 19)) today.year + 1 else today.year
                season.number = (nextYear - 2026).coerceAtLeast(1)
            }
            delay(240)
            season.isRaised = true
            if (countdown && replay > 0) {
                delay(800)
                for (second in 10 downTo 1) {
                    season.number = second
                    delay(1000)
                }
                season.number = 0
            }
        }
        CompositionLocalProvider(
            LocalLightCovered provides false,
            LocalIsOnLight provides false,
            LocalFestivity provides season
        ) {
            Box(
                Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 16.dp)
                    .widthIn(max = if (height < 500.dp) 270.dp else 430.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(if (material) 28.dp else 22.dp))
                    .background(if (material) MaterialTheme.colorScheme.primaryContainer else colors.cardSurface)
            ) {
                key(season) { GalleryStage(selected, season, state.appearance, dateLabel) }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { selected = days[(index + days.size - 1) % days.size] }) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.festive_before), tint = colors.primaryText)
            }
            TextButton(onClick = { replay++ }) {
                Icon(Icons.Rounded.Replay, null, Modifier.size(18.dp))
                Text(
                    stringResource(if (countdown) R.string.festive_countdown else R.string.festive_replay),
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
            IconButton(onClick = { selected = days[(index + 1) % days.size] }) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.festive_after), tint = colors.primaryText)
            }
        }
        HyperGoSegmentedTabs(
            listOf(stringResource(R.string.festive_section), stringResource(R.string.festive_terms)),
            selectedIndex = if (showTerms) 1 else 0
        ) { tab ->
            if (showTerms != (tab == 1)) {
                showTerms = tab == 1
                selected = if (showTerms) terms.first() else celebrations.first()
            }
        }
        LaunchedEffect(selected, showTerms) {
            if (index >= 0 && grid.layoutInfo.visibleItemsInfo.none {
                    it.index == index && it.offset.y >= 0 &&
                        it.offset.y + it.size.height <= grid.layoutInfo.viewportEndOffset
                }
            ) {
                grid.scrollToItem(index / columns * columns)
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = grid,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                .height(rowHeight * rows + 8.dp * (rows - 1))
        ) {
            items(days, key = { it.art }) { day ->
                val active = day == selected
                Box(
                    Modifier.clip(RoundedCornerShape(14.dp))
                        .background(if (active) colors.accent else colors.primaryText.copy(alpha = .055f))
                        .selectable(active, role = Role.RadioButton, onClick = { selected = day })
                        .height(rowHeight).padding(horizontal = 6.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        day.label(), color = if (active) colors.onAccent else colors.primaryText,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = 14.sp, lineHeight = 17.sp, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GalleryStage(day: Festival, season: Festivity?, appearance: Appearance, date: String?) {
    val dark = LocalIsDarkTheme.current
    val material = appearance.theme.uiStyle == UiStyle.NATIVE
    val color = if (material) MaterialTheme.colorScheme.onPrimaryContainer else LocalHyperGoColors.current.primaryText
    val title = day.label()
    val hint = when (day.takeUnless { season?.opened == true }) {
        Festival.DEVELOPER_BIRTHDAY -> stringResource(R.string.festive_open_hint)
        Festival.APRIL_FOOLS -> stringResource(R.string.festive_flip_hint)
        Festival.PERSEIDS, Festival.GEMINIDS -> stringResource(R.string.festive_star_hint)
        else -> if (day.greetingRes != 0) stringResource(day.greetingRes).removePrefix("$title，") else null
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Leave room for tall props (the tassel under 福, the kite and the party hat).
        val floor = if (maxWidth > 280.dp) 64.dp else 48.dp
        val h = (maxWidth * .50f + floor).coerceAtLeast(170.dp)
        val mark = maxWidth * .41f
        SnowyPage(season, rememberScrollState(), Modifier.fillMaxWidth().height(h)) {
            Box(Modifier.fillMaxWidth().height(h).festivalTouch(season)) {
                if (material) {
                    MaterialWeather(season)
                    StatusShape(
                        ModuleStatus.ACTIVE, MaterialShapes.Cookie12Sided.toShape(),
                        MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary,
                        Modifier.align(Alignment.CenterEnd).padding(end = 10.dp, bottom = floor - 10.dp).size(mark)
                    )
                } else if (season != null) {
                    val look = remember(appearance, season, season.isRaised, dark) {
                        LightLook.of(
                            appearance.effect, LightPlace.CARD, LightScene.STATUS, ModuleStatus.ACTIVE,
                            dark, appearance.custom, season, season.isRaised
                        )
                    }
                    val field = LocalSnowField.current
                    val tree = remember(look) { if (day.isTree) look.tree() else null }
                    Light(
                        look, Modifier.matchParentSize().onGloballyPositioned {
                            if (tree != null) field?.placeTree(tree, it)
                        }, festivity = season
                    )
                }
                Column(
                    Modifier.align(Alignment.CenterStart).fillMaxWidth(.54f).padding(start = 19.dp, bottom = floor - 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (date != null) Text(
                        date, fontSize = 13.sp, color = color.copy(alpha = .68f),
                        lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    BasicText(
                        title, style = TextStyle(color = color, fontSize = 26.sp, fontWeight = FontWeight.Bold),
                        autoSize = TextAutoSize.StepBased(14.sp, 26.sp, 1.sp), maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    if (hint != null && hint != title) Text(
                        hint, fontSize = 14.sp, color = color.copy(alpha = .82f),
                        lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
                if (day.hasCapy) Spacer(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(16.dp)
                        .background(color.copy(alpha = .035f)).catchesSnow()
                )
            }
        }
    }
}
