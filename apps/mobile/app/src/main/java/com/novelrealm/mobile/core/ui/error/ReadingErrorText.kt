package com.novelrealm.mobile.core.ui.error

import com.novelrealm.mobile.R

internal val catalogErrors = mapOf(
    "NOVEL_NOT_FOUND" to stringText(R.string.error_api_novel_not_found),
    "CHAPTER_NOT_FOUND" to stringText(R.string.error_api_chapter_not_found),
    "EDITION_NOT_FOUND" to stringText(R.string.error_api_edition_not_found),
    "SOURCE_UNKNOWN" to stringText(R.string.error_api_source_unknown),
    "ADDRESS_NOT_ON_SOURCE" to stringText(R.string.error_api_address_not_on_source),
    "SOURCE_LANGUAGE_MISMATCH" to stringText(R.string.error_api_source_language_mismatch),
    "EDITION_FULL" to stringText(R.string.error_api_edition_full),
)

internal val syncErrors = mapOf(
    "SYNC_ACCOUNT_MISMATCH" to stringText(R.string.error_api_sync_account_mismatch),
    "SYNC_BATCH_TOO_LARGE" to stringText(R.string.error_api_sync_batch_too_large, "max"),
    "SYNC_COVER_HASH_MISMATCH" to stringText(R.string.error_api_sync_cover_hash_mismatch),
    "SYNC_COVER_NOT_FOUND" to stringText(R.string.error_api_sync_cover_not_found),
    "SYNC_SOURCE_INVALID" to stringText(R.string.error_api_sync_source_invalid),
    "SYNC_ADDRESS_INVALID" to stringText(R.string.error_api_sync_address_invalid),
    "SYNC_NOTES_TOO_LONG" to stringText(R.string.error_api_sync_notes_too_long),
    "SYNC_QUOTA_REACHED" to stringText(R.string.error_api_sync_quota_reached),
    "SYNC_COVER_QUOTA_REACHED" to stringText(R.string.error_api_sync_cover_quota_reached),
    "SYNC_PREFERENCE_INVALID" to stringText(R.string.error_api_sync_preference_invalid),
)

internal val passageErrors = mapOf(
    "ANNOTATION_NOT_FOUND" to stringText(R.string.error_api_annotation_not_found),
    "PASSAGE_NOT_IN_CHAPTER" to stringText(R.string.error_api_passage_not_in_chapter),
    "SELECTION_EMPTY" to stringText(R.string.error_api_selection_empty),
    "SELECTION_SPLITS_CHARACTER" to stringText(R.string.error_api_selection_splits_character),
    "QUOTE_TOO_LONG" to pluralText(R.plurals.error_api_quote_too_long, "max"),
    "CARD_STYLE_LIMIT" to stringText(R.string.error_api_card_style_limit),
    "CARD_STYLE_NAME" to stringText(R.string.error_api_card_style_name),
    "CARD_STYLE_NOT_FOUND" to stringText(R.string.error_api_card_style_not_found),
    "QUOTE_PRINT_IMAGE" to stringText(R.string.error_api_quote_print_image),
    "QUOTE_PRINT_NOT_FOUND" to stringText(R.string.error_api_quote_print_not_found),
    "QUOTE_NOT_FOUND" to stringText(R.string.error_api_quote_not_found),
    "BLOCK_REQUIRED" to stringText(R.string.error_api_block_required),
    "BLOCK_INDEX_INVALID" to stringText(R.string.error_api_block_index_invalid),
    "ANCHOR_INVALID" to stringText(R.string.error_api_anchor_invalid),
    "PASSAGE_HASH_MISMATCH" to stringText(R.string.error_api_passage_hash_mismatch),
    "EXCERPT_TOO_LONG" to pluralText(R.plurals.error_api_excerpt_too_long, "max"),
    "QUOTE_TEXT_INVALID" to stringText(R.string.error_api_quote_text_invalid),
    "ANNOTATION_SPOILER_HIDDEN" to stringText(R.string.error_api_annotation_spoiler_hidden),
    "SELECTION_START_REQUIRED" to stringText(R.string.error_api_selection_start_required),
    "SELECTION_START_INVALID" to stringText(R.string.error_api_selection_start_invalid),
    "SELECTION_END_REQUIRED" to stringText(R.string.error_api_selection_end_required),
    "SELECTION_END_INVALID" to stringText(R.string.error_api_selection_end_invalid),
    "QUOTE_CARD_UNKNOWN_SCHEMA" to stringText(R.string.error_api_quote_card_unknown_schema),
    "QUOTE_CARD_UNKNOWN_LOOK" to stringText(R.string.error_api_quote_card_unknown_look),
    "QUOTE_CARD_UNKNOWN_RATIO" to stringText(R.string.error_api_quote_card_unknown_ratio),
    "QUOTE_CARD_INVALID_PICTURE" to stringText(R.string.error_api_quote_card_invalid_picture),
    "QUOTE_CARD_INVALID_CARD" to stringText(R.string.error_api_quote_card_invalid_card),
    "QUOTE_CARD_INVALID_PASSAGE" to stringText(R.string.error_api_quote_card_invalid_passage),
    "QUOTE_CARD_LONG_REWRITE" to stringText(R.string.error_api_quote_card_long_rewrite),
    "QUOTE_CARD_TOO_MANY_MARKS" to stringText(R.string.error_api_quote_card_too_many_marks),
    "QUOTE_CARD_INVALID_LAYOUT" to stringText(R.string.error_api_quote_card_invalid_layout),
    "QUOTE_CARD_PHOTO_FIRST" to stringText(R.string.error_api_quote_card_photo_first),
)

internal val reviewErrors = mapOf(
    "REVIEW_NOT_FOUND" to stringText(R.string.error_api_review_not_found),
    "REVIEW_TOO_LONG" to pluralText(R.plurals.error_api_review_too_long, "max"),
    "RATING_OUT_OF_RANGE" to stringText(R.string.error_api_rating_out_of_range, "min", "max"),
)
