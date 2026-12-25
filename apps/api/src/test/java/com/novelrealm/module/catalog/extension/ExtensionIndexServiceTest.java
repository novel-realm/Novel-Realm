package com.novelrealm.module.catalog.extension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.novelrealm.module.catalog.extension.ExtensionIndexResponse.IndexedSite;
import com.novelrealm.platform.web.ApiException;
import com.novelrealm.platform.web.ErrorKind;

class ExtensionIndexServiceTest {

    private static final IndexedSite CHIKARI = new IndexedSite("chikari", "sites/en/chikari.json", "aa", "en", "chikari");
    private static final ExtensionSiteResponse CHIKARI_SITE =
            new ExtensionSiteResponse("chikari", "chikari", "en", Set.of("chikari.moe"));

    private final ExtensionIndexClient client = mock(ExtensionIndexClient.class);
    private final SteppedClock clock = new SteppedClock();
    private final ExtensionIndexService index = new ExtensionIndexService(client, clock);

    @Test
    void readsTheIndexOnceForAnHour() throws IOException {
        listed(CHIKARI);

        index.requireSite("chikari");
        clock.advance(Duration.ofMinutes(59));

        assertThat(index.requireSite("chikari")).isEqualTo(CHIKARI_SITE);
        verify(client, times(1)).readIndex();
    }

    @Test
    void readsTheIndexAgainAfterAnHourWithoutTheSiteFilesWhoseDigestDidNotChange() throws IOException {
        listed(CHIKARI);
        index.requireSite("chikari");

        clock.advance(ExtensionIndexService.LIFETIME);
        index.requireSite("chikari");

        verify(client, times(2)).readIndex();
        verify(client, times(1)).readSite(CHIKARI);
    }

    @Test
    void readsASiteFileAgainWhenItsDigestChanged() throws IOException {
        listed(CHIKARI);
        index.requireSite("chikari");
        IndexedSite changed = new IndexedSite("chikari", CHIKARI.path(), "bb", "en", "chikari");
        ExtensionSiteResponse moved = new ExtensionSiteResponse("chikari", "chikari", "en", Set.of("chikari.example"));
        when(client.readIndex()).thenReturn(new ExtensionIndexResponse(List.of(changed)));
        when(client.readSite(changed)).thenReturn(moved);

        clock.advance(ExtensionIndexService.LIFETIME);

        assertThat(index.requireSite("chikari")).isEqualTo(moved);
    }

    @Test
    void keepsTheLastGoodCopyWhenTheIndexCannotBeReadAndTriesAgainFiveMinutesLater() throws IOException {
        listed(CHIKARI);
        index.requireSite("chikari");
        when(client.readIndex()).thenThrow(new IOException("offline"));

        clock.advance(ExtensionIndexService.LIFETIME);
        assertThat(index.requireSite("chikari")).isEqualTo(CHIKARI_SITE);
        clock.advance(Duration.ofMinutes(4));
        index.requireSite("chikari");

        verify(client, times(2)).readIndex();
        clock.advance(Duration.ofMinutes(1));
        index.requireSite("chikari");
        verify(client, times(3)).readIndex();
    }

    @Test
    void keepsTheLastGoodCopyOfASiteWhoseNewFileCannotBeRead() throws IOException {
        listed(CHIKARI);
        index.requireSite("chikari");
        IndexedSite changed = new IndexedSite("chikari", CHIKARI.path(), "bb", "en", "chikari");
        when(client.readIndex()).thenReturn(new ExtensionIndexResponse(List.of(changed)));
        when(client.readSite(changed)).thenThrow(new IOException("digest"));

        clock.advance(ExtensionIndexService.LIFETIME);

        assertThat(index.requireSite("chikari")).isEqualTo(CHIKARI_SITE);
    }

    @Test
    void refusesASourceTheIndexDoesNotList() throws IOException {
        listed(CHIKARI);

        assertThatThrownBy(() -> index.requireSite("legacy")).isInstanceOf(UnknownSourceException.class)
                .extracting(refused -> ((ApiException) refused).code().name()).isEqualTo("SOURCE_UNKNOWN");
    }

    @Test
    void answersUnavailableWhileTheIndexWasNeverRead() throws IOException {
        when(client.readIndex()).thenThrow(new IOException("offline"));

        assertThatThrownBy(() -> index.requireSite("chikari")).isInstanceOf(ApiException.class)
                .extracting(refused -> ((ApiException) refused).code()).isEqualTo(ErrorKind.Platform.SERVICE_UNAVAILABLE);
    }

    @Test
    void listsItsSitesAndNoneWhileTheIndexWasNeverRead() throws IOException {
        when(client.readIndex()).thenThrow(new IOException("offline"));

        assertThat(index.sites()).isEmpty();

        doReturn(new ExtensionIndexResponse(List.of(CHIKARI))).when(client).readIndex();
        when(client.readSite(CHIKARI)).thenReturn(CHIKARI_SITE);
        clock.advance(ExtensionIndexService.RETRY_AFTER_FAILURE);

        assertThat(index.sites()).containsExactly(CHIKARI_SITE);
    }

    private void listed(IndexedSite site) throws IOException {
        when(client.readIndex()).thenReturn(new ExtensionIndexResponse(List.of(site)));
        when(client.readSite(site)).thenReturn(CHIKARI_SITE);
    }

    private static final class SteppedClock extends Clock {

        private Instant now = Instant.parse("2026-12-14T12:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
