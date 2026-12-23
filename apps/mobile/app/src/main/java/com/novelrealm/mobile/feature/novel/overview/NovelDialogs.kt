package com.novelrealm.mobile.feature.novel.overview

import androidx.compose.runtime.Composable
import com.novelrealm.mobile.core.ui.category.ChangeCategoryActions
import com.novelrealm.mobile.core.ui.category.ChangeCategoryDialog
import com.novelrealm.mobile.core.ui.category.DuplicateNovelActions
import com.novelrealm.mobile.core.ui.category.DuplicateNovelDialog
import com.novelrealm.mobile.core.ui.category.RemoveNovelActions
import com.novelrealm.mobile.core.ui.category.RemoveNovelDialog
import com.novelrealm.mobile.core.ui.category.RemoveNovelPrompt
import com.novelrealm.mobile.feature.novel.chapterfilter.ChapterSettingsActions
import com.novelrealm.mobile.feature.novel.chapterfilter.ChapterSettingsDialog
import com.novelrealm.mobile.feature.novel.cover.NovelCoverPanel
import com.novelrealm.mobile.feature.novel.interval.FetchIntervalDialog

/** The dialog of the page open, as Mihon's screen shows one at a time. */
@Composable
internal fun NovelDialogs(state: NovelUiState, onAction: (NovelAction) -> Unit, navigation: NovelNavigation) {
    val novel = state.novel ?: return
    val dismiss = { onAction(NovelAction.ShowDialog(null)) }

    when (val dialog = state.dialog) {
        NovelDialog.ChapterSettings -> ChapterSettingsDialog(novel, state.list.downloadedOnly,
            ChapterSettingsActions(onChange = { onAction(NovelAction.ChangeChapters(it)) },
                onSetAsDefault = { onAction(NovelAction.SetChapterDefaults(it)) },
                onResetToDefault = { onAction(NovelAction.ResetChapterSettings) },
                onDismissRequest = dismiss))
        NovelDialog.FetchInterval -> FetchIntervalDialog(novel.fetchInterval, novel.nextUpdate, dismiss) {
            onAction(NovelAction.SetFetchInterval(it))
        }
        NovelDialog.Cover -> NovelCoverPanel(novel.id, dismiss)
        is NovelDialog.Remove -> RemoveNovelDialog(RemoveNovelPrompt(hasDownloads = dialog.hasDownloads),
            RemoveNovelActions(dismiss) { _, files -> onAction(NovelAction.ConfirmRemoval(files)) })
        is NovelDialog.Categories -> ChangeCategoryDialog(dialog.choices, ChangeCategoryActions(dismiss,
            navigation.onEditCategories) { include, _ -> onAction(NovelAction.SetCategories(include)) })
        is NovelDialog.Duplicates -> DuplicateNovelDialog(dialog.duplicates, DuplicateNovelActions(dismiss,
            onConfirm = { onAction(NovelAction.AddDespiteDuplicates) },
            onOpenNovel = {
                dismiss()
                navigation.onOpenNovel(it)
            },
            onMigrate = {
                dismiss()
                navigation.onMigrateDuplicate(it, novel.id)
            }))
        null -> Unit
    }
}
