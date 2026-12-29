package com.novelrealm.mobile.core.designsystem.count

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class CompactCountTest {

    @Test
    fun aCountStaysWholeBelowAThousandThenShortensTheFrenchWay() {
        assertEquals(UiText.Plural(R.plurals.ui_action_thousand_count, 1, listOf("1.2")),
            compactCount(1_250, Locale.US))
        assertEquals(UiText.Raw("0"), compactCount(0, Locale.FRANCE))
        assertEquals(UiText.Raw("999"), compactCount(999, Locale.FRANCE))
        assertEquals(UiText.Plural(R.plurals.ui_action_thousand_count, 1, listOf("1")),
            compactCount(1_000, Locale.FRANCE))
        assertEquals(UiText.Plural(R.plurals.ui_action_thousand_count, 1, listOf("1,2")),
            compactCount(1_250, Locale.FRANCE))
        assertEquals(UiText.Plural(R.plurals.ui_action_thousand_count, 12, listOf("12")),
            compactCount(12_400, Locale.FRANCE))
        assertEquals(UiText.Plural(R.plurals.ui_action_thousand_count, 999, listOf("999")),
            compactCount(999_999, Locale.FRANCE))
        assertEquals(UiText.Plural(R.plurals.ui_action_million_count, 1, listOf("1,2")),
            compactCount(1_250_000, Locale.FRANCE))
        assertEquals(UiText.Plural(R.plurals.ui_action_million_count, 25, listOf("25")),
            compactCount(25_000_000, Locale.FRANCE))
    }
}
