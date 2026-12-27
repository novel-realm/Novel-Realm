package com.novelrealm.mobile.core.designsystem.text

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import com.novelrealm.mobile.core.designsystem.theme.post
import com.novelrealm.mobile.core.designsystem.theme.postWords
import com.novelrealm.mobile.core.designsystem.theme.postMeta
import com.novelrealm.mobile.core.designsystem.theme.postName

enum class NrTextRole(val isHeading: Boolean = false, internal val style: (Typography.() -> TextStyle)? = null) {
    Display(true, { displaySmall }),
    Headline(true, { headlineMedium }),
    Title(true, { titleLarge }),
    Section(true, { titleMedium }),
    Item(style = { titleSmall }),
    Body(style = { bodyLarge }),
    Secondary(style = { bodyMedium }),
    Detail(style = { bodySmall }),
    Label(style = { labelLarge }),
    Meta(style = { labelMedium }),
    Subhead(true, { headlineSmall }),
    Caption(style = { labelSmall }),
    Header,
    Post(style = { post }),
    PostName(style = { postName }),
    PostWords(style = { postWords }),
    PostMeta(style = { postMeta }),
    Inherit,
}
