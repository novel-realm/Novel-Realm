package com.novelrealm.module.sync.batch;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.catalog.extension.ExtensionIndexService;
import com.novelrealm.module.catalog.extension.ExtensionSiteResponse;
import com.novelrealm.module.catalog.extension.UnknownSourceException;
import com.novelrealm.module.sync.exchange.SyncRequest;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncCategoryPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncChapterPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncFavorite;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncHistoryClear;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncMembership;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncNovelPush;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncPreference;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncSnapshot;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncText;
import com.novelrealm.module.sync.exchange.SyncResponse;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncNovelPull;
import com.novelrealm.platform.storage.FileStorageService;

/**
 * The sync on the PostgreSQL of the tests, every bean of the module real but the directory of the accounts, the index
 * of the extensions and the files. A member signs in on two devices, a phone and a tablet, whose ids order the ties:
 * the tablet's is the greater.
 */
@DataJpaTest
@Import({PostgresContainerConfiguration.class, SyncServiceFixtureTest.SyncBeans.class})
abstract class SyncServiceFixtureTest {

    static final String EMAIL = "reader@example.com";
    static final String SOURCE = "romans";
    static final String SOURCE_HOST = "romans.example";
    static final UUID PHONE = UUID.fromString("00000000-0000-4000-8000-00000000000a");
    static final UUID TABLET = UUID.fromString("00000000-0000-4000-8000-00000000000b");

    @Autowired
    protected SyncService service;

    @Autowired
    protected JdbcClient jdbc;

    @MockitoBean
    protected UserDirectoryService users;

    @MockitoBean
    protected ExtensionIndexService extensions;

    @MockitoBean
    protected FileStorageService files;

    protected long account;

    @BeforeEach
    void signIn() {
        account = jdbc.sql("""
                INSERT INTO users (pseudo, email, provider, created_at, updated_at)
                VALUES ('reader', :email, 'LOCAL', now(), now()) RETURNING id
                """).param("email", EMAIL).query(Long.class).single();
        when(users.requireIdByEmail(EMAIL)).thenReturn(account);
        when(extensions.requireSite(anyString())).thenAnswer(call -> {
            if (SOURCE.equals(call.getArgument(0))) {
                return new ExtensionSiteResponse(SOURCE, SOURCE, "fr", Set.of(SOURCE_HOST));
            }

            throw new UnknownSourceException();
        });
    }

    static SyncNovelPush novel(String url) {
        return new SyncNovelPush(SOURCE, url, new SyncSnapshot("Saga " + url, null, null, null), null, null, null,
                null, null, List.of(), List.of());
    }

    static SyncChapterPush chapter(String url) {
        return new SyncChapterPush(url, "Chapter " + url, 1, null, null, null, null, null, 0, null);
    }

    static SyncNovelPush withFavorite(SyncNovelPush novel, long addedAt, long at) {
        return new SyncNovelPush(novel.source(), novel.url(), novel.snapshot(), new SyncFavorite(addedAt, at),
                novel.notes(), novel.chapterFlags(), novel.movedTo(), novel.customCover(), novel.categories(),
                novel.chapters());
    }

    static SyncNovelPush withNotes(SyncNovelPush novel, String notes, long at) {
        return new SyncNovelPush(novel.source(), novel.url(), novel.snapshot(), novel.favorite(),
                new SyncText(notes, at), novel.chapterFlags(), novel.movedTo(), novel.customCover(),
                novel.categories(), novel.chapters());
    }

    static SyncNovelPush withSnapshot(SyncNovelPush novel, SyncSnapshot snapshot) {
        return new SyncNovelPush(novel.source(), novel.url(), snapshot, novel.favorite(), novel.notes(),
                novel.chapterFlags(), novel.movedTo(), novel.customCover(), novel.categories(), novel.chapters());
    }

    static SyncNovelPush withMemberships(SyncNovelPush novel, SyncMembership... memberships) {
        return new SyncNovelPush(novel.source(), novel.url(), novel.snapshot(), novel.favorite(), novel.notes(),
                novel.chapterFlags(), novel.movedTo(), novel.customCover(), List.of(memberships), novel.chapters());
    }

    static SyncNovelPush withChapters(SyncNovelPush novel, SyncChapterPush... chapters) {
        return new SyncNovelPush(novel.source(), novel.url(), novel.snapshot(), novel.favorite(), novel.notes(),
                novel.chapterFlags(), novel.movedTo(), novel.customCover(), novel.categories(), List.of(chapters));
    }

    static SyncNovelPull only(List<SyncNovelPull> novels, String url) {
        return novels.stream().filter(novel -> novel.url().equals(url)).reduce((first, second) -> {
            throw new AssertionError("The novel " + url + " is sent twice");
        }).orElseThrow(() -> new AssertionError("The novel " + url + " is not sent"));
    }

    /** A batch to send: what a device changed. */
    static final class Batch {

        final List<SyncNovelPush> novels = new ArrayList<>();
        final List<SyncCategoryPush> categories = new ArrayList<>();
        final List<SyncHistoryClear> clears = new ArrayList<>();
        final List<SyncPreference> preferences = new ArrayList<>();

        Batch novel(SyncNovelPush novel) {
            novels.add(novel);

            return this;
        }

        Batch category(SyncCategoryPush category) {
            categories.add(category);

            return this;
        }

        Batch clear(SyncHistoryClear clear) {
            clears.add(clear);

            return this;
        }

        Batch preference(SyncPreference preference) {
            preferences.add(preference);

            return this;
        }
    }

    /** A device of the member, which keeps its last acknowledged batch and its cursor as the app does. */
    final class Device {

        final UUID id;
        @Nullable UUID lastBatch;
        @Nullable String cursor;
        @Nullable SyncRequest lastRequest;

        Device(UUID id) {
            this.id = id;
        }

        SyncResponse send(Batch batch) {
            return send(batch, UUID.randomUUID());
        }

        SyncResponse send(Batch batch, UUID batchId) {
            SyncRequest request = new SyncRequest(account, id, batchId, lastBatch, cursor, System.currentTimeMillis(),
                    List.copyOf(batch.novels), List.copyOf(batch.categories), List.copyOf(batch.clears),
                    List.copyOf(batch.preferences));
            SyncResponse answer = service.sync(EMAIL, request);
            lastRequest = request;
            lastBatch = answer.reset() ? null : batchId;
            cursor = answer.reset() ? null : answer.cursor();

            return answer;
        }

        /** Pulls page after page until nothing remains, and answers the pages. */
        List<SyncResponse> pullAll() {
            List<SyncResponse> pages = new ArrayList<>();

            do {
                pages.add(send(new Batch()));
            } while (pages.getLast().more());

            return pages;
        }
    }

    /** Every bean of the sync module; the nested configurations of its tests are left out. */
    @TestConfiguration(proxyBeanMethods = false)
    @ComponentScan(basePackages = "com.novelrealm.module.sync",
            excludeFilters = @ComponentScan.Filter(type = FilterType.ANNOTATION, classes = TestConfiguration.class))
    static class SyncBeans {}
}
