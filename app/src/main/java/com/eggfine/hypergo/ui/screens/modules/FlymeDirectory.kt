package com.eggfine.hypergo.ui.screens.modules

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.flymex.*
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.AliveCatalog
import com.eggfine.hypergo.data.FlymePack
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.designsystem.*
import com.eggfine.hypergo.ui.tribute.IconAge
import com.eggfine.hypergo.ui.tribute.SystemApp

@Composable
internal fun FlymeDirectory(
    config: SystemModulesConfig, statusBar: StatusBarConfig, contentPadding: PaddingValues, modifier: Modifier, onOpen: (HyperGoSubPage) -> Unit
) {
    val f = config.flyme
    val mBack = config.gestureNav.mBackEnabled
    HyperGoPageList(contentPadding, modifier) {
        item("fly_tribute") { FlymeTributeCard() }
        item("navigation") {
            HyperGoFlymeSection(stringResource(R.string.fly_group_nav))
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MainTile(HyperGoSubPage.FLYME_MBACK, mBack, Modifier.fillMaxWidth(), onOpen)
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MainTile(HyperGoSubPage.FLYME_HOVER, f.hover, Modifier.weight(1f).fillMaxHeight(), onOpen)
                    MainTile(HyperGoSubPage.FLYME_INDEX, f.index, Modifier.weight(1f).fillMaxHeight(), onOpen)
                }
            }
        }
        item("windows") {
            HyperGoFlymeSection(stringResource(R.string.fly_group_app))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp).height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MainTile(HyperGoSubPage.FLYME_CORNER, f.corners, Modifier.weight(1f).fillMaxHeight(), onOpen)
                MainTile(HyperGoSubPage.FLYME_LIGHT, f.light, Modifier.weight(1f).fillMaxHeight(), onOpen)
            }
            // Those above only open windows. How any window is used and looks is a choice of its own.
            FlymeGroup { Destination(HyperGoSubPage.FLYME_WINDOWS, R.drawable.flyme_ic_options, 0xFF008CFF, onOpen) }
        }
        item("shade") {
            HyperGoFlymeSection(stringResource(R.string.fly_group_shade))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp).height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MainTile(HyperGoSubPage.FLYME_SHADE, statusBar.notifGlyphs || config.notifCc.shadeWallpaper || config.notifCc.shadeCards, Modifier.weight(1f).fillMaxHeight(), onOpen)
                MainTile(HyperGoSubPage.FLYME_CC, config.notifCc.ccFlyme, Modifier.weight(1f).fillMaxHeight(), onOpen)
            }
        }
        item("alive") {
            FlymeGroup {
                AliveEntry(onOpen)
                IconsEntry(onOpen)
                RingsEntry(HyperGoSubPage.FLYME_RINGS, R.string.fly_rings_summary, R.drawable.flyme_bell, onOpen)
                RingsEntry(HyperGoSubPage.FLYME_TONES, R.string.fly_tones_summary, R.drawable.flyme_tone, onOpen)
            }
        }
        item("appearance") {
            FlymeGroup {
                Destination(HyperGoSubPage.FLYME_STYLE, R.drawable.flyme_mz_theme, 0xFF00AFA6, onOpen)
            }
        }
    }
}

@Composable
private fun MainTile(page: HyperGoSubPage, enabled: Boolean, modifier: Modifier, open: (HyperGoSubPage) -> Unit) {
    val colors = LocalHyperGoColors.current
    val name = stringResource(page.titleRes)
    val wide = page == HyperGoSubPage.FLYME_MBACK
    val shape = RoundedCornerShape(10.dp)
    val tile = modifier.clip(shape).background(colors.cardSurface)
        .hyperGoSearchHighlight(LocalHighlightedItemTitle.current == name)
        .clickable(role = Role.Button) { open(page) }
    val label: @Composable () -> Unit = {
        Text(name, color = colors.primaryText, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium,
            maxLines = 3, overflow = TextOverflow.Ellipsis)
        Text(stringResource(if (enabled) R.string.state_on else R.string.state_off),
            color = if (enabled) colors.accent else colors.secondaryText,
            fontSize = 12.sp, lineHeight = 17.sp)
    }
    if (wide) {
        Row(tile.heightIn(min = 90.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { label() }
            FlymeDiagram(page, Modifier.weight(1.15f).height(84.dp))
        }
    } else {
        Column(tile.padding(horizontal = 8.dp).padding(top = 15.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            FlymeDiagram(page, Modifier.fillMaxWidth().height(108.dp))
            Spacer(Modifier.height(9.dp))
            Text(name, color = colors.primaryText, fontSize = 14.sp, lineHeight = 18.sp,
                fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Spacer(Modifier.weight(1f, fill = false))
            Text(stringResource(if (enabled) R.string.state_on else R.string.state_off),
                Modifier.padding(top = 3.dp), color = if (enabled) colors.accent else colors.secondaryText,
                fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}

/** Three wallpapers drawn by their own code next to the name. */
@Composable
private fun AliveEntry(open: (HyperGoSubPage) -> Unit) = Entry(HyperGoSubPage.FLYME_ALIVE, R.string.alive_summary, open) {
    for (id in listOf("cosmic_1", "phoenix_3", "bubble_4")) AliveStill(AliveCatalog.find(id), 42.dp)
}

/** The same app, three times. */
@Composable
private fun IconsEntry(open: (HyperGoSubPage) -> Unit) = Entry(HyperGoSubPage.FLYME_ICONS, R.string.fly_icons_summary, open) {
    val originals = missingPacks(FlymePack.ICONS).isEmpty()
    for (age in listOf(IconAge.TWO, IconAge.FIVE, IconAge.TWELVE)) DeskIcon(age, SystemApp.SETTINGS, 42.dp, originals)
}

/** The bell that Flyme shows with its ringtones, and a bubble for the sounds of notifications. */
@Composable
private fun RingsEntry(page: HyperGoSubPage, @StringRes summary: Int, @DrawableRes icon: Int, open: (HyperGoSubPage) -> Unit) = Entry(page, summary, open) {
    val accent = LocalHyperGoColors.current.accent
    Box(Modifier.size(42.dp).background(accent.copy(.1f), CircleShape), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = accent)
    }
}

@Composable
private fun Entry(page: HyperGoSubPage, @StringRes summary: Int, open: (HyperGoSubPage) -> Unit, pictures: @Composable RowScope.() -> Unit) {
    val colors = LocalHyperGoColors.current
    val name = stringResource(page.titleRes)
    Row(Modifier.fillMaxWidth().hyperGoSearchHighlight(LocalHighlightedItemTitle.current == name)
        .clickable(role = Role.Button) { open(page) }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(name, color = colors.primaryText, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
            Text(stringResource(summary), color = colors.secondaryText, fontSize = 14.sp, lineHeight = 20.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), content = pictures)
    }
}

@Composable
private fun Destination(page: HyperGoSubPage, @DrawableRes icon: Int, tint: Long, open: (HyperGoSubPage) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { open(page) }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = Color(tint))
        Text(stringResource(page.titleRes), Modifier.weight(1f), color = LocalHyperGoColors.current.primaryText,
            fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
        FlymeArrow()
    }
}
