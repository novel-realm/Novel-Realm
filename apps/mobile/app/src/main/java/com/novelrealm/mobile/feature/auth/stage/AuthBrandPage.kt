package com.novelrealm.mobile.feature.auth.stage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.brand.NrBrandLockup
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme

/** What the app opens on without a session: the brand in the middle of the page, and the way to each form under it. */
@Composable
internal fun AuthBrandPage(onOpen: (AuthPage) -> Unit, modifier: Modifier = Modifier) {
    val button = Modifier.fillMaxWidth().height(NrSize.field)

    Column(modifier.fillMaxSize().padding(NrSpace.xxl), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.Center) {
            NrBrandLockup(stringResource(R.string.auth_tagline), Modifier.fillMaxWidth())
        }

        Column(Modifier.widthIn(max = NrLayout.formWidth).padding(top = NrSpace.xxl),
            Arrangement.spacedBy(NrSpace.md)) {
            NrButton(NrButtonSpec(stringResource(R.string.auth_create_account_label)), { onOpen(AuthPage.SignUp) },
                button)
            NrButton(NrButtonSpec(stringResource(R.string.auth_login_label), NrButtonKind.Secondary),
                { onOpen(AuthPage.SignIn) }, button)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AuthBrandPagePreview() {
    NovelRealmTheme { AuthBrandPage(onOpen = {}) }
}
