package com.novelrealm.mobile.feature.review.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.feature.review.overview.ReviewsUiState
import org.junit.Rule
import org.junit.Test

class ReviewListLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun theEmptyReviewsListKeepsTheComposerActionInTheScreenChrome() {
        val empty = ReviewsUiState(isLoading = false, hasLoaded = true, endReached = true)
        compose.setContent {
            NovelRealmTheme {
                Box(Modifier.fillMaxSize().testTag("viewport")) {
                    ReviewList(empty, rememberLazyListState(), ReviewReading(caughtUp = false) {}) {}
                }
            }
        }

        compose.onNodeWithText(appText(R.string.review_list_empty)).assertExists()
        compose.onNodeWithText(appText(R.string.review_overview_write_label)).assertDoesNotExist()
    }

    private fun appText(resourceId: Int): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(resourceId)
}
