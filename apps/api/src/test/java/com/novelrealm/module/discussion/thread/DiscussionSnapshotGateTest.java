package com.novelrealm.module.discussion.thread;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.novelrealm.module.discussion.feedback.CommentSummaryService;
import com.novelrealm.module.passage.annotation.AnchorRequestTest.BlockHashes;
import com.novelrealm.module.social.feed.SocialFeedControllerFixtureTest;

class DiscussionSnapshotGateTest extends SocialFeedControllerFixtureTest {

    @MockitoSpyBean private CommentSummaryService summaries;

    @Test
    void aChapterPageCountsTheMessagesItReadEvenWhenOneIsWithdrawnDuringAssembly() throws Exception {
        String path = "/api/chapters/" + chapter + "/comments";
        long id = call(author, "POST", path, Map.of("body", "Here"), 201).get("id").asLong();
        withdrawDuringRead("/api/comments/" + id);

        var page = get(viewer, path);

        assertThat(page.get("content")).hasSize(1);
        assertThat(page.get("total").asLong()).isOne();
        assertThat(get(viewer, path).get("total").asLong()).isZero();
    }

    @Test
    void aPassageKeepsTheLinksOfTheVersionItRead() throws Exception {
        String path = "/api/chapters/" + chapter + "/passages/";
        String hash = BlockHashes.of("An opening");
        var draft = Map.of("body", "@" + viewer.pseudo(), "mentionedUserIds", List.of(viewer.id()), "blockIndex", 0, "textHash", hash);
        long id = call(author, "POST", path + "comments", draft, 201).get("id").asLong();
        withdrawDuringRead("/api/passages/annotations/" + id);

        var page = get(viewer, path + "0/comments?hash=" + hash);

        assertThat(page.at("/0/body").asString()).isEqualTo("@" + viewer.pseudo());
        assertThat(page.at("/0/mentions/0/userId").asLong()).isEqualTo(viewer.id());
        assertThat(get(viewer, path + "0/comments?hash=" + hash)).isEmpty();
    }

    private void withdrawDuringRead(String path) {
        doAnswer(invocation -> {
            try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
                executor.submit(() -> call(author, "DELETE", path, null, 204)).get(10, TimeUnit.SECONDS);
            }

            return invocation.callRealMethod();
        }).doCallRealMethod().when(summaries).load(any(), anyList(), eq(viewer.id()), any());
    }
}
