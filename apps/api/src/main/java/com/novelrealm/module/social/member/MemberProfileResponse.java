package com.novelrealm.module.social.member;

import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.novelrealm.module.catalog.locator.LocatorProjection;
import com.novelrealm.module.catalog.locator.NovelRefResponse;

/**
 * {@code tabs} are the tabs the viewer sees, in their order; {@code ownerOnlyTabs} are those of them members do not
 * see, for the owner only. Everything past the identity is null or empty when the viewer cannot read the profile.
 * {@code followsYou} says the member follows the viewer, who can then follow back. {@code knownFollowers} are up to three
 * of the member's followers whom the viewer follows, out of {@code knownFollowerCount}; none for the owner or a preview.
 * {@code reported} says a report of the member by the viewer is still open. {@code blocked} says the viewer blocked the
 * member, who then shows the identity alone, with no action but the report; a member who blocked the viewer has no
 * profile for them.
 */
public record MemberProfileResponse(MemberSummaryResponse member, MemberAudience audience, boolean privateProfile,
        @Nullable String bannerUrl, @Nullable Long followerCount, @Nullable Long followingCount,
        boolean muted, boolean reported, List<MemberSection> sections, List<MemberAction> actions,
        List<ShowcaseNovelResponse> showcase, List<SharedShelfResponse> sharedShelves,
        List<ProfileTabKind> tabs, List<ProfileTabKind> ownerOnlyTabs, @Nullable String accent,
        @Nullable Long pinnedPostId, @Nullable Instant memberSince, @Nullable Long postCount, boolean followsYou,
        List<MemberFaceResponse> knownFollowers, long knownFollowerCount, boolean blocked) {

    public enum MemberAudience { OWNER, MEMBERS, FOLLOWERS, LIMITED }
    public enum MemberSection { OVERVIEW, ACTIVITY, SHOWCASE, LIBRARY, NOTEBOOK }
    public enum MemberAction { EDIT, SHARE, SETTINGS, FOLLOW, REQUEST_FOLLOW, CANCEL_REQUEST, UNFOLLOW, BLOCK, MUTE, UNMUTE, REPORT }
    public enum ProfileTabKind { QUOTES, COMMENTS, ACTIVITY, LIBRARY, STATS }

    /** {@code novelRef} locates the showcased work at its source, at its default edition. */
    public record ShowcaseNovelResponse(long id, String title, String author, @Nullable String coverImageUrl,
            @Nullable NovelRefResponse novelRef) {

        ShowcaseNovelResponse located(LocatorProjection locators) {
            return new ShowcaseNovelResponse(id, title, author, coverImageUrl, locators.novel(id));
        }
    }

    public record SharedShelfResponse(long id, String name, long novelCount, List<String> coverUrls) {}

    /**
     * A novel of a shared shelf as the member's devices synced it. {@code entryId} names it among the member's own
     * novels and pages the shelf; {@code id} and {@code novelRef} locate its work at the edition the member reads it
     * in, once the catalogue holds that edition, and are null before. {@code source} and {@code address} name it at
     * its site, as the devices do, so that a viewer's phone opens it before the catalogue holds it. A novel of a source
     * of a repository is left out until then.
     */
    public record SharedShelfNovelResponse(long entryId, @Nullable Long id, String title, String author,
            @Nullable String coverImageUrl, @Nullable NovelRefResponse novelRef, String source, String address) {}
}
