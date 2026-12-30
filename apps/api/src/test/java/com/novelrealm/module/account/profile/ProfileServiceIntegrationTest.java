package com.novelrealm.module.account.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.novelrealm.PostgresContainerConfiguration;
import com.novelrealm.platform.storage.FileStorageService;

/**
 * The files of the pictures and of a deleted account follow the outcome of the transaction (#28, #119, #198): each
 * call runs in a transaction of its own, committed or rolled back, against the PostgreSQL container and the test
 * uploads.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresContainerConfiguration.class)
class ProfileServiceIntegrationTest {

    private static final Path UPLOADS = Path.of("build/test-uploads");
    private static final String PUBLIC_PREFIX = "/uploads/";

    @Autowired private MockMvc mvc;
    @Autowired private JdbcClient jdbc;
    @Autowired private ProfileService profiles;
    @MockitoSpyBean private FileStorageService storage;
    @Autowired private TransactionTemplate transaction;

    private final List<Path> written = new ArrayList<>();
    private String email;
    private long member;

    @BeforeEach
    void createMember() {
        String pseudo = "files-" + UUID.randomUUID().toString().substring(0, 8);
        email = pseudo + "@probe.test";
        member = jdbc.sql("""
                INSERT INTO users(pseudo, email, provider, created_at, updated_at)
                VALUES (?, ?, 'LOCAL', now(), now()) RETURNING id
                """).params(pseudo, email).query(Long.class).single();
        jdbc.sql("INSERT INTO social_preference(user_id, terms_accepted_at) VALUES (?, now())").param(member).update();
    }

    @AfterEach
    void removeMemberAndFiles() throws IOException {
        jdbc.sql("DELETE FROM users WHERE id = ?").param(member).update();

        for (Path file : written) {
            Files.deleteIfExists(file);
        }
    }

    @Test
    void patchStoresACommunityLanguageAndPreservesItWhenOmittedOrNull() throws Exception {
        updateProfile("{\"language\":\"PT-BR\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.language").value("pt-BR"));
        updateProfile("{\"bio\":\"Reader\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.language").value("pt-BR"));
        updateProfile("{\"language\":null}").andExpect(status().isOk())
                .andExpect(jsonPath("$.language").value("pt-BR"));

        assertThat(profiles.ownProfile(email).language()).isEqualTo("pt-BR");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "en_US", "en-12", "de-Latn-DE-1901-1996"})
    void patchRefusesAMalformedOrOversizedLanguage(String language) throws Exception {
        updateProfile("{\"language\":\"" + language + "\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("LANGUAGE_INVALID"))
                .andExpect(jsonPath("$.args").isEmpty());
    }

    private ResultActions updateProfile(String body) throws Exception {
        return mvc.perform(patch("/api/users/me").with(user(email))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void cleanupReplacesAnOldUploadOnceAndVerifiesItBeforeRetiringIt() throws IOException {
        String legacy = storage.storeBytes(image("png"), member, "avatars", "png");
        Path original = tracked(stored(legacy));
        jdbc.sql("UPDATE users SET avatar_url = ? WHERE id = ?").params(legacy, member).update();
        var job = new ProfileImageMigrationJob(jdbc, transaction, storage);

        transaction.executeWithoutResult(status -> job.migrate(member, ProfileImageKind.AVATAR));
        String result = tracked(avatarUrl());

        assertThat(result).endsWith(".clean.jpg");
        assertThat(original).doesNotExist();
        assertThat(ImageIO.read(stored(result).toFile()).getWidth()).isEqualTo(64);

        transaction.executeWithoutResult(status -> job.migrate(member, ProfileImageKind.AVATAR));

        assertThat(avatarUrl()).isEqualTo(result);
    }

    @Test
    void aRolledBackPictureChangeKeepsThePreviousFileAndRemovesTheNewOne() {
        String first = tracked(profiles.replaceImage(email, ProfileImageKind.AVATAR, png()).avatarUrl());
        String[] second = new String[1];

        transaction.executeWithoutResult(status -> {
            second[0] = tracked(profiles.replaceImage(email, ProfileImageKind.AVATAR, png()).avatarUrl());
            status.setRollbackOnly();
        });

        assertThat(avatarUrl()).isEqualTo(first);
        assertThat(stored(first)).as("the file the row still names").exists();
        assertThat(stored(second[0])).as("the file of the rolled-back change").doesNotExist();
    }

    @ParameterizedTest
    @ValueSource(strings = {"avatar", "banner", "cover"})
    void readsAndStoresThePictureOutsideTheWriteTransaction(String kind) throws Exception {
        var reads = new ArrayList<Boolean>();
        var writes = new ArrayList<Boolean>();
        doAnswer(call -> {
            writes.add(TransactionSynchronizationManager.isActualTransactionActive());

            return tracked((String) call.callRealMethod());
        }).when(storage).storeBytes(any(), eq(member), any(), any());

        byte[] bytes = image("png");
        boolean cover = kind.equals("cover");
        var file = new MockMultipartFile(cover ? "image" : "file", bytes) {
            @Override
            public byte[] getBytes() throws IOException {
                reads.add(TransactionSynchronizationManager.isActualTransactionActive());

                return super.getBytes();
            }
        };

        var request = cover ? multipart(HttpMethod.PUT, "/api/sync/covers/{hash}", sha256(bytes))
                : multipart("/api/users/me/{kind}", kind);

        mvc.perform(request.file(file).with(user(email))).andExpect(status().is2xxSuccessful());

        assertThat(writes).containsExactly(false);
        assertThat(reads).isNotEmpty().containsOnly(false);
    }

    @Test
    void aRefusedPictureLeavesOnlyThePreviousFile() throws Exception {
        String first = tracked(profiles.replaceImage(email, ProfileImageKind.AVATAR, png()).avatarUrl());
        jdbc.sql("UPDATE social_preference SET terms_accepted_at = NULL WHERE user_id = ?").param(member).update();

        mvc.perform(multipart("/api/users/me/avatar").file(png()).with(user(email)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("COMMUNITY_TERMS_REQUIRED"));

        assertThat(avatarUrl()).isEqualTo(first);

        try (var avatars = Files.newDirectoryStream(UPLOADS.resolve("avatars"), "u" + member + "-*")) {
            assertThat(avatars).containsExactly(stored(first));
        }
    }

    @Test
    void aCommittedPictureChangeDeletesThePreviousFile() {
        String first = tracked(profiles.replaceImage(email, ProfileImageKind.AVATAR, png()).avatarUrl());
        String second = tracked(profiles.replaceImage(email, ProfileImageKind.AVATAR, png()).avatarUrl());

        profiles.removeImage(email, ProfileImageKind.AVATAR);

        assertThat(avatarUrl()).isNull();
        assertThat(stored(first)).doesNotExist();
        assertThat(stored(second)).doesNotExist();
    }

    @Test
    void aRolledBackAccountDeletionKeepsEveryFile() {
        List<String> files = everyKindOfFile();

        transaction.executeWithoutResult(status -> {
            profiles.deleteAccount(email);
            status.setRollbackOnly();
        });

        assertThat(avatarUrl()).isEqualTo(files.getFirst());
        assertThat(files).allSatisfy(url -> assertThat(stored(url)).exists());
    }

    @Test
    void aDeletedAccountLeavesNoUnpublishedFileOfItsOwnAndKeepsTheOthers() throws IOException {
        List<String> files = everyKindOfFile();
        Path neighbour = tracked(Files.write(UPLOADS.resolve("posts").resolve("u" + member + "0-neighbour.jpg"), jpeg()));

        profiles.deleteAccount(email);

        assertThat(files).allSatisfy(url -> assertThat(stored(url)).as(url).doesNotExist());
        assertThat(neighbour).as("a file of another member whose id starts alike").exists();
    }

    @Test
    void onlyPicturesAttachedToPublicationsSurviveTheCommit() {
        List<String> files = everyKindOfFile();
        long post = jdbc.sql("INSERT INTO social_post(author_id, kind) VALUES (?, 'NOTE') RETURNING id")
                .param(member).query(Long.class).single();
        jdbc.sql("""
                INSERT INTO social_media(owner_id, post_id, position, url, width, height, colour)
                VALUES (?, ?, 0, ?, 64, 48, 0), (?, NULL, NULL, ?, 64, 48, 0)
                """).params(member, post, files.get(2), member, files.getLast()).update();

        profiles.deleteAccount(email);

        assertThat(stored(files.get(2))).exists();
        assertThat(stored(files.getFirst())).doesNotExist();
        assertThat(stored(files.getLast())).doesNotExist();
        assertThat(jdbc.sql("SELECT url FROM social_media WHERE owner_id = ?").param(member)
                .query(String.class).list()).containsExactly(files.get(2));
    }

    /** An avatar, a banner, a post image and a quote-card photo, all of the member. */
    private List<String> everyKindOfFile() {
        String avatar = tracked(profiles.replaceImage(email, ProfileImageKind.AVATAR, png()).avatarUrl());
        String banner = tracked(profiles.replaceImage(email, ProfileImageKind.BANNER, png()).bannerUrl());
        String post = tracked(storage.storeBytes(jpeg(), member, "posts", "jpg"));
        String photo = tracked(storage.storeBytes(jpeg(), member, "quote-cards", "jpg"));

        return List.of(avatar, banner, post, photo);
    }

    /** A picture the service just stored always has its url. */
    private String tracked(@Nullable String url) {
        String present = Objects.requireNonNull(url);
        tracked(stored(present));

        return present;
    }

    private Path tracked(Path file) {
        written.add(file);

        return file;
    }

    private @Nullable String avatarUrl() {
        return jdbc.sql("SELECT avatar_url FROM users WHERE id = ?")
                .param(member)
                .query(String.class)
                .optional()
                .orElse(null);
    }

    private static Path stored(String url) {
        return UPLOADS.resolve(url.substring(PUBLIC_PREFIX.length()));
    }

    private static MockMultipartFile png() {
        return new MockMultipartFile("file", "picture.png", "image/png", image("png"));
    }

    private static byte[] jpeg() {
        return image("jpg");
    }

    private static String sha256(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    private static byte[] image(String format) {
        var bytes = new ByteArrayOutputStream();

        try {
            ImageIO.write(new BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB), format, bytes);
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }

        return bytes.toByteArray();
    }
}
