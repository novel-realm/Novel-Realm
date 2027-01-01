package com.novelrealm.module.sync.validation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.ToLongFunction;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import com.novelrealm.module.catalog.extension.SourceKeyValidator;
import com.novelrealm.module.sync.exchange.SyncNovelId;
import com.novelrealm.module.sync.exchange.SyncRejectionKind;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncCategoryPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncHistoryClear;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncNumber;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncPreference;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncText;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncGroup;
import com.novelrealm.module.sync.setting.HistoryClearApplyService;
import com.novelrealm.module.sync.setting.HistoryClearProjection;
import com.novelrealm.module.sync.validation.SyncFindingsResponse.Named;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The checks of the categories, the clears of the history and the settings of a batch. Only the settings of decision
 * D10 follow a member between devices, the same list as the app's {@code SyncedPreferenceKey}; a setting's value must
 * be short JSON, which the server keeps written compactly so that two devices that send the same value send the same
 * text.
 */
@Component
class SyncSettingValidator {

    static final int CATEGORY_NAME_LENGTH = 100;
    static final int PREFERENCE_VALUE_LENGTH = 256;

    /** The settings that sync, decision D10: the theme, the reader, and the defaults of a new novel in the library. */
    static final Set<String> SYNCED_PREFERENCES = Set.of("themeMode", "appTheme", "pureBlack",
            "reader.themeId", "reader.fontId", "reader.fontSize", "reader.lineHeight", "reader.paragraphGap",
            "reader.justify", "reader.keepScreenOn", "reader.fullscreen", "reader.margin", "inTextComments",
            "inTextReactions", "inTextQuotes", "defaultCategory", "askCategory", "defaultChapterFilterRead",
            "defaultChapterFilterDownloaded", "defaultChapterFilterBookmarked", "defaultChapterSort",
            "defaultChapterDisplay", "defaultChapterSortDirection");

    /** The settings an app up to 1.11.0 still syncs: refused, they would show there as changes the server did not take. */
    static final Set<String> RETIRED_PREFERENCES = Set.of("accent");

    /** The categories of the batch, a category sent twice taking each field from its latest change. */
    List<SyncCategoryPush> categories(List<SyncCategoryPush> categories, SyncFindingsResponse findings) {
        Map<UUID, SyncCategoryPush> byUuid = new LinkedHashMap<>();
        categories.stream().map(category -> category(category, findings))
                .forEach(category -> byUuid.merge(category.uuid(), category, SyncSettingValidator::latest));

        return List.copyOf(byUuid.values());
    }

    private static SyncCategoryPush latest(SyncCategoryPush first, SyncCategoryPush second) {
        return new SyncCategoryPush(first.uuid(), later(first.name(), second.name(), SyncText::at),
                later(first.order(), second.order(), SyncNumber::at),
                later(first.flags(), second.flags(), SyncNumber::at),
                first.deletedAt() == null ? second.deletedAt() : first.deletedAt());
    }

    private static <G> @Nullable G later(@Nullable G first, @Nullable G second, ToLongFunction<G> at) {
        if (first == null || second == null) {
            return first == null ? second : first;
        }

        return at.applyAsLong(second) >= at.applyAsLong(first) ? second : first;
    }

    List<SyncHistoryClear> historyClears(List<SyncHistoryClear> clears, SyncFindingsResponse findings) {
        List<SyncHistoryClear> valid = new ArrayList<>();

        for (SyncHistoryClear clear : clears) {
            SyncNovelId novel = HistoryClearApplyService.keyOf(clear.scope());
            Named named = Named.historyClear(novel);

            if (HistoryClearProjection.EVERYTHING.equals(clear.scope())) {
                valid.add(new SyncHistoryClear(clear.scope(), findings.stamp(clear.at(), Named.wholeHistory(),
                        SyncGroup.HISTORY_CLEAR)));
            } else if (!SourceKeyValidator.isSourceKey(novel.source())) {
                findings.refuse(named, SyncRejectionKind.SYNC_SOURCE_INVALID);
            } else if (!SyncValidator.isNovelAddress(novel.source(), novel.url())) {
                findings.refuse(named, SyncRejectionKind.SYNC_ADDRESS_INVALID);
            } else {
                valid.add(new SyncHistoryClear(clear.scope(), findings.stamp(clear.at(), named,
                        SyncGroup.HISTORY_CLEAR)));
            }
        }

        return valid;
    }

    List<SyncPreference> preferences(List<SyncPreference> preferences, SyncFindingsResponse findings) {
        List<SyncPreference> valid = new ArrayList<>();

        for (SyncPreference preference : preferences) {
            Named named = Named.preference(preference.key());
            Optional<String> value = compactJson(preference.value());

            if (!known(preference.key()) || value.isEmpty() || value.get().length() > PREFERENCE_VALUE_LENGTH) {
                findings.refuse(named, SyncRejectionKind.SYNC_PREFERENCE_INVALID);
            } else {
                valid.add(new SyncPreference(preference.key(), value.get(),
                        findings.stamp(preference.at(), named, SyncGroup.PREFERENCE)));
            }
        }

        return valid;
    }

    private static boolean known(String key) {
        return SYNCED_PREFERENCES.contains(key) || RETIRED_PREFERENCES.contains(key);
    }

    private static SyncCategoryPush category(SyncCategoryPush category, SyncFindingsResponse findings) {
        Named named = Named.category(category.uuid());
        SyncText name = category.name();
        SyncNumber order = category.order();
        SyncNumber flags = category.flags();

        return new SyncCategoryPush(category.uuid(),
                name == null ? null : new SyncText(SyncValidator.cut(name.value(), CATEGORY_NAME_LENGTH),
                        findings.stamp(name.at(), named, SyncGroup.CATEGORY_NAME)),
                order == null ? null : new SyncNumber(Math.clamp(order.value(), Integer.MIN_VALUE, Integer.MAX_VALUE),
                        findings.stamp(order.at(), named, SyncGroup.CATEGORY_ORDER)),
                flags == null ? null : new SyncNumber(flags.value(),
                        findings.stamp(flags.at(), named, SyncGroup.CATEGORY_FLAGS)),
                category.deletedAt() == null ? null
                        : findings.stamp(category.deletedAt(), named, SyncGroup.CATEGORY_DELETED));
    }

    private static Optional<String> compactJson(@Nullable String value) {
        if (value == null) {
            return Optional.empty();
        }

        try {
            JsonNode json = JsonMapper.shared().readTree(value);

            return json == null || json.isMissingNode() ? Optional.empty() : Optional.of(json.toString());
        } catch (JacksonException notJson) {
            return Optional.empty();
        }
    }
}
