package com.novelrealm.module.passage.quotecard.print;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import tools.jackson.databind.JsonNode;

class QuotePrintControllerLegacyIntegrationTest extends QuotePrintControllerUploadTest {

    @Test
    void aDesignFromAndroid115GainsItsPictureOnceAndKeepsBothVersions() throws Exception {
        var card = design("COVER");
        var post = json(owner, POSTS, Map.of("quoteId", quote), 201);
        String path = POSTS + "/" + post.get("id").asLong();

        assertThat(post.at("/content/print").isMissingNode()).isTrue();
        var first = upload(RECIPE.replace("\"chapter\":true", "\"chapter\":true,\"chapterTitle\":true"), true);
        assertThat(first.at("/recipe/credits/chapterTitle").asBoolean()).isTrue();
        upload(RECIPE.replace("sea", "field"), true);
        expire();
        var frozen = exchange(get(path), stranger, 200).get("content");

        assertThat(frozen.get("card")).isEqualTo(card);
        assertThat(frozen.at("/print/imageUrl")).isEqualTo(first.get("imageUrl"));
        assertThat(frozen.at("/print/recipe")).isEqualTo(first.get("recipe"));
        assertThat(stored(first.get("imageUrl").asString())).exists();
        json(stranger, path + "/reports", Map.of("reasonCode", "SPAM"), 204);
        assertThat(jdbc.sql("SELECT source FROM report_attachment WHERE source = ?").param(first.get("imageUrl").asString())
                .query(String.class).list()).containsExactly(first.get("imageUrl").asString());
    }

    @Test
    void aDesignChangedOnAndroid115AfterPublishingNeverReachesThePost() throws Exception {
        var published = design("PHOTO");
        String path = POSTS + "/" + json(owner, POSTS, Map.of("quoteId", quote), 201).get("id").asLong();
        photo();
        var photographed = photo();
        String message = sendQuote();
        photo();
        design("COVER");

        upload(RECIPE, true);

        var post = exchange(get(path), stranger, 200).get("content");
        assertThat(post.at("/card/design")).isEqualTo(published.get("design"));
        assertThat(post.at("/print").isMissingNode()).isTrue();
        var share = exchange(get(message + "?reveal=true"), stranger, 200).get("share");
        assertThat(share.at("/card/photoUrl")).isEqualTo(photographed.get("photoUrl"));
        assertThat(share.at("/print").isMissingNode()).isTrue();
    }

    @Test
    void aPhotoThatArrivesAfterItsDesignCompletesWhatLeftBeforeIt() throws Exception {
        design("PHOTO");
        String path = POSTS + "/" + json(owner, POSTS, Map.of("quoteId", quote), 201).get("id").asLong();
        photo();

        var first = upload(RECIPE, false);

        assertThat(exchange(get(path), stranger, 200).at("/content/print/imageUrl")).isEqualTo(first.get("imageUrl"));
    }

    @Test
    void noPictureIsReadWhileItsRequestHoldsAConnection() throws Exception {
        List<Boolean> reads = new ArrayList<>();
        byte[] jpeg = image("jpg", 1080, 1350);
        exchange(form(RECIPE, watched("image", jpeg, reads), true).file(watched("photo", jpeg, reads)), owner, 200);
        design("PHOTO");
        exchange(multipart(HttpMethod.PUT, "/api/quotes/" + quote + "/card/photo").file(watched("image", jpeg, reads)), owner, 200);
        exchange(multipart("/api/social/media").file(watched("image", jpeg, reads)), owner, 201);

        assertThat(reads).hasSizeGreaterThanOrEqualTo(4).containsOnly(false);
    }

    /** The two requests of Android 1.15: the design, then the photo it draws on. */
    private JsonNode design(String picture) throws Exception {
        String design = """
                {"schema":2,"look":{"template":"VOILE","tint":"AUTO","family":"SERIF","italic":true,"align":"CENTER"},
                 "ratio":"PORTRAIT","picture":{"source":"%s","focusX":0.4,"focusY":0.6,"zoom":1.2},
                 "signature":{"chapterTitle":true,"author":false,"reader":true},"marks":[],"layout":[]}
                """.formatted(picture);

        return exchange(put("/api/quotes/" + quote + "/card").contentType(MediaType.APPLICATION_JSON).content(design), owner, 200);
    }

    private JsonNode photo() throws Exception {
        var request = multipart(HttpMethod.PUT, "/api/quotes/" + quote + "/card/photo");
        request.file(new MockMultipartFile("image", "photo.png", MediaType.IMAGE_PNG_VALUE, image("png", 16, 16)));

        return exchange(request, owner, 200);
    }

    private static MockMultipartFile watched(String name, byte[] image, List<Boolean> reads) {
        return new MockMultipartFile(name, "test.jpg", MediaType.IMAGE_JPEG_VALUE, image) {
            @Override
            public byte[] getBytes() throws IOException {
                reads.add(TransactionSynchronizationManager.isActualTransactionActive());

                return super.getBytes();
            }
        };
    }
}
