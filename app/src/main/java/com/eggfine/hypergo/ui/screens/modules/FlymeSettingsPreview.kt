package com.eggfine.hypergo.ui.screens.modules

import android.animation.ValueAnimator
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.eggfine.flymex.FlymeCheck
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.FlymeConfig
import com.eggfine.hypergo.hook.core.WindowScene
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.LocalHighlightedItemTitle
import com.eggfine.hypergo.ui.designsystem.hyperGoSearchHighlight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The two slots of Settings/mz_navigation_video_preference, scoped to the mBack override. */
@Composable
internal fun NavigationModes(enabled: Boolean, change: (Boolean) -> Unit) {
    val theme = LocalHyperGoColors.current
    val title = stringResource(R.string.mback_title)
    Column(
        Modifier.fillMaxWidth()
            .hyperGoSearchHighlight(LocalHighlightedItemTitle.current == title)
            .padding(horizontal = 32.dp).padding(top = 28.dp, bottom = 18.dp)
    ) {
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            for (mback in listOf(true, false)) {
                val selected = mback == enabled
                Column(
                    Modifier.weight(1f).selectable(selected, role = Role.RadioButton) { if (!selected) change(mback) },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    NavigationMovie(
                        selected,
                        if (mback) R.raw.flyme_mback_demo else R.raw.flyme_gesture_demo,
                        if (mback) R.drawable.flyme_nav_preview else R.drawable.flyme_native_preview
                    )
                    Text(if (mback) title else stringResource(R.string.fly_system_gesture),
                        Modifier.padding(top = 12.dp, bottom = 12.dp), fontSize = 17.sp, lineHeight = 22.sp,
                        fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                        color = if (!selected) theme.secondaryText else if (LocalIsDarkTheme.current) Color.White else Color.Black)
                    FlymeCheck(selected)
                }
            }
        }
        Text(stringResource(R.string.mback_summary), Modifier.padding(top = 16.dp),
            color = theme.secondaryText, fontSize = 14.sp, lineHeight = 20.sp)
    }
}

/** The drawings have a dark version of their own. It goes by the theme of this app, which need not be that of the phone. */
@Composable
internal fun themedResources(): Resources {
    val context = LocalContext.current
    val resources = LocalResources.current
    val configuration = LocalConfiguration.current
    val night = if (LocalIsDarkTheme.current) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    return remember(context, resources, configuration, night) {
        if (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == night) resources
        else context.createConfigurationContext(Configuration().apply { uiMode = night }).resources
    }
}

@Composable
internal fun themedPicture(@DrawableRes id: Int): ImageBitmap {
    val resources = themedResources()
    return remember(resources, id) { ImageBitmap.imageResource(resources, id) }
}

/** The frames are the phone's original PAG bitmap sequence repackaged as animated WebP. */
@Composable
private fun NavigationMovie(selected: Boolean, @RawRes movie: Int, @DrawableRes cover: Int) {
    val resources = themedResources()
    val run = selected && ValueAnimator.areAnimatorsEnabled()
    val animation by produceState<AnimatedImageDrawable?>(null, run, movie, resources) {
        value = null
        if (run) value = withContext(Dispatchers.IO) {
            runCatching {
                ImageDecoder.decodeDrawable(ImageDecoder.createSource(resources, movie)) as? AnimatedImageDrawable
            }.getOrNull()
        }
    }
    val drawable = animation
    Box(Modifier.widthIn(max = 112.dp).fillMaxWidth().aspectRatio(112f / 226f)) {
        if (drawable != null && run) {
            AndroidView(
                factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.FIT_XY } },
                update = { if (it.drawable !== drawable) it.setImageDrawable(drawable) },
                modifier = Modifier.fillMaxSize(),
                onRelease = { it.setImageDrawable(null) }
            )
            LifecycleResumeEffect(drawable) {
                drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                drawable.start()
                onPauseOrDispose { drawable.stop() }
            }
        } else {
            Image(themedPicture(cover), null, Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
        }
    }
}

/** SystemUITools/scene_list_item_layout. The checkbox and illustration share one touch target. */
@Composable
internal fun SceneChooser(selected: Set<WindowScene>, update: (Set<WindowScene>) -> Unit) {
    val c = LocalHyperGoColors.current
    val group = stringResource(R.string.fly_scenes)
    Column(Modifier.fillMaxWidth().hyperGoSearchHighlight(LocalHighlightedItemTitle.current == group)
        .padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (pair in FlymeConfig.DEFAULT_SCENES.chunked(2)) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (scene in pair) {
                    val check = scene in selected
                    val graphic = when (scene) {
                        WindowScene.SETTINGS -> R.drawable.flyme_scene_settings
                        WindowScene.NOTIFICATION -> R.drawable.flyme_scene_notification
                        WindowScene.LINK -> R.drawable.flyme_scene_link
                        WindowScene.TEXT -> R.drawable.flyme_scene_text
                        WindowScene.SHARE -> R.drawable.flyme_scene_share
                        else -> R.drawable.flyme_scene_recognize
                    }
                    Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp))
                        .background(c.cardSurface)
                        .toggleable(check, role = Role.Checkbox) { update(if (it) selected + scene else selected - scene) }
                        .padding(top = 15.dp, bottom = 18.dp, start = 8.dp, end = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(themedPicture(graphic), null, Modifier.size(60.dp, 108.dp))
                        Text(stringResource(scene.label()), Modifier.widthIn(max = 100.dp).padding(top = 9.dp),
                            color = c.primaryText, fontSize = 13.sp, lineHeight = 17.sp,
                            textAlign = TextAlign.Center, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.weight(1f, fill = false))
                        Spacer(Modifier.height(11.dp))
                        FlymeCheck(check)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
