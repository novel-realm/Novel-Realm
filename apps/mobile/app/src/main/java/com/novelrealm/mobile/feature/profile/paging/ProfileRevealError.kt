package com.novelrealm.mobile.feature.profile.paging

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.error.toUiText

/** Why the last tap on a veil could not lift it, next to that veil, which a new tap asks again; nothing otherwise. */
@Composable
internal fun ProfileRevealError(error: ApiResult.Error?, modifier: Modifier = Modifier,
    role: NrTextRole = NrTextRole.Secondary) {
    if (error != null) NrText(role, error.toUiText().resolve(), modifier,
        NrTextOptions(overflow = TextOverflow.Ellipsis))
}
