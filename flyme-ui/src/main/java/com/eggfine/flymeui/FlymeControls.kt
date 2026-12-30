package com.eggfine.flymeui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A page with its title bar. [actions] are in the menu behind the three dots, [bottomBar] stays above the keyboard. */
@Composable
fun FlymeScaffold(
    title: String,
    back: () -> Unit,
    actions: List<FlymeMenuItem> = emptyList(),
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues, Modifier) -> Unit
) {
    val c = LocalFlymeColors.current
    val icons = LocalFlymeIcons.current
    val texts = LocalFlymeTexts.current
    var menu by remember { mutableStateOf(false) }
    val toasts = remember { FlymeToasts() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Scaffold(
        containerColor = c.pageBackground,
        topBar = {
            Row(
                Modifier.fillMaxWidth().background(c.pageBackground).statusBarsPadding()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .padding(horizontal = 8.dp).heightIn(min = 64.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BarIcon(back) {
                    Icon(painterResource(icons.back), texts.back,
                        Modifier.size(24.dp).scale(if (rtl) -1f else 1f, 1f), tint = c.primaryText)
                }
                Text(title, Modifier.weight(1f).padding(start = 2.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), color = c.primaryText,
                    fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 26.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (actions.isNotEmpty()) Box {
                    BarIcon({ menu = true }) {
                        Icon(painterResource(icons.more), texts.more, Modifier.size(12.dp, 24.dp),
                            tint = if (menu) c.primaryText.copy(.2f) else c.primaryText)
                    }
                    FlymeMenu(menu, texts.more, actions) { menu = false }
                }
            }
        },
        bottomBar = {
            if (bottomBar != null) Box(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) { bottomBar() }
        }
    ) { padding ->
        CompositionLocalProvider(LocalFlymeToasts provides toasts) {
            Box {
                content(padding, Modifier.fillMaxSize())
                FlymeToastHost(toasts)
            }
        }
    }
}

/** 48 dp to touch around an icon that starts 20 dp from the edge. */
@Composable
private fun BarIcon(click: () -> Unit, icon: @Composable () -> Unit) {
    Box(Modifier.size(48.dp).flymeIconLayer().clickable(remember { MutableInteractionSource() }, FlymeIconPress,
        role = Role.Button, onClick = click), contentAlignment = Alignment.Center) { icon() }
}

/** Rows on one card. The next card or header follows after 16 dp. */
@Composable
fun FlymeGroup(content: @Composable ColumnScope.() -> Unit) {
    val card = remember { FlymeCard() }
    CompositionLocalProvider(LocalFlymeCard provides card) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)
            .clip(RoundedCornerShape(10.dp)).background(LocalFlymeColors.current.cardSurface)
            .onPlaced { card.place = it }.padding(vertical = FlymeCardEdge), content = content)
    }
}

@Composable
fun FlymeSection(label: String) {
    Text(label, modifier = Modifier.padding(start = 32.dp, end = 20.dp, top = 18.dp, bottom = 8.dp)
        .then(LocalFlymeRowModifier.current(label)),
        color = LocalFlymeColors.current.secondaryText, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun FlymeRow(
    title: String,
    summary: String?,
    interaction: Modifier,
    trailing: @Composable () -> Unit
) {
    val c = LocalFlymeColors.current
    Row(Modifier.fillMaxWidth()
        .then(LocalFlymeRowModifier.current(title))
        .then(interaction).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.primaryText, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
            if (!summary.isNullOrBlank()) Text(summary, color = c.secondaryText, fontSize = 14.sp, lineHeight = 20.sp)
        }
        trailing()
    }
}

@Composable
fun FlymeToggle(title: String, summary: String? = null, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val c = LocalFlymeColors.current
    val tones = LocalFlymeTones.current
    val view = LocalView.current
    val travel = with(LocalDensity.current) { 18.dp.toPx() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val slide by animateFloatAsState(if (checked) 1f else 0f,
        spring(dampingRatio = if (checked) .81f else .69f, stiffness = 570f), label = "Flyme switch")
    var drag by remember { mutableStateOf<Float?>(null) }
    val change: (Boolean) -> Unit = { next ->
        if (next != checked) {
            view.performHapticFeedback(if (next) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF)
            onCheckedChange(next)
        }
    }
    FlymeRow(title, summary, Modifier.toggleable(checked, role = Role.Switch, onValueChange = change)) {
        val position = drag ?: slide
        Box(
            Modifier.size(40.dp, 22.dp).background(androidx.compose.ui.graphics.lerp(
                tones.mark, c.accent, position.coerceIn(0f, 1f)), CircleShape)
                .draggable(
                    state = rememberDraggableState { delta -> drag = ((drag ?: slide) + delta / travel).coerceIn(0f, 1f) },
                    orientation = Orientation.Horizontal, reverseDirection = rtl,
                    onDragStopped = { speed ->
                        val at = drag ?: slide
                        drag = null
                        change(if (kotlin.math.abs(speed) > travel * 8f) speed > 0 else at > .5f)
                    }
                ).padding(4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Spacer(Modifier.offset(x = 18.dp * position).size(14.dp).background(tones.onBrand, CircleShape))
        }
    }
}

/** Leads on to something. The current value, where there is one, stands below the title. */
@Composable
fun FlymeAction(
    title: String,
    summary: String? = null,
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) = FlymeRow(title, summary, if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (trailingContent != null) trailingContent() else if (onClick != null) FlymeArrow()
    }
}

@Composable
fun FlymeArrow() = Icon(
    painterResource(LocalFlymeIcons.current.next), null, Modifier.size(24.dp), LocalFlymeTones.current.strong
)

/** The current value stands below the title, as on every list preference. */
@Composable
fun FlymeChoice(
    title: String, options: List<String>, selectedIndex: Int, shown: String? = options.getOrNull(selectedIndex), again: Boolean = false,
    onSelectedIndexChange: (Int) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    FlymeRow(title, shown, Modifier.clickable { open = true }) {
        Icon(painterResource(LocalFlymeIcons.current.choice), null, Modifier.size(24.dp), LocalFlymeTones.current.strong)
    }
    FlymeChoiceSheet(open, title, options, selectedIndex, { open = false }, again, onSelectedIndexChange)
}
