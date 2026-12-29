package com.novelrealm.module.sync.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.novelrealm.module.sync.exchange.SyncRequest.SyncPreference;
import com.novelrealm.module.sync.exchange.SyncResponse;
import com.novelrealm.module.sync.exchange.SyncResponse.SyncNovelPull;

/** The page of a pull: the changes of the other devices past the cursor, never the batch's own twice. */
class SyncServicePullTest extends SyncServiceFixtureTest {

    @Test
    void theBatchsOwnChangesComeOnceInTheEchoAndNeverInALaterPage() {
        Device phone = new Device(PHONE);
        Device tablet = new Device(TABLET);
        phone.send(new Batch());
        tablet.send(new Batch().novel(novel("/tablet")));

        SyncResponse pushed = phone.send(new Batch().novel(novel("/phone")));
        SyncResponse next = phone.send(new Batch());
        List<SyncResponse> tabletPages = tablet.pullAll();

        assertThat(pushed.novels()).extracting(SyncNovelPull::url).containsExactlyInAnyOrder("/phone", "/tablet");
        assertThat(next.novels()).isEmpty();
        assertThat(tabletPages).flatExtracting(SyncResponse::novels).extracting(SyncNovelPull::url)
                .containsExactly("/phone");
    }

    @Test
    void aNewDevicePullsTheSettingsThenTheNovelsThenTheirChapters() {
        Device phone = new Device(PHONE);
        phone.send(new Batch().novel(withChapters(novel("/saga"), chapter("/saga/1"), chapter("/saga/2")))
                .preference(new SyncPreference("reader.themeId", "\"dark\"", 10)));
        phone.send(new Batch().novel(withChapters(novel("/saga"), chapter("/saga/3"))).novel(novel("/other")));

        List<SyncResponse> pages = new Device(TABLET).pullAll();

        assertThat(pages).hasSize(1);
        assertThat(pages.getFirst().preferences()).singleElement()
                .satisfies(preference -> assertThat(preference.value()).isEqualTo("\"dark\""));
        assertThat(pages.getFirst().novels()).extracting(SyncNovelPull::url).containsExactly("/saga", "/other");
        assertThat(only(pages.getFirst().novels(), "/saga").chapters()).hasSize(3);
    }

    @Test
    void theQuotesHiddenInTheTextOnThePhoneAreHiddenOnTheTablet() {
        new Device(PHONE).send(new Batch().preference(new SyncPreference("inTextQuotes", "false", 10)));

        List<SyncResponse> pages = new Device(TABLET).pullAll();

        assertThat(pages).flatExtracting(SyncResponse::preferences)
                .extracting(SyncPreference::key, SyncPreference::value)
                .containsExactly(tuple("inTextQuotes", "false"));
    }

    @Test
    void aSettingWrittenInAnyFormIsKeptAsCompactJson() {
        SyncResponse answer = new Device(PHONE).send(new Batch()
                .preference(new SyncPreference("reader.margin", " 4 ", 10)));

        assertThat(answer.preferences()).singleElement()
                .satisfies(preference -> assertThat(preference.value()).isEqualTo("4"));
    }
}
