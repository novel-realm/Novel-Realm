package com.novelrealm.mobile.feature.profile.alerts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.novelrealm.client.model.FollowAlerts
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrOutlinedIconButton
import com.novelrealm.mobile.core.designsystem.icon.NrGlyphs
import com.novelrealm.mobile.core.designsystem.motion.platformMotion
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetPresence

@Composable
internal fun ProfileBell(name: String, level: FollowAlerts?, busy: Boolean, select: (FollowAlerts) -> Unit) {
    val motion = platformMotion()
    val off = level == FollowAlerts.OFF
    val label = stringResource(R.string.profile_alerts_change_description, name)
    val icon = if (off) NrGlyphs.AlertsOff else NrGlyphs.AlertsOn
    val status = if (busy || level == null) NrButtonStatus.Disabled else NrButtonStatus.Ready

    AnimatedVisibility(level != null,
        enter = expandHorizontally(motion.popSpring()) + scaleIn(motion.popSpring()) + fadeIn(motion.effect()),
        exit = shrinkHorizontally(motion.popSpring()) + fadeOut(motion.effect())) {
        var choosing by rememberSaveable { mutableStateOf(false) }
        val current = level?.alertTitle()?.let { stringResource(it) }

        NrOutlinedIconButton(NrIconButtonSpec(label, icon, state = status), { choosing = true },
            Modifier.semantics { current?.let { stateDescription = it } })

        NrSheetPresence(level.takeIf { choosing }, { choosing = false }) { shown, exit ->
            AlertsSheet(name, shown, exit) {
                exit.close()
                select(it)
            }
        }
    }
}
