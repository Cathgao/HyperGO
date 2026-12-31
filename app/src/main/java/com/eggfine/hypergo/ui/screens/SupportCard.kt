package com.eggfine.hypergo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.screens.engineering.PageText

/** Asks for a star or a donation; when, is up to [com.eggfine.hypergo.data.SupportRequest]. */
@Composable
internal fun SupportCard(onLater: () -> Unit, onDonate: () -> Unit, onStar: () -> Unit) {
    val colors = LocalHyperGoColors.current
    HyperGoCard {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PageText(
                stringResource(R.string.support_request_title), colors.primaryText, 17.sp, FontWeight.Medium,
                Modifier.semantics { heading() }
            )
            PageText(
                stringResource(R.string.support_request_summary), colors.secondaryText, 14.sp,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            CardButtons {
                CardButton(stringResource(R.string.later), onLater)
                CardButton(stringResource(R.string.support_donate), onDonate)
                CardButton(stringResource(R.string.support_star), onStar, isPrimary = true)
            }
        }
    }
}
