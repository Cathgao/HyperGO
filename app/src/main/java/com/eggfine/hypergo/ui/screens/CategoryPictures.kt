package com.eggfine.hypergo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.ui.HomeCategory
import com.eggfine.hypergo.ui.designsystem.HyperGoMiuixIcons
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** The categories that change something one can point at have a picture of it. */
internal val HomeCategory.picture: (@Composable () -> Unit)?
    get() = when (this) {
        HomeCategory.STATUS_BAR -> { -> StatusBarPicture() }
        HomeCategory.HYPERISLAND -> { -> IslandPicture() }
        HomeCategory.HOME_GESTURES -> { -> HomeScreenPicture() }
        HomeCategory.NOTIF_CONTROL_CENTER -> { -> ControlCenterPicture() }
        else -> null
    }

@Composable
private fun StatusBarPicture() = PhoneEdge(isTop = true) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 13.dp, end = 10.dp, top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("12:30", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.weight(1f))
        Symbol(HyperGoMiuixIcons.SignalStrength, 15.dp)
        Symbol(HyperGoMiuixIcons.Wlan, 17.dp)
        Symbol(HyperGoMiuixIcons.Battery, 20.dp)
    }
}

@Composable
private fun IslandPicture() = PhoneEdge(isTop = true) {
    // The island is black on the phone too, in light and in dark mode.
    Row(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 7.dp)
            .size(96.dp, 25.dp)
            .background(Color(0xFF0A1216), RoundedCornerShape(13.dp))
            .padding(start = 6.dp, end = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(17.dp)
                .background(Color(0xFF2C7FA0), RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center
        ) { Symbol(HyperGoMiuixIcons.Music, 13.dp, Color.White) }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(6, 11, 8, 12, 5).forEach { height ->
                Spacer(Modifier.size(2.5.dp, height.dp).background(Color(0xFF6FE0C8), RoundedCornerShape(2.dp)))
            }
        }
    }
}

@Composable
private fun HomeScreenPicture() = PhoneEdge(isTop = false) {
    Row(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        listOf(HyperGoMiuixIcons.Phone, HyperGoMiuixIcons.Messages, HyperGoMiuixIcons.Compass, HyperGoMiuixIcons.Camera)
            .forEach { icon ->
                Box(
                    modifier = Modifier
                        .size(25.dp)
                        .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.09f), RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.Center
                ) { Symbol(icon, 16.dp) }
            }
    }
    Spacer(
        Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 5.dp)
            .size(52.dp, 3.5.dp)
            .background(MiuixTheme.colorScheme.onSurface, RoundedCornerShape(2.dp))
    )
}

@Composable
private fun ControlCenterPicture() = PhoneEdge(isTop = true) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .padding(top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        listOf(
            HyperGoMiuixIcons.Wlan to true,
            HyperGoMiuixIcons.Bluetooth to true,
            HyperGoMiuixIcons.Brightness to false
        ).forEach { (icon, isOn) ->
            val colors = MiuixTheme.colorScheme
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp)
                    .background(
                        if (isOn) colors.primary else colors.onSurface.copy(alpha = 0.09f),
                        RoundedCornerShape(11.dp)
                    ),
                contentAlignment = Alignment.Center
            ) { Symbol(icon, 18.dp, if (isOn) colors.onPrimary else colors.onSurface) }
        }
    }
}

@Composable
private fun Symbol(icon: ImageVector, size: Dp, tint: Color = MiuixTheme.colorScheme.onSurface) {
    Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(size))
}

/** The upper or lower edge of a phone, fading out towards its middle. */
@Composable
private fun PhoneEdge(isTop: Boolean, content: @Composable BoxScope.() -> Unit) {
    val rim = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.24f)
    // A picture: neither the text size nor the direction of the language changes it.
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Ltr,
        LocalDensity provides Density(LocalDensity.current.density, 1f)
    ) {
        Box(
            modifier = Modifier
                // On a tablet it stays as wide as a phone looks.
                .widthIn(max = 200.dp)
                .fillMaxWidth()
                .height(54.dp)
                .clearAndSetSemantics {}
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    val line = 1.5.dp.toPx()
                    val corner = 20.dp.toPx()
                    clipRect {
                        drawRoundRect(
                            color = rim,
                            topLeft = Offset(line / 2, if (isTop) line / 2 else -corner * 2),
                            size = Size(size.width - line, size.height + corner * 2 - line / 2),
                            cornerRadius = CornerRadius(corner),
                            style = Stroke(line)
                        )
                    }
                    drawContent()
                    drawRect(
                        brush = if (isTop) {
                            Brush.verticalGradient(0.64f to Color.Black, 1f to Color.Transparent)
                        } else {
                            Brush.verticalGradient(0f to Color.Transparent, 0.36f to Color.Black)
                        },
                        blendMode = BlendMode.DstIn
                    )
                },
            content = content
        )
    }
}
