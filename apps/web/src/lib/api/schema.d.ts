/**
 * Generated from apps/api/openapi.json by scripts/generate-api-types.mjs: do not edit.
 */
export interface paths {
    "/api/admin/insight/application": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["ApplicationInsight_application"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/insight/chapters": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["ChapterInsight_chapters"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/insight/discussions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["DiscussionInsight_discussions"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/insight/members": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MemberInsight_members"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/insight/members/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MemberInsight_member"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/insight/messages": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["WrittenMessage_messages"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/insight/novels": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["NovelInsight_novels"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/insight/novels/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["NovelInsight_novel"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/insight/overview": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["Overview_overview"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/insight/retention": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["RetentionInsight_retention"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/insight/search": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["InsightSearch_search"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/insight/sources": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["SourceInsight_sources"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/moderation/actions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["ModerationAction_actions"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/moderation/actions/{id}/undo": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["ModerationAction_undoAction"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/moderation/cases": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["ModerationCase_cases"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/moderation/cases/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["ModerationCase_openCase"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/moderation/cases/{id}/decision": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["CaseDecision_decide"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/moderation/members/{id}/pseudo": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["MemberDecision_rename"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/moderation/members/{id}/suspension": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["MemberDecision_suspend"];
        post?: never;
        delete: operations["MemberDecision_lift"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/moderation/members/{id}/team": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["MemberDecision_setTeam"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/moderation/members/{id}/temporary-password": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["MemberDecision_resetPassword"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/moderation/messages/{kind}/{id}/hide": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["CaseDecision_hide"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reports": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["ReportQueue_cases"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reports/submissions/{id}/images/{position}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["ReportQueue_image"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reports/{id}/reviewed": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["ReportQueue_reviewCase"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/reports/{id}/submissions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["ReportQueue_submissions"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/social/posts/{id}/chapter": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["PostModeration_anchor"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/social/posts/{id}/hidden": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["PostModeration_takeDown"];
        post?: never;
        delete: operations["PostModeration_restore"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/works/duplicates": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["DuplicatedNovel_duplicates"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/admin/works/merge": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["WorkMerge_merge"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/auth/login": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["Auth_login"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/auth/logout": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["Auth_logout"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/auth/register": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["Auth_register"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/card-styles": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["CardStyle_list"];
        put?: never;
        post: operations["CardStyle_create"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/card-styles/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["CardStyle_delete"];
        options?: never;
        head?: never;
        patch: operations["CardStyle_update"];
        trace?: never;
    };
    "/api/chapters/{chapterId}/activity": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["PassageActivity_activity"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/chapters/{chapterId}/comments": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["ChapterComment_list"];
        put?: never;
        post: operations["ChapterComment_create"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/chapters/{chapterId}/comments/count": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["ChapterComment_count"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/chapters/{chapterId}/live": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["ChapterLive_live"];
        put: operations["ChapterLive_follow"];
        post?: never;
        delete: operations["ChapterLive_unfollow"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/chapters/{chapterId}/mention-suggestions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["ChapterMention_suggest"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/chapters/{chapterId}/passages/comments": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["PassageComment_comment"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/chapters/{chapterId}/passages/reactions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["PassageActivity_react"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/chapters/{chapterId}/passages/{block}/comments": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["PassageComment_thread"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/chapters/{chapterId}/passages/{block}/mention-suggestions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["PassageMention_suggest"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/chapters/{chapterId}/quotes": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["Quote_listInChapter"];
        put?: never;
        post: operations["Quote_create"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/comments/{commentId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["ChapterComment_delete"];
        options?: never;
        head?: never;
        patch: operations["ChapterComment_update"];
        trace?: never;
    };
    "/api/comments/{commentId}/reactions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["ChapterCommentFeedback_reactors"];
        put: operations["ChapterCommentFeedback_react"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/comments/{commentId}/vote": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["ChapterCommentFeedback_vote"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/community/POST_COMMENT/{id}/reports": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["MemberSafety_reportPostComment"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/community/{kind}/{id}/reports": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["MemberSafety_reportContribution"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/editions/chapters": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["EditionChapter_chaptersAfter"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/gifs/availability": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["Gif_availability"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/gifs/featured": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["Gif_featured"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/gifs/search": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["Gif_search"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/blocks": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MemberSafety_blocks"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/blocks/{memberId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["MemberSafety_block"];
        post?: never;
        delete: operations["MemberSafety_unblock"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/community-terms": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["Composer_acceptTerms"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/devices": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["PushDevice_register"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/devices/remove": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["PushDevice_remove"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/follow-requests": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MemberFollow_requests"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/follow-requests/sent": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MemberFollow_sentRequests"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/follow-requests/summary": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MemberFollow_requestSummary"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/follow-requests/{memberId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["MemberFollow_refuse"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/follow-requests/{memberId}/accept": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["MemberFollow_accept"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/followers/{memberId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["MemberFollow_removeFollower"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/following/{memberId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["MemberFollow_follow"];
        post?: never;
        delete: operations["MemberFollow_unfollow"];
        options?: never;
        head?: never;
        patch: operations["MemberAlerts_update"];
        trace?: never;
    };
    "/api/me/gif-favorites": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["GifFavorite_list"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/gif-favorites/import": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["GifFavorite_importAll"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/gif-favorites/{gifId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["GifFavorite_add"];
        post?: never;
        delete: operations["GifFavorite_remove"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/mutes": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MemberSafety_mutes"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/mutes/{memberId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["MemberSafety_mute"];
        post?: never;
        delete: operations["MemberSafety_unmute"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/pinned-post": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["MemberProfile_pin"];
        post?: never;
        delete: operations["MemberProfile_unpin"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/quotes": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["Quote_list"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/quotes/counts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["Quote_counts"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/reactions/frequent": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["ReactionFrequency_frequent"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/me/social-preferences": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MemberProfile_preferences"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch: operations["MemberProfile_updatePreferences"];
        trace?: never;
    };
    "/api/me/suggestion-dismissals/{memberId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["MemberSuggestion_dismiss"];
        post?: never;
        delete: operations["MemberSuggestion_restore"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/members/search": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MemberFollow_search"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/members/suggestions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MemberSuggestion_suggestions"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/members/{id}/comments": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MemberComments_comments"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/members/{id}/comments/{kind}/{commentId}/reveal": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["MemberComments_reveal"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/members/{id}/followers": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MemberFollow_followers"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/members/{id}/followers-you-know": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MemberFollow_knownFollowers"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/members/{id}/following": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MemberFollow_following"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/members/{id}/posts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["SocialFeed_memberPosts"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/members/{id}/profile": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MemberProfile_profile"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/members/{id}/reports": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["MemberSafety_reportMember"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/members/{id}/shelves/{shelfId}/novels": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MemberProfile_shelfNovels"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/members/{id}/stats": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MemberStats_stats"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/members/{id}/suggestions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MemberSuggestion_similar"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/messaging/candidates": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MessagingCandidate_candidates"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/messaging/candidates/{memberId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MessagingCandidate_candidate"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/messaging/conversations": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["DirectConversation_conversations"];
        put?: never;
        post: operations["DirectConversation_open"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/messaging/conversations/alerts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["DirectConversation_alerts"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/messaging/conversations/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["DirectConversation_conversation"];
        put?: never;
        post?: never;
        delete: operations["DirectConversation_delete"];
        options?: never;
        head?: never;
        patch: operations["DirectConversation_update"];
        trace?: never;
    };
    "/api/messaging/conversations/{id}/accept": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["DirectConversation_accept"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/messaging/conversations/{id}/delivered": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["DirectConversation_delivered"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/messaging/conversations/{id}/messages": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["DirectMessage_messages"];
        put?: never;
        post: operations["DirectMessage_send"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/messaging/conversations/{id}/messages/{messageId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["DirectMessage_message"];
        put?: never;
        post?: never;
        delete: operations["DirectMessage_deleteForMe"];
        options?: never;
        head?: never;
        patch: operations["DirectMessage_edit"];
        trace?: never;
    };
    "/api/messaging/conversations/{id}/messages/{messageId}/anchor": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["DirectMessage_anchor"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/messaging/conversations/{id}/messages/{messageId}/everyone": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["DirectMessage_unsend"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/messaging/conversations/{id}/messages/{messageId}/reaction": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["DirectMessage_react"];
        post?: never;
        delete: operations["DirectMessage_unreact"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/messaging/conversations/{id}/messages/{messageId}/reports": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["MessageReport_reportMessage"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/messaging/conversations/{id}/read": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["DirectConversation_read"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/messaging/conversations/{id}/reports": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["MessageReport_reportConversation"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/messaging/conversations/{id}/request": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["DirectConversation_decline"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/messaging/conversations/{id}/typing": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["DirectConversation_typing"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/messaging/settings": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MessagingSettings_settings"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch: operations["MessagingSettings_update"];
        trace?: never;
    };
    "/api/messaging/stream": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MessagingStream_stream"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/messaging/unread": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MessagingStream_unread"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/notifications": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["Notification_list"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/notifications/comments/{kind}/{commentId}/read": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["Notification_markCommentRead"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/notifications/read-all": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["Notification_markAllRead"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/notifications/stream": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["NotificationStream_stream"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/notifications/unread-count": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["Notification_unreadCount"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/notifications/unread-ids": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["Notification_unreadIds"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/notifications/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["Notification_get"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/notifications/{id}/read": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["Notification_markRead"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/novels/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["Novel_findById"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/novels/{novelId}/comment-counts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["ChapterComment_countsByNovel"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/novels/{novelId}/reviews": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["Review_list"];
        put: operations["Review_upsert"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/novels/{novelId}/reviews/me": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["Review_myReview"];
        put?: never;
        post?: never;
        delete: operations["Review_deleteMine"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/novels/{novelId}/reviews/summary": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["Review_summary"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/passages/annotations/{annotationId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["PassageComment_delete"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/passages/annotations/{annotationId}/anchor": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["AnnotationAnchor_anchor"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/passages/comments/{annotationId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch: operations["PassageComment_updatePassageComment"];
        trace?: never;
    };
    "/api/passages/comments/{annotationId}/reactions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["PassageComment_commentReactors"];
        put: operations["PassageComment_reactToComment"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/passages/comments/{annotationId}/vote": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["PassageComment_voteOnComment"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/passages/emojis": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["PassageActivity_emojis"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/quotes/{quoteId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["Quote_delete"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/quotes/{quoteId}/anchor": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["Quote_anchor"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/quotes/{quoteId}/card": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["QuoteCard_save"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/quotes/{quoteId}/card/photo": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["QuoteCard_savePhoto"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/quotes/{quoteId}/card/prints": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["QuotePrint_create"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/quotes/{quoteId}/spoiler": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["Quote_markSpoiler"];
        post?: never;
        delete: operations["Quote_unmarkSpoiler"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/releases/latest": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["Release_latest"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/sheets": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["Sheet_report"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/sheets/lookup": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["Sheet_lookup"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/comments/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["PostComment_locate"];
        put?: never;
        post?: never;
        delete: operations["PostComment_delete"];
        options?: never;
        head?: never;
        patch: operations["PostComment_update"];
        trace?: never;
    };
    "/api/social/comments/{id}/likes": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["PostLike_ofComment"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/comments/{id}/reactions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["PostComment_reactors"];
        put: operations["PostComment_react"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/comments/{id}/vote": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["PostComment_vote"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/composer": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["Composer_context"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/feed": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["SocialFeed_feed"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/media": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["SocialMedia_upload"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/mention-suggestions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MemberSuggestion_postMentionSuggestions"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/notifications": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["SocialInbox_notifications"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/notifications/active": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["SocialInbox_activeAlerts"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/notifications/alerts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["SocialInbox_alerts"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/notifications/read": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["SocialInbox_readGroup"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/notifications/read-all": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["SocialInbox_markAllRead"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/notifications/targets/{kind}/{id}/read": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["SocialInbox_readTarget"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/notifications/unread": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["SocialInbox_unreadGroup"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/notifications/unread-count": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["SocialInbox_inboxUnreadCount"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/notifications/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["SocialInbox_noticeTarget"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/notifications/{id}/read": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["SocialInbox_markRead"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/notifications/{id}/unread": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["SocialInbox_markUnread"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/posts": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["SocialPublication_publish"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/posts/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["SocialFeed_post"];
        put?: never;
        post?: never;
        delete: operations["SocialPublication_withdraw"];
        options?: never;
        head?: never;
        patch: operations["SocialPublication_updateSocialPost"];
        trace?: never;
    };
    "/api/social/posts/{id}/anchor": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["SocialPublication_anchor"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/posts/{id}/comments": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["PostComment_list"];
        put?: never;
        post: operations["PostComment_create"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/posts/{id}/hidden": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["PostModeration_hide"];
        post?: never;
        delete: operations["PostModeration_unhide"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/posts/{id}/likes": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["PostLike_ofPost"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/posts/{id}/mention-suggestions": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["PostComment_suggest"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/posts/{id}/profile-quote": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["SocialFeed_profileQuote"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/posts/{id}/reaction": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["PostConversation_react"];
        post?: never;
        delete: operations["PostConversation_removeReaction"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/posts/{id}/replies": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["PostConversation_replies"];
        put?: never;
        post: operations["PostConversation_reply"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/posts/{id}/replies/{replyId}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post?: never;
        delete: operations["PostConversation_removeReply"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/posts/{id}/replies/{replyId}/reports": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["MemberSafety_reportReply"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/posts/{id}/reports": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["MemberSafety_reportPost"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/social/posts/{id}/reveal": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["SocialFeed_reveal"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/sync": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["Sync_sync"];
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/sync/covers/{sha256}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["SyncCover_download"];
        put: operations["SyncCover_upload"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/users/me": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["Profile_me"];
        put?: never;
        post?: never;
        delete: operations["Profile_deleteMe"];
        options?: never;
        head?: never;
        patch: operations["Profile_updateMe"];
        trace?: never;
    };
    "/api/users/me/avatar": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["Profile_uploadAvatar"];
        delete: operations["Profile_deleteAvatar"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/users/me/banner": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put?: never;
        post: operations["Profile_uploadBanner"];
        delete: operations["Profile_deleteBanner"];
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/users/me/comments": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["MyComments_list"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/users/me/password": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get?: never;
        put: operations["Profile_changePassword"];
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/users/search": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["User_search"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
    "/api/users/{id}": {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        get: operations["User_findById"];
        put?: never;
        post?: never;
        delete?: never;
        options?: never;
        head?: never;
        patch?: never;
        trace?: never;
    };
}
export type webhooks = Record<string, never>;
export interface components {
    schemas: {
        ActionMailResponse: {
            /** Format: date-time */
            sentAt: string | null;
            text: string;
            waiting: boolean;
        };
        AnnotationAnchorResponse: {
            /** Format: int64 */
            annotationId: number;
            /** Format: int32 */
            blockCount: number;
            /** Format: int32 */
            blockIndex: number;
            /** Format: int64 */
            chapterId: number;
            chapterRef: components["schemas"]["ChapterRefResponse"] | null;
            excerpt: string | null;
            kind: components["schemas"]["PassageAnnotationKind"];
            nextHash: string | null;
            /** Format: int64 */
            novelId: number;
            novelRef: components["schemas"]["NovelRefResponse"] | null;
            prevHash: string | null;
            rangeHash: string | null;
            textHash: string;
        };
        AppVersionInsightResponse: {
            /** Format: int64 */
            activeMembers: number;
            /** Format: int64 */
            members: number;
            /** Format: int64 */
            notificationsEnabled: number;
            status: components["schemas"]["AppVersionStatus"];
            version: string;
        };
        /** @enum {string} */
        AppVersionStatus: "LATEST" | "ACCEPTED" | "BLOCKED";
        ApplicationInsightResponse: {
            latestVersion: string | null;
            minimumVersion: string | null;
            /** Format: int64 */
            notificationsEnabled: number;
            /** Format: int64 */
            phones: number;
            /** Format: int64 */
            upToDate: number;
            versions: components["schemas"]["AppVersionInsightResponse"][];
        };
        /** @enum {string} */
        AudienceChoice: "EVERYONE" | "FOLLOWING" | "NOBODY";
        /** @enum {string} */
        AuthProviderType: "LOCAL" | "GOOGLE";
        BlockActivityResponse: {
            /** Format: int32 */
            blockIndex: number;
            /** Format: int64 */
            commentCount: number;
            myReactions: string[];
            reactions: components["schemas"]["EmojiTallyResponse"][];
        };
        /** @enum {string} */
        CardAlign: "START" | "CENTER" | "END";
        CardCredits: {
            author: boolean;
            chapter: boolean;
            /** @default false */
            chapterTitle?: boolean | null;
            note: string;
            reader: boolean;
            title: boolean;
        };
        /** @enum {string} */
        CardFamily: "SERIF" | "SANS";
        /** @enum {string} */
        CardLayer: "BODY" | "TITLE" | "CHAPTER" | "AUTHOR" | "READER";
        CardLayerPlacement: {
            /** Format: float */
            height: number | null;
            layer: components["schemas"]["CardLayer"];
            /** Format: float */
            scale: number;
            /** Format: float */
            x: number;
            /** Format: float */
            y: number;
        };
        CardLook: {
            align: components["schemas"]["CardAlign"] | null;
            family: components["schemas"]["CardFamily"] | null;
            italic: boolean | null;
            template: components["schemas"]["CardTemplate"];
            tint: components["schemas"]["CardTint"];
        };
        CardMark: {
            /** Format: int32 */
            end: number;
            pen: string;
            /** Format: int32 */
            start: number;
        };
        CardMoves: {
            /** Format: int32 */
            creditX: number;
            /** Format: int32 */
            creditY: number;
            /** Format: int32 */
            textX: number;
            /** Format: int32 */
            textY: number;
        };
        CardPicture: {
            /** Format: float */
            focusX: number | null;
            /** Format: float */
            focusY: number | null;
            source: components["schemas"]["CardPictureSource"];
            /** Format: float */
            zoom: number;
        };
        /** @enum {string} */
        CardPictureSource: "COVER" | "PHOTO";
        CardRange: {
            /** Format: int32 */
            end: number;
            /** Format: int32 */
            start: number;
        };
        /** @enum {string} */
        CardRatio: "PORTRAIT" | "STORY" | "SQUARE";
        CardRecipe: {
            credits: components["schemas"]["CardCredits"];
            look: components["schemas"]["CardRecipeLook"];
            moved: components["schemas"]["CardMoves"];
            picture: components["schemas"]["CardRecipePicture"];
            ratio: string;
            /** Format: int32 */
            schema: number;
            words: components["schemas"]["CardText"];
        };
        CardRecipeLook: {
            accent: string;
            align: string;
            /** Format: int32 */
            blur: number;
            bold: boolean;
            capitals: boolean;
            decor: string;
            /** Format: int32 */
            dim: number | null;
            frame: string;
            frameColor: string;
            glow: string;
            ground: string;
            ink: string;
            italic: boolean;
            mark: string;
            /** Format: int32 */
            markStrength: number | null;
            matter: string;
            /** Format: int32 */
            matterStrength: number;
            place: string;
            selfMarks: boolean;
            signature: string;
            /** Format: float */
            size: number;
            /** Format: float */
            split: number | null;
            style: string;
            tint: string;
            voice: string;
        };
        CardRecipePicture: {
            painting: string | null;
            /** Format: int32 */
            panX: number | null;
            /** Format: int32 */
            panY: number | null;
            source: string;
            /** Format: int32 */
            zoom: number;
        };
        CardRecipeRange: {
            /** Format: int32 */
            end: number;
            /** Format: int32 */
            start: number;
        };
        CardSignature: {
            author: boolean;
            chapterTitle: boolean;
            reader: boolean;
        };
        CardStyleRequest: {
            /** Format: uuid */
            clientId?: string | null;
            first: boolean;
            look: components["schemas"]["CardRecipeLook"];
            name: string;
            painting?: string | null;
        };
        CardStyleResponse: {
            first: boolean;
            /** Format: int64 */
            id: number;
            look: components["schemas"]["CardRecipeLook"];
            name: string;
            painting: string | null;
        };
        /** @enum {string} */
        CardTemplate: "VOILE" | "FENETRE" | "LUEUR" | "CONTREJOUR" | "PAGE";
        CardText: {
            kept: components["schemas"]["CardRecipeRange"] | null;
            marks: components["schemas"]["CardMark"][];
            rewrite: string | null;
            unmarked: boolean;
        };
        /** @enum {string} */
        CardTint: "AUTO" | "PAPER" | "NIGHT" | "PALETTE_1" | "PALETTE_2" | "PALETTE_3";
        CaseMemberResponse: {
            /** Format: int64 */
            id: number;
            /** Format: date-time */
            joinedAt: string;
            /** Format: int64 */
            messages: number;
            pseudo: string;
            /** Format: int64 */
            sanctions: number;
            suspension: components["schemas"]["SuspensionResponse"] | null;
        };
        CaseReportResponse: {
            detail: string | null;
            /** Format: int64 */
            id: number;
            /** Format: int64 */
            memberId: number;
            pseudo: string;
            /** Format: int64 */
            readUpTo: number | null;
            reason: components["schemas"]["ReportReason"];
            /** Format: date-time */
            sentAt: string;
        };
        CaseResponse: {
            counts: string;
            /** Format: int64 */
            id: number;
            kind: string;
            /** Format: int64 */
            targetId: number;
            /** Format: int64 */
            total: number;
        };
        ChangePasswordRequest: {
            currentPassword: string;
            newPassword: string;
        };
        ChapterActivityResponse: {
            blocks: components["schemas"]["BlockActivityResponse"][];
            /** Format: int64 */
            orphanedComments: number;
            passages: components["schemas"]["PassageActivityResponse"][];
        };
        ChapterCommentResponse: {
            /** @default false */
            authorDeleted: boolean;
            avatarUrl: string | null;
            body: string | null;
            /** Format: date-time */
            createdAt: string;
            deleted: boolean;
            /** Format: int64 */
            dislikes: number;
            edited: boolean;
            /** Format: int32 */
            gifHeight: number | null;
            gifId: string | null;
            gifPreviewUrl: string | null;
            gifUrl: string | null;
            /** Format: int32 */
            gifWidth: number | null;
            /** Format: int64 */
            id: number;
            /** Format: int64 */
            likes: number;
            mentions: components["schemas"]["MentionResponse"][];
            mine: boolean;
            myReactions: string[];
            /** Format: int32 */
            myVote: number;
            ownSpoiler?: boolean | null;
            pseudo: string | null;
            reactions: components["schemas"]["EmojiTallyResponse"][];
            /** @default false */
            removable: boolean;
            replies: components["schemas"]["ChapterCommentResponse"][];
            /** @default false */
            spoiler: boolean;
            /** Format: date-time */
            updatedAt: string;
            /** Format: int64 */
            userId: number | null;
        };
        ChapterInsightListResponse: {
            chapters: components["schemas"]["ChapterInsightResponse"][];
            period: components["schemas"]["InsightPeriodResponse"];
        };
        ChapterInsightResponse: {
            /** Format: int64 */
            chapter: number;
            /** Format: int64 */
            chapterComments: number;
            /** Format: int64 */
            chapterId: number;
            /** Format: date-time */
            lastAt: string;
            /** Format: int64 */
            members: number;
            /** Format: int64 */
            novelId: number;
            novelTitle: string;
            /** Format: int64 */
            passageComments: number;
            /** Format: int64 */
            quotes: number;
            /** Format: int64 */
            reactions: number;
            /** Format: int64 */
            spoilers: number;
        };
        ChapterLiveResponse: {
            /** Format: int32 */
            blockIndex: number | null;
            /** Format: int64 */
            chapterId: number;
            kind: components["schemas"]["SourceKind"];
        };
        ChapterQuoteResponse: {
            /** Format: int32 */
            blockIndex: number;
            /** Format: int32 */
            endBlockIndex: number | null;
            /** Format: int32 */
            endOffset: number;
            nextHash: string | null;
            prevHash: string | null;
            quote: components["schemas"]["QuoteResponse"];
            rangeHash: string | null;
            /** Format: int32 */
            startOffset: number;
            textHash: string;
        };
        ChapterRefResponse: {
            address: string;
            /** Format: int64 */
            chapterId: number;
            number: number | null;
            /** Format: int32 */
            ordinal: number;
            title: string;
        };
        CommentCountResponse: {
            /** Format: int64 */
            count: number;
        };
        CommentReactionsResponse: {
            /** Format: int64 */
            commentId: number;
            myReactions: string[];
            reactions: components["schemas"]["EmojiTallyResponse"][];
        };
        CommentVotesResponse: {
            /** Format: int64 */
            commentId: number;
            /** Format: int64 */
            dislikes: number;
            /** Format: int64 */
            likes: number;
            /** Format: int32 */
            myVote: number;
        };
        CommonNovel: {
            coverUrl: string | null;
            /** Format: int64 */
            id: number;
            novelRef: components["schemas"]["NovelRefResponse"] | null;
            title: string;
        };
        CommonNovelsResponse: {
            /** Format: int64 */
            count: number;
            novels: components["schemas"]["CommonNovel"][];
        };
        ComposerContextResponse: {
            chapter: components["schemas"]["SuggestedChapter"] | null;
            finished: components["schemas"]["SuggestedNovel"] | null;
            imagesAllowed: boolean;
            quote: components["schemas"]["SuggestedQuote"] | null;
            termsAccepted: boolean;
        };
        /** @enum {string} */
        ConversationRole: "REPLIED_AUTHOR" | "THREAD_PARTICIPANT" | "PASSAGE_COMMENTER" | "CHAPTER_COMMENTER";
        /** @enum {string} */
        ConversationStatus: "DRAFT" | "ACTIVE" | "INCOMING_REQUEST" | "OUTGOING_REQUEST";
        CreateChapterCommentRequest: {
            body?: string | null;
            /** Format: int32 */
            gifHeight?: number | null;
            gifId?: string | null;
            gifPreviewUrl?: string | null;
            gifUrl?: string | null;
            /** Format: int32 */
            gifWidth?: number | null;
            mentionedUserIds?: number[] | null;
            /** Format: int64 */
            parentId?: number | null;
            spoiler?: boolean | null;
        };
        CreatePassageCommentRequest: {
            /** Format: int32 */
            blockIndex: number;
            body?: string | null;
            excerpt?: string | null;
            /** Format: int32 */
            gifHeight?: number | null;
            gifId?: string | null;
            gifPreviewUrl?: string | null;
            gifUrl?: string | null;
            /** Format: int32 */
            gifWidth?: number | null;
            mentionedUserIds?: number[] | null;
            nextHash?: string | null;
            /** Format: int64 */
            parentId?: number | null;
            prevHash?: string | null;
            spoiler?: boolean | null;
            textHash?: string | null;
        };
        CreateQuoteRequest: {
            /** Format: int32 */
            blockIndex: number;
            /** Format: int32 */
            endBlockIndex?: number | null;
            /** Format: int32 */
            endOffset: number;
            nextHash?: string | null;
            prevHash?: string | null;
            rangeHash?: string | null;
            /** Format: int32 */
            startOffset: number;
            text?: string | null;
            textHash?: string | null;
        };
        CreateSocialPostRequest: {
            /** Format: int64 */
            chapterId?: number | null;
            /** Format: int32 */
            gifHeight?: number | null;
            gifId?: string | null;
            gifPreviewUrl?: string | null;
            gifUrl?: string | null;
            /** Format: int32 */
            gifWidth?: number | null;
            media?: components["schemas"]["PostMediaRequest"][] | null;
            mentionedUserIds?: number[] | null;
            /** Format: int64 */
            novelId?: number | null;
            /** Format: int64 */
            printId?: number | null;
            /** Format: int64 */
            quoteId?: number | null;
            /** Format: int64 */
            reviewId?: number | null;
            spoiler?: boolean | null;
            text?: string | null;
        };
        CursorPageResponseCaseResponse: {
            items: components["schemas"]["CaseResponse"][];
            nextCursor: string | null;
        };
        CursorPageResponseDirectAlertResponse: {
            items: components["schemas"]["DirectAlertResponse"][];
            nextCursor: string | null;
        };
        CursorPageResponseDirectConversationResponse: {
            items: components["schemas"]["DirectConversationResponse"][];
            nextCursor: string | null;
        };
        CursorPageResponseMemberCommentResponse: {
            items: components["schemas"]["MemberCommentResponse"][];
            nextCursor: string | null;
        };
        CursorPageResponseMemberSuggestionResponse: {
            items: components["schemas"]["MemberSuggestionResponse"][];
            nextCursor: string | null;
        };
        CursorPageResponseMemberSummaryResponse: {
            items: components["schemas"]["MemberSummaryResponse"][];
            nextCursor: string | null;
        };
        CursorPageResponseMessagingCandidateResponse: {
            items: components["schemas"]["MessagingCandidateResponse"][];
            nextCursor: string | null;
        };
        CursorPageResponseModerationCaseResponse: {
            items: components["schemas"]["ModerationCaseResponse"][];
            nextCursor: string | null;
        };
        CursorPageResponseSharedShelfNovelResponse: {
            items: components["schemas"]["SharedShelfNovelResponse"][];
            nextCursor: string | null;
        };
        CursorPageResponseSocialPostResponse: {
            items: components["schemas"]["SocialPostResponse"][];
            nextCursor: string | null;
        };
        CursorPageResponseSocialReplyResponse: {
            items: components["schemas"]["SocialReplyResponse"][];
            nextCursor: string | null;
        };
        CursorPageResponseSubmissionResponse: {
            items: components["schemas"]["SubmissionResponse"][];
            nextCursor: string | null;
        };
        /** @enum {string} */
        DeliveryStatus: "SENT" | "DELIVERED" | "SEEN";
        DirectAlertResponse: {
            /** Format: int64 */
            conversationId: number;
            messages: components["schemas"]["PreviewResponse"][];
            /** Format: int64 */
            recipientId: number;
            /** Format: int64 */
            senderId: number;
            senderName: string;
        };
        DirectConversationRequest: {
            /** Format: int64 */
            memberId: number;
        };
        DirectConversationResponse: {
            archived: boolean;
            /** @default false */
            closed: boolean;
            /** Format: int64 */
            id: number;
            lastMessage: components["schemas"]["DirectMessageResponse"] | null;
            member: components["schemas"]["DirectMemberResponse"];
            muted: boolean;
            pinned: boolean;
            status: components["schemas"]["ConversationStatus"];
            /** Format: int64 */
            unreadCount: number;
        };
        DirectMemberResponse: {
            avatarUrl: string | null;
            /** @default false */
            deleted: boolean;
            /** Format: int64 */
            id: number;
            pseudo: string;
        };
        DirectMentionResponse: {
            avatarUrl: string | null;
            /** @default false */
            deleted: boolean;
            handle?: string;
            /** Format: int64 */
            id: number;
            pseudo: string;
        };
        DirectMessagePageResponse: {
            /** Format: int64 */
            afterCursor: number | null;
            /** Format: int64 */
            beforeCursor: number | null;
            items: components["schemas"]["DirectMessageResponse"][];
        };
        DirectMessageRequest: {
            /** Format: uuid */
            clientId: string;
            /** Format: int32 */
            gifHeight?: number | null;
            gifId?: string | null;
            gifPreviewUrl?: string | null;
            gifUrl?: string | null;
            /** Format: int32 */
            gifWidth?: number | null;
            kind: components["schemas"]["MessageKind"];
            mentionedUserIds?: number[] | null;
            /** Format: int64 */
            objectId?: number | null;
            /** Format: int64 */
            printId?: number | null;
            /** Format: int64 */
            quoteMessageId?: number | null;
            /** Format: int64 */
            quotePostId?: number | null;
            /** Format: int64 */
            replyToId?: number | null;
            spoiler?: boolean | null;
            text?: string | null;
        };
        DirectMessageResponse: {
            /** Format: uuid */
            clientId: string | null;
            /** Format: int64 */
            conversationId: number;
            /** Format: date-time */
            createdAt: string;
            /** Format: date-time */
            editedAt: string | null;
            /** Format: int32 */
            gifHeight: number | null;
            gifId: string | null;
            gifPreviewUrl: string | null;
            gifUrl: string | null;
            /** Format: int32 */
            gifWidth: number | null;
            /** Format: int64 */
            id: number;
            kind: components["schemas"]["MessageKind"];
            mentions: components["schemas"]["DirectMentionResponse"][];
            post: components["schemas"]["MessagePostResponse"] | null;
            reactions: components["schemas"]["ReactionResponse"][];
            removed: boolean;
            reply: components["schemas"]["ReplyResponse"] | null;
            /** Format: int64 */
            senderId: number;
            share: components["schemas"]["MessageShareResponse"] | null;
            /** @default false */
            spoiler: boolean;
            /** @default false */
            spoilerHidden: boolean;
            status: components["schemas"]["DeliveryStatus"] | null;
            text: string | null;
        };
        DirectReactionRequest: {
            emoji: string;
        };
        DiscussedNovelResponse: {
            /** Format: int64 */
            chapterComments: number;
            /** Format: int64 */
            comments: number;
            /** Format: int64 */
            members: number;
            /** Format: int64 */
            novelId: number;
            /** Format: int64 */
            passageComments: number;
            /** Format: int64 */
            reviews: number;
            title: string;
        };
        DiscussionInsightResponse: {
            members: components["schemas"]["WritingMemberResponse"][];
            metrics: components["schemas"]["MetricResponse"][];
            novels: components["schemas"]["DiscussedNovelResponse"][];
            period: components["schemas"]["InsightPeriodResponse"];
        };
        DuplicatedNovelListResponse: {
            novels: components["schemas"]["DuplicatedNovelResponse"][];
        };
        DuplicatedNovelResponse: {
            sameAuthor: boolean;
            title: string;
            works: components["schemas"]["DuplicatedWorkResponse"][];
        };
        DuplicatedWorkResponse: {
            author: string;
            /** Format: int64 */
            comments: number;
            /** Format: int64 */
            novelId: number;
            /** Format: int64 */
            readers: number;
            /** Format: int64 */
            reviews: number;
            sources: string[];
            title: string;
        };
        EditRequest: {
            mentionedUserIds?: number[] | null;
            spoiler?: boolean | null;
            text: string;
        };
        EditionAfterRequest: {
            /** Format: int64 */
            afterChapterId?: number | null;
            /** Format: int64 */
            editionId: number;
        };
        EditionChapterResponse: {
            address: string;
            /** Format: int64 */
            id: number;
            name: string;
            number: number | null;
            /** Format: int32 */
            ordinal: number;
            /** Format: date-time */
            publishedAt: string | null;
            /** Format: date-time */
            reportedAt: string;
        };
        EditionChaptersRequest: {
            editions: components["schemas"]["EditionAfterRequest"][];
        };
        EditionChaptersResponse: {
            chapters: components["schemas"]["EditionChapterResponse"][];
            /** Format: int64 */
            editionId: number;
            more: boolean;
        };
        /** @enum {string} */
        EffectiveAudience: "EVERYONE" | "FOLLOWING" | "FOLLOWERS" | "NOBODY";
        EmojiTallyResponse: {
            /** Format: int64 */
            count: number;
            emoji: string;
        };
        ErrorResponse: {
            args: {
                [key: string]: string;
            };
            code: string;
            message: string;
            /** Format: int32 */
            status: number;
            /** Format: date-time */
            timestamp: string;
        };
        /** @enum {string} */
        EventKind: "MESSAGE" | "UPDATED" | "RECEIPT" | "CONVERSATION" | "TYPING" | "REFRESH";
        FieldViolation: {
            args: {
                [key: string]: string;
            };
            code: string;
            field: string;
            message: string;
        };
        FirstStepsResponse: {
            /** Format: int64 */
            finished: number;
            /** Format: int64 */
            joined: number;
            /** Format: int64 */
            keptNovel: number;
            /** Format: int64 */
            opened: number;
            /** Format: int64 */
            readTwoDays: number;
        };
        /**
         * @description The viewer's bell level for a member they follow.
         * @enum {string}
         */
        FollowAlerts: "POSTS" | "POSTS_AND_REPLIES" | "REVIEWS" | "OFF";
        FollowRequestSummaryResponse: {
            faces: components["schemas"]["MemberFaceResponse"][];
            /** Format: int64 */
            received: number;
            /** Format: int64 */
            sent: number;
        };
        FoundMemberResponse: {
            /** Format: int64 */
            id: number;
            pseudo: string;
        };
        FoundNovelResponse: {
            author: string;
            /** Format: int64 */
            id: number;
            title: string;
        };
        FrequentReactionResponse: {
            emoji: string;
            /** Format: double */
            score: number;
        };
        GifAvailabilityResponse: {
            available: boolean;
        };
        GifFavoriteImportRequest: {
            gifs: components["schemas"]["GifFavoriteRequest"][];
        };
        GifFavoriteRequest: {
            /** Format: int32 */
            height: number;
            id: string;
            previewUrl: string;
            title?: string | null;
            url: string;
            /** Format: int32 */
            width: number;
        };
        GifFavoriteResponse: {
            /** Format: date-time */
            addedAt: string;
            /** Format: int32 */
            height: number;
            id: string;
            previewUrl: string;
            title: string | null;
            url: string;
            /** Format: int32 */
            width: number;
        };
        GifPageResponse: {
            next: string;
            results: components["schemas"]["GifResponse"][];
        };
        GifResponse: {
            /** Format: int32 */
            height: number;
            id: string;
            previewUrl: string;
            url: string;
            /** Format: int32 */
            width: number;
        };
        /** @enum {string} */
        InsightGroupType: "ALL" | "MEMBERS" | "TEAM";
        InsightPeriodResponse: {
            /** Format: int32 */
            days: number;
            /** Format: date */
            from: string;
            /** Format: date */
            to: string;
        };
        InsightSearchResponse: {
            members: components["schemas"]["FoundMemberResponse"][];
            novels: components["schemas"]["FoundNovelResponse"][];
        };
        /** @enum {string} */
        Kind: "CHAPTER" | "PASSAGE";
        LanguageInsightResponse: {
            /** Format: int64 */
            activeMembers: number;
            /** Format: int64 */
            finishedChapters: number;
            language: string | null;
            /** Format: int64 */
            messages: number;
            /** Format: int64 */
            newMembers: number;
            /** Format: int64 */
            readers: number;
            /** Format: int64 */
            readingTimeMs: number;
        };
        LatestReleaseResponse: {
            apkUrl: string | null;
            minimumVersion: string | null;
            notesUrl: string | null;
            version: string | null;
        };
        LikerResponse: {
            /** @default false */
            authorDeleted: boolean;
            avatarUrl: string | null;
            mine: boolean;
            pseudo: string;
            /** Format: int64 */
            userId: number;
        };
        LoginRequest: {
            /** Format: email */
            email: string;
            password: string;
        };
        LoginResponse: {
            admin: boolean;
            avatarUrl: string | null;
            bannerUrl: string | null;
            bio: string | null;
            /** Format: date-time */
            createdAt: string;
            email: string | null;
            /** Format: int64 */
            id: number;
            language: string | null;
            provider: components["schemas"]["AuthProviderType"];
            pseudo: string;
            token: string;
        };
        /** @enum {string} */
        MemberAction: "EDIT" | "SHARE" | "SETTINGS" | "FOLLOW" | "REQUEST_FOLLOW" | "CANCEL_REQUEST" | "UNFOLLOW" | "BLOCK" | "MUTE" | "UNMUTE" | "REPORT";
        /** @enum {string} */
        MemberActivityStatus: "SUSPENDED" | "NEW" | "ACTIVE" | "PAUSED" | "GONE";
        MemberAlertsRequest: {
            alerts: components["schemas"]["FollowAlerts"];
        };
        /** @enum {string} */
        MemberAudience: "OWNER" | "MEMBERS" | "FOLLOWERS" | "LIMITED";
        /** @enum {string} */
        MemberCommentKind: "CHAPTER" | "PASSAGE";
        MemberCommentResponse: {
            /** Format: int32 */
            blockIndex: number | null;
            body: string | null;
            /** Format: int64 */
            chapterId: number;
            /** Format: int32 */
            chapterNumber: number;
            chapterRef: components["schemas"]["ChapterRefResponse"] | null;
            chapterTitle: string;
            /** Format: date-time */
            createdAt: string;
            edited: boolean;
            gifPreviewUrl: string | null;
            gifUrl: string | null;
            /** Format: int64 */
            id: number;
            kind: components["schemas"]["MemberCommentKind"];
            /** Format: int64 */
            likes: number;
            mentions: components["schemas"]["MentionResponse"][];
            nextHash: string | null;
            novelCoverUrl: string | null;
            /** Format: int64 */
            novelId: number;
            novelRef: components["schemas"]["NovelRefResponse"] | null;
            novelTitle: string;
            passageExcerpt: string | null;
            prevHash: string | null;
            reply: boolean;
            /** Format: int64 */
            replyCount: number;
            spoiler: boolean;
            spoilerHidden: boolean;
            textHash: string | null;
        };
        MemberFaceResponse: {
            avatarUrl: string | null;
            /** Format: int64 */
            id: number;
            pseudo: string;
        };
        MemberFollowResponse: {
            alerts?: components["schemas"]["FollowAlerts"] | null;
            relation: components["schemas"]["MemberRelationStatus"];
        };
        MemberInsightDetailResponse: {
            language: string | null;
            member: components["schemas"]["MemberInsightResponse"];
            metrics: components["schemas"]["MetricResponse"][];
            notificationsEnabled: boolean | null;
            novels: components["schemas"]["MemberNovelInsightResponse"][];
            passwordAccount: boolean;
            period: components["schemas"]["InsightPeriodResponse"];
            sources: string[];
            suspension: components["schemas"]["SuspensionResponse"] | null;
            team: boolean;
            /** Format: int64 */
            writtenMessages: number;
        };
        MemberInsightListResponse: {
            members: components["schemas"]["MemberInsightResponse"][];
            period: components["schemas"]["InsightPeriodResponse"];
        };
        MemberInsightResponse: {
            appVersion: string | null;
            /** Format: int64 */
            finishedChapters: number;
            /** Format: int64 */
            id: number;
            /** Format: date-time */
            joinedAt: string;
            lastNovelTitle: string | null;
            /** Format: date-time */
            lastSeenAt: string;
            lastSource: string | null;
            /** Format: int64 */
            libraryNovels: number;
            /** Format: int64 */
            messages: number;
            opened: boolean;
            privateProfile: boolean;
            pseudo: string;
            /** Format: int64 */
            readingDays: number;
            /** Format: int64 */
            readingTimeMs: number;
            recentDays: number[];
            status: components["schemas"]["MemberActivityStatus"];
        };
        MemberNovelInsightResponse: {
            /** Format: int64 */
            chapter: number;
            /** Format: int64 */
            chapters: number;
            kept: boolean;
            /** Format: date-time */
            lastReadAt: string | null;
            /** Format: int64 */
            novelId: number | null;
            /** Format: int64 */
            readingDays: number;
            /** Format: int64 */
            readingTimeMs: number;
            source: string;
            title: string | null;
        };
        MemberProfileResponse: {
            accent: string | null;
            actions: components["schemas"]["MemberAction"][];
            audience: components["schemas"]["MemberAudience"];
            bannerUrl: string | null;
            blocked: boolean;
            /** Format: int64 */
            followerCount: number | null;
            /** Format: int64 */
            followingCount: number | null;
            followsYou: boolean;
            /** Format: int64 */
            knownFollowerCount: number;
            knownFollowers: components["schemas"]["MemberFaceResponse"][];
            member: components["schemas"]["MemberSummaryResponse"];
            /** Format: date-time */
            memberSince: string | null;
            muted: boolean;
            ownerOnlyTabs: components["schemas"]["ProfileTabKind"][];
            /** Format: int64 */
            pinnedPostId: number | null;
            /** Format: int64 */
            postCount: number | null;
            privateProfile: boolean;
            reported: boolean;
            sections: components["schemas"]["MemberSection"][];
            sharedShelves: components["schemas"]["SharedShelfResponse"][];
            showcase: components["schemas"]["ShowcaseNovelResponse"][];
            tabs: components["schemas"]["ProfileTabKind"][];
        };
        /** @enum {string} */
        MemberRelationStatus: "SELF" | "NONE" | "REQUESTED" | "FOLLOWING";
        /** @enum {string} */
        MemberSection: "OVERVIEW" | "ACTIVITY" | "SHOWCASE" | "LIBRARY" | "NOTEBOOK";
        MemberStatsResponse: {
            /** Format: int64 */
            chaptersRead: number;
            /** Format: int64 */
            currentStreak: number | null;
            days: components["schemas"]["StatsDayResponse"][] | null;
            hours: number[] | null;
            /** Format: int64 */
            longestStreak: number | null;
            months: components["schemas"]["StatsMonthResponse"][];
            /** Format: int64 */
            novelsCompleted: number;
            period: components["schemas"]["StatsPeriod"];
            /** Format: int64 */
            readingDays: number;
            /** Format: int64 */
            readingTimeMs: number;
            topNovels: components["schemas"]["StatsNovelResponse"][];
            /** Format: int32 */
            year: number | null;
        };
        MemberSuggestionResponse: {
            member: components["schemas"]["MemberSummaryResponse"];
            reason: components["schemas"]["SuggestionReasonResponse"] | null;
        };
        MemberSummaryResponse: {
            alerts?: components["schemas"]["FollowAlerts"] | null;
            avatarUrl: string | null;
            bio: string | null;
            followsYou: boolean;
            /** Format: int64 */
            id: number;
            /** @default false */
            muted: boolean;
            privateProfile: boolean;
            pseudo: string;
            relation: components["schemas"]["MemberRelationStatus"];
        };
        MentionResponse: {
            handle: string;
            pseudo: string;
            /** Format: int64 */
            userId: number;
        };
        MentionSuggestionResponse: {
            avatarUrl: string | null;
            /** Format: int64 */
            id: number;
            pseudo: string;
            role: components["schemas"]["ConversationRole"] | null;
        };
        /** @enum {string} */
        MessageKind: "TEXT" | "GIF" | "NOVEL" | "CHAPTER" | "QUOTE" | "POST";
        MessagePostResponse: {
            author: components["schemas"]["DirectMemberResponse"] | null;
            available: boolean;
            bookTitle: string | null;
            /** Format: int32 */
            chapterNumber?: number | null;
            excerpt: string | null;
            post?: components["schemas"]["SocialPostResponse"] | null;
            /** Format: int64 */
            postId: number;
            /** @default false */
            quoted: boolean;
            /** Format: int32 */
            rating?: number | null;
            spoiler: boolean;
            spoilerHidden: boolean;
            thumbnailUrl: string | null;
        };
        MessageShareResponse: {
            /** Format: int32 */
            blockIndex: number | null;
            card?: components["schemas"]["QuoteCardResponse"] | null;
            /** Format: int64 */
            chapterId: number | null;
            /** Format: int32 */
            chapterNumber: number | null;
            chapterRef: components["schemas"]["ChapterRefResponse"] | null;
            chapterSourceNumber?: number | null;
            chapterTitle?: string | null;
            /** @default false */
            chapterUnnumbered?: boolean | null;
            coverUrl: string | null;
            novelAuthor?: string | null;
            /** Format: int64 */
            novelId: number;
            novelRef: components["schemas"]["NovelRefResponse"] | null;
            novelTitle: string;
            print?: components["schemas"]["QuotePrintResponse"] | null;
            quoteAuthor?: components["schemas"]["DirectMemberResponse"] | null;
            /** Format: int64 */
            quoteId: number | null;
            /** Format: int64 */
            quotePostId?: number | null;
            quoteText: string | null;
            spoiler: boolean;
            spoilerHidden: boolean;
        };
        MessagingCandidateResponse: {
            bio: string | null;
            commonNovels: components["schemas"]["CommonNovelsResponse"] | null;
            /** Format: int64 */
            conversationId: number | null;
            following: boolean;
            followsYou: boolean;
            member: components["schemas"]["DirectMemberResponse"];
            reach: components["schemas"]["MessagingReach"];
        };
        /** @enum {string} */
        MessagingReach: "OPEN" | "REQUEST" | "PENDING" | "CLOSED";
        MessagingSettingsRequest: {
            pushPreviews?: boolean | null;
            readReceipts?: boolean | null;
            useProfileDefault?: boolean | null;
            whoCanWrite?: components["schemas"]["AudienceChoice"] | null;
        };
        MessagingSettingsResponse: {
            defaultAudience: components["schemas"]["EffectiveAudience"];
            effectiveAudience: components["schemas"]["EffectiveAudience"];
            pushPreviews: boolean;
            readReceipts: boolean;
            whoCanWrite: components["schemas"]["AudienceChoice"] | null;
        };
        MessagingStreamResponse: {
            /** Format: int64 */
            conversationId: number | null;
            /** Format: date-time */
            expiresAt: string | null;
            kind: components["schemas"]["EventKind"];
            /** Format: int64 */
            messageId: number | null;
            typing: boolean | null;
        };
        /** @enum {string} */
        MetricKind: "READERS" | "READING_TIME" | "FINISHED_CHAPTERS" | "NOVELS_READ" | "READING_DAYS" | "TIME_PER_READER" | "TIME_PER_READING_DAY" | "NEW_MEMBERS" | "MESSAGES" | "WRITERS" | "PASSAGE_COMMENTS" | "CHAPTER_COMMENTS" | "REVIEWS" | "FEED_MESSAGES" | "REACTIONS" | "QUOTES";
        MetricResponse: {
            daily: number[];
            kind: components["schemas"]["MetricKind"];
            previousDaily: number[];
            /** Format: int64 */
            previousTotal: number | null;
            /** Format: int64 */
            total: number;
            /** Format: date */
            trackedSince: string | null;
        };
        /** @enum {string} */
        ModerationActionKind: "DISMISSED" | "MARKED_SPOILER" | "HID_MESSAGE" | "HID_UNTIL_CHAPTER" | "CLEARED_PROFILE" | "WARNED" | "SUSPENDED" | "LIFTED_SUSPENSION" | "RENAMED" | "RESET_PASSWORD";
        ModerationActionPageResponse: {
            actions: components["schemas"]["ModerationActionResponse"][];
            /** Format: int64 */
            total: number;
        };
        ModerationActionResponse: {
            admin: string | null;
            detail: string | null;
            /** Format: date-time */
            doneAt: string;
            /** Format: int64 */
            id: number;
            kind: components["schemas"]["ModerationActionKind"];
            mail: components["schemas"]["ActionMailResponse"] | null;
            /** Format: int64 */
            memberId: number;
            pseudo: string;
            reason: components["schemas"]["ReportReason"] | null;
            suspension: components["schemas"]["SuspensionLengthType"] | null;
            undoable: boolean;
            /** Format: date-time */
            undoneAt: string | null;
        };
        ModerationCaseDetailResponse: {
            /** Format: int64 */
            chapter: number | null;
            /** Format: int64 */
            chapters: number;
            /** Format: int32 */
            images: number;
            member: components["schemas"]["CaseMemberResponse"];
            moves: components["schemas"]["ModerationMoveKind"][];
            /** Format: int64 */
            novelId: number | null;
            novelTitle: string | null;
            reports: components["schemas"]["CaseReportResponse"][];
            summary: components["schemas"]["ModerationCaseResponse"];
            thread: components["schemas"]["ThreadLineResponse"][];
        };
        ModerationCaseResponse: {
            excerpt: string | null;
            /** Format: int64 */
            id: number;
            kind: components["schemas"]["Target"];
            /** Format: int64 */
            memberId: number;
            pseudo: string;
            reason: components["schemas"]["ReportReason"];
            /** Format: date-time */
            reportedAt: string;
            /** Format: int64 */
            reports: number;
        };
        ModerationDecisionRequest: {
            /** Format: int64 */
            chapter?: number | null;
            message?: string | null;
            move: components["schemas"]["ModerationMoveKind"];
            reason: components["schemas"]["ReportReason"];
            suspension?: components["schemas"]["SuspensionLengthType"] | null;
        };
        /** @enum {string} */
        ModerationMoveKind: "DISMISS" | "WARN" | "MARK_SPOILER" | "HIDE" | "HIDE_UNTIL_CHAPTER" | "CLEAR_PROFILE";
        MyCommentResponse: {
            /** Format: int32 */
            blockIndex: number | null;
            body: string;
            /** Format: int64 */
            chapterId: number;
            /** Format: int32 */
            chapterNumber: number;
            chapterRef: components["schemas"]["ChapterRefResponse"] | null;
            chapterTitle: string;
            /** Format: date-time */
            createdAt: string;
            gifPreviewUrl: string | null;
            gifUrl: string | null;
            /** Format: int64 */
            id: number;
            kind: components["schemas"]["Kind"];
            nextHash: string | null;
            novelCoverUrl: string | null;
            /** Format: int64 */
            novelId: number;
            novelRef: components["schemas"]["NovelRefResponse"] | null;
            novelTitle: string;
            passageExcerpt: string | null;
            prevHash: string | null;
            reply: boolean;
            spoiler: boolean;
            textHash: string | null;
        };
        NewMemberResponse: {
            /** Format: int64 */
            finishedChapters: number;
            firstNovelTitle: string | null;
            firstSource: string | null;
            /** Format: int64 */
            id: number;
            /** Format: date-time */
            joinedAt: string;
            pseudo: string;
            /** Format: int64 */
            readingTimeMs: number;
        };
        NotificationReadResponse: {
            /** Format: int32 */
            marked: number;
            /** Format: int64 */
            unreadCount: number;
        };
        NotificationResponse: {
            actorAvatarUrl: string | null;
            /** @default false */
            actorDeleted: boolean;
            /** Format: int64 */
            actorId: number | null;
            actorPseudo: string | null;
            /** Format: int32 */
            blockIndex: number | null;
            /** Format: int64 */
            chapterId: number | null;
            /** Format: int32 */
            chapterNumber: number | null;
            chapterRef: components["schemas"]["ChapterRefResponse"] | null;
            chapterTitle: string | null;
            /** Format: int64 */
            commentId: number | null;
            commentKind: components["schemas"]["SourceKind"] | null;
            /** Format: date-time */
            createdAt: string;
            /** Format: int32 */
            eventCount: number;
            excerpt: string | null;
            /** Format: int64 */
            id: number;
            novelCoverUrl: string | null;
            /** Format: int64 */
            novelId: number | null;
            novelRef: components["schemas"]["NovelRefResponse"] | null;
            novelTitle: string | null;
            read: boolean;
            /** Format: int64 */
            seq: number;
            type: components["schemas"]["NotificationType"];
        };
        NotificationStreamResponse: {
            /** Format: int64 */
            seq: number;
            /** Format: int64 */
            unreadCount: number;
        };
        /** @enum {string} */
        NotificationType: "COMMENT_REPLY" | "MENTION" | "REACTION";
        NovelFaceResponse: {
            coverUrl: string | null;
            /** Format: int64 */
            id: number;
            novelRef: components["schemas"]["NovelRefResponse"] | null;
            title: string;
        };
        NovelInsightDetailResponse: {
            author: string;
            /** Format: int64 */
            chapters: number;
            commentedChapters: components["schemas"]["ChapterInsightResponse"][];
            /** Format: int64 */
            libraryMembers: number;
            metrics: components["schemas"]["MetricResponse"][];
            /** Format: int64 */
            novelId: number;
            /** Format: int64 */
            openedMembers: number;
            period: components["schemas"]["InsightPeriodResponse"];
            /** Format: double */
            rating: number | null;
            readers: components["schemas"]["NovelReaderResponse"][];
            reviews: components["schemas"]["NovelReviewResponse"][];
            sheets: components["schemas"]["NovelSheetResponse"][];
            steps: components["schemas"]["ReadingStepResponse"][];
            title: string;
        };
        NovelInsightListResponse: {
            novels: components["schemas"]["NovelInsightResponse"][];
            period: components["schemas"]["InsightPeriodResponse"];
            /** Format: int64 */
            readers: number;
        };
        NovelInsightResponse: {
            author: string | null;
            /** Format: int64 */
            comments: number;
            duplicated: boolean;
            /** Format: int64 */
            finishedChapters: number;
            /** Format: int64 */
            libraryMembers: number;
            /** Format: int64 */
            novelId: number | null;
            /** Format: int64 */
            previousReaders: number | null;
            /** Format: int64 */
            reactions: number;
            /** Format: int64 */
            readers: number;
            /** Format: int64 */
            readingTimeMs: number;
            sources: string[];
            title: string;
        };
        NovelQuoteCountResponse: {
            /** Format: int64 */
            count: number;
            /** Format: int64 */
            novelId: number;
            novelRef: components["schemas"]["NovelRefResponse"] | null;
            novelTitle: string;
        };
        NovelReaderResponse: {
            /** Format: int64 */
            chapter: number;
            /** Format: int64 */
            comments: number;
            kept: boolean;
            /** Format: date-time */
            lastReadAt: string | null;
            /** Format: int64 */
            memberId: number;
            pseudo: string;
            /** Format: int64 */
            readingDays: number;
            /** Format: int64 */
            readingTimeMs: number;
            source: string;
        };
        NovelRefResponse: {
            address: string;
            cover: string | null;
            /** Format: int64 */
            editionId: number;
            language: string;
            /** Format: int64 */
            novelId: number;
            source: string;
            title: string;
        };
        NovelReviewResponse: {
            body: string | null;
            /** Format: int64 */
            chapter: number | null;
            /** Format: int64 */
            memberId: number;
            pseudo: string;
            /** Format: int32 */
            rating: number;
            /** Format: int64 */
            reviewId: number;
            /** @default false */
            spoiler: boolean;
            /** Format: date-time */
            writtenAt: string;
        };
        NovelSheetResponse: {
            /** Format: int64 */
            comments: number;
            current: boolean;
            language: string;
            /** Format: int64 */
            novelId: number;
            /** Format: int64 */
            readers: number;
            /** Format: int64 */
            reviews: number;
            source: string;
        };
        OverviewResponse: {
            firstSteps: components["schemas"]["FirstStepsResponse"];
            languages: components["schemas"]["LanguageInsightResponse"][];
            metrics: components["schemas"]["MetricResponse"][];
            newestMembers: components["schemas"]["NewMemberResponse"][];
            period: components["schemas"]["InsightPeriodResponse"];
            todo: components["schemas"]["OverviewTodoResponse"];
        };
        OverviewTodoResponse: {
            /** Format: int64 */
            duplicatedNovels: number;
            /** Format: int64 */
            reports: number;
            /** Format: int64 */
            unopenedMembers: number;
        };
        PageResponseChapterCommentResponse: {
            content: components["schemas"]["ChapterCommentResponse"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            total?: number | null;
            /** Format: int64 */
            totalElements: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseLikerResponse: {
            content: components["schemas"]["LikerResponse"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalElements: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseMyCommentResponse: {
            content: components["schemas"]["MyCommentResponse"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalElements: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseNotificationResponse: {
            content: components["schemas"]["NotificationResponse"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalElements: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseQuoteResponse: {
            content: components["schemas"]["QuoteResponse"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalElements: number;
            /** Format: int32 */
            totalPages: number;
        };
        PageResponseReviewResponse: {
            content: components["schemas"]["ReviewResponse"][];
            /** Format: int32 */
            page: number;
            /** Format: int32 */
            size: number;
            /** Format: int64 */
            totalElements: number;
            /** Format: int32 */
            totalPages: number;
        };
        PassageActivityResponse: {
            /** Format: int32 */
            blockIndex: number;
            /** Format: int64 */
            commentCount: number;
            myReactions: string[];
            nextHash: string | null;
            prevHash: string | null;
            reactions: components["schemas"]["EmojiTallyResponse"][];
            textHash: string;
        };
        /** @enum {string} */
        PassageAnnotationKind: "REACTION" | "COMMENT" | "HIGHLIGHT" | "QUOTE";
        PassageCommentResponse: {
            /** @default false */
            authorDeleted: boolean;
            avatarUrl: string | null;
            body: string;
            /** Format: date-time */
            createdAt: string;
            /** @default false */
            deleted: boolean;
            /** Format: int64 */
            dislikes: number;
            /** @default false */
            edited: boolean;
            /** Format: int32 */
            gifHeight: number | null;
            gifId: string | null;
            gifPreviewUrl: string | null;
            gifUrl: string | null;
            /** Format: int32 */
            gifWidth: number | null;
            /** Format: int64 */
            id: number;
            /** Format: int64 */
            likes: number;
            mentions: components["schemas"]["MentionResponse"][];
            mine: boolean;
            myReactions: string[];
            /** Format: int32 */
            myVote: number;
            ownSpoiler?: boolean | null;
            pseudo: string | null;
            reactions: components["schemas"]["EmojiTallyResponse"][];
            replies: components["schemas"]["PassageCommentResponse"][];
            spoiler: boolean;
            /** Format: int64 */
            userId: number;
        };
        PassageReactionResponse: {
            /** Format: int32 */
            blockIndex: number;
            myReactions: string[];
            nextHash: string | null;
            prevHash: string | null;
            reactions: components["schemas"]["EmojiTallyResponse"][];
            textHash: string;
        };
        PinnedPostRequest: {
            /** Format: int64 */
            postId: number;
        };
        PostBookResponse: {
            author: string | null;
            /** Format: int64 */
            chapterId: number | null;
            /** Format: int32 */
            chapterNumber: number | null;
            chapterRef: components["schemas"]["ChapterRefResponse"] | null;
            chapterSourceNumber?: number | null;
            chapterTitle: string | null;
            /** @default false */
            chapterUnnumbered: boolean;
            coverImageUrl: string | null;
            /** Format: int64 */
            novelId: number;
            novelRef: components["schemas"]["NovelRefResponse"] | null;
            title: string;
        };
        PostChapterRequest: {
            /** Format: int64 */
            chapterId: number;
        };
        PostCommentLocationResponse: {
            comment: components["schemas"]["ChapterCommentResponse"];
            /** Format: int32 */
            page: number;
            /** Format: int64 */
            postId: number;
            /** Format: int64 */
            rootId: number;
            /** Format: int32 */
            size: number;
        };
        PostContentResponse: {
            card: components["schemas"]["QuoteCardResponse"] | null;
            gif?: components["schemas"]["PostGifResponse"] | null;
            media: components["schemas"]["PostMediaResponse"][];
            mentions: components["schemas"]["MentionResponse"][];
            print?: components["schemas"]["QuotePrintResponse"] | null;
            /** Format: int64 */
            quoteId: number | null;
            quotedText: string | null;
            /** Format: int32 */
            rating: number | null;
            /** Format: int64 */
            reviewId: number | null;
            reviewText: string | null;
            text: string | null;
        };
        PostGifResponse: {
            /** Format: int32 */
            height: number | null;
            id: string | null;
            previewUrl: string;
            url: string;
            /** Format: int32 */
            width: number | null;
        };
        PostMediaRequest: {
            alt?: string | null;
            /** Format: int64 */
            id: number;
        };
        PostMediaResponse: {
            alt: string | null;
            /** Format: int32 */
            colour: number;
            /** Format: int32 */
            height: number;
            url: string;
            /** Format: int32 */
            width: number;
        };
        /** @enum {string} */
        PostShape: "TEXT" | "QUOTE" | "IMAGES";
        PostVeilResponse: {
            /** Format: int32 */
            colour: number | null;
            /** Format: int32 */
            rating?: number | null;
            /** Format: float */
            ratio: number | null;
            /** Format: int64 */
            reviewId: number | null;
            shape: components["schemas"]["PostShape"];
        };
        PreferencesRequest: {
            archived?: boolean | null;
            muted?: boolean | null;
            pinned?: boolean | null;
        };
        PreviewResponse: {
            /** Format: int64 */
            messageId: number;
            preview: string;
            previewKind: string;
            /** Format: int64 */
            sentAt: number;
            /** @default false */
            spoilerHidden: boolean;
        };
        PrintUpload: {
            current: boolean;
            /** Format: binary */
            image: Blob;
            /** Format: binary */
            photo?: Blob | null;
            recipe: components["schemas"]["CardRecipe"];
        };
        /** @enum {string} */
        ProfileTabKind: "QUOTES" | "COMMENTS" | "ACTIVITY" | "LIBRARY" | "STATS";
        PushDeviceRemovalRequest: {
            token: string;
        };
        PushDeviceRequest: {
            appVersion?: string | null;
            directEnabled?: boolean | null;
            /** @description Comma-separated disabled kinds. FOLLOWED_POST covers followed posts and replies. MENTION covers posts and comments. */
            disabledKinds?: string | null;
            notificationsEnabled: boolean;
            reactionsEnabled: boolean;
            socialEnabled: boolean;
            /** Format: uuid */
            syncDeviceId?: string | null;
            token: string;
        };
        QuoteAnchorResponse: {
            alive: boolean;
            /** Format: int32 */
            blockCount: number;
            /** Format: int32 */
            blockIndex: number;
            /** Format: int64 */
            chapterId: number;
            chapterRef: components["schemas"]["ChapterRefResponse"] | null;
            nextHash: string | null;
            /** Format: int64 */
            novelId: number;
            novelRef: components["schemas"]["NovelRefResponse"] | null;
            prevHash: string | null;
            rangeHash: string | null;
            textHash: string;
        };
        QuoteCardDesign: {
            kept: components["schemas"]["CardRange"] | null;
            layout: components["schemas"]["CardLayerPlacement"][] | null;
            look: components["schemas"]["CardLook"];
            marks: components["schemas"]["CardRange"][] | null;
            picture: components["schemas"]["CardPicture"];
            ratio: components["schemas"]["CardRatio"];
            rewrite: string | null;
            /** Format: int32 */
            schema: number;
            signature: components["schemas"]["CardSignature"];
        };
        QuoteCardResponse: {
            design: components["schemas"]["QuoteCardDesign"];
            photoUrl: string | null;
            /** Format: date-time */
            updatedAt: string;
        };
        QuotePrintResponse: {
            /** Format: date-time */
            createdAt: string;
            /** Format: int32 */
            height: number;
            /** Format: int64 */
            id: number;
            imageUrl: string;
            photoUrl: string | null;
            recipe: components["schemas"]["CardRecipe"];
            /** Format: date-time */
            selectedAt?: string | null;
            /** Format: int32 */
            width: number;
        };
        QuoteResponse: {
            card: components["schemas"]["QuoteCardResponse"] | null;
            /** Format: int64 */
            chapterId: number;
            /** Format: int32 */
            chapterNumber: number;
            chapterRef: components["schemas"]["ChapterRefResponse"] | null;
            chapterTitle: string;
            /** Format: date-time */
            createdAt: string;
            /** Format: int64 */
            id: number;
            novelAuthor: string | null;
            novelCoverUrl: string | null;
            /** Format: int64 */
            novelId: number;
            novelRef: components["schemas"]["NovelRefResponse"] | null;
            novelTitle: string;
            print?: components["schemas"]["QuotePrintResponse"] | null;
            /** Format: int64 */
            publishedPostId: number | null;
            quotedText: string;
            spoiler: boolean;
        };
        ReactToCommentRequest: {
            active?: boolean | null;
            emoji: string;
        };
        ReactToPassageRequest: {
            active?: boolean | null;
            /** Format: int32 */
            blockIndex: number;
            emoji: string;
            nextHash?: string | null;
            prevHash?: string | null;
            textHash?: string | null;
        };
        ReactionResponse: {
            emoji: string;
            /** Format: int64 */
            userId: number;
        };
        ReactorResponse: {
            /** @default false */
            authorDeleted: boolean;
            avatarUrl: string | null;
            emoji: string;
            mine: boolean;
            pseudo: string;
            /** Format: int64 */
            userId: number;
        };
        ReadingStepResponse: {
            /** Format: int64 */
            fromChapter: number;
            /** Format: int64 */
            members: number;
            /** Format: int64 */
            stillReading: number;
            /** Format: int64 */
            stopped: number;
            /** Format: int64 */
            toChapter: number;
        };
        ReceiptRequest: {
            /** Format: int64 */
            messageId: number;
        };
        RegisterRequest: {
            /** Format: email */
            email: string;
            password: string;
            pseudo: string;
        };
        RenameMemberRequest: {
            pseudo: string;
        };
        ReplyResponse: {
            excerpt: string | null;
            /** Format: int64 */
            id: number;
            kind: components["schemas"]["MessageKind"];
            removed: boolean;
            /** Format: int64 */
            senderId: number;
            /** @default false */
            spoilerHidden: boolean;
        };
        /** @enum {string} */
        ReportReason: "SPOILER" | "HARASSMENT" | "INAPPROPRIATE" | "SPAM" | "OTHER" | "IMPERSONATION";
        ReportedChapterResponse: {
            address: string;
            /** Format: int32 */
            chapterNumber: number;
            /** Format: int64 */
            id: number;
            sourceNumber: number | null;
        };
        RetentionGroupResponse: {
            /** Format: double */
            finishedShare: number;
            /** Format: double */
            keptShare: number;
            label: string | null;
            marks: components["schemas"]["RetentionMarkResponse"][];
            /** Format: int64 */
            members: number;
        };
        RetentionInsightResponse: {
            curve: number[];
            firstNovels: components["schemas"]["RetentionGroupResponse"][];
            firstSources: components["schemas"]["RetentionGroupResponse"][];
            firstSteps: components["schemas"]["FirstStepsResponse"];
            languages: components["schemas"]["RetentionGroupResponse"][];
            marks: components["schemas"]["RetentionMarkResponse"][];
            period: components["schemas"]["InsightPeriodResponse"];
            /** Format: int64 */
            unopened: number;
            weeks: components["schemas"]["RetentionWeekResponse"][];
        };
        RetentionMarkResponse: {
            /** Format: int32 */
            day: number;
            /** Format: int64 */
            members: number;
            /** Format: double */
            share: number | null;
        };
        RetentionWeekResponse: {
            marks: components["schemas"]["RetentionMarkResponse"][];
            /** Format: int64 */
            members: number;
            /** Format: date */
            weekStart: string;
        };
        ReviewResponse: {
            /** @default false */
            authorDeleted: boolean;
            avatarUrl: string | null;
            body: string | null;
            /** Format: date-time */
            createdAt: string;
            /** Format: int64 */
            id: number;
            /**
             * Format: int64
             * @description The current publication, returned only on the author's own review endpoint.
             */
            postId: number | null;
            pseudo: string;
            /** Format: int32 */
            rating: number;
            /** @default false */
            spoiler: boolean;
            /** Format: date-time */
            updatedAt: string;
            /** Format: int64 */
            userId: number;
        };
        ReviewSummaryResponse: {
            /** Format: double */
            average: number;
            /** Format: int64 */
            count: number;
            distribution: {
                [key: string]: number;
            };
            novelAuthor?: string | null;
            /** @default false */
            reviewTextVisible: boolean;
        };
        SharedShelfNovelResponse: {
            address: string;
            author: string;
            coverImageUrl: string | null;
            /** Format: int64 */
            entryId: number;
            /** Format: int64 */
            id: number | null;
            novelRef: components["schemas"]["NovelRefResponse"] | null;
            source: string;
            title: string;
        };
        SharedShelfResponse: {
            coverUrls: string[];
            /** Format: int64 */
            id: number;
            name: string;
            /** Format: int64 */
            novelCount: number;
        };
        SheetAddressRequest: {
            address: string;
            source: string;
        };
        SheetChapterRequest: {
            address: string;
            name?: string | null;
            number?: number | null;
            /** Format: date-time */
            publishedAt?: string | null;
        };
        SheetLookupRequest: {
            entries: components["schemas"]["SheetAddressRequest"][];
        };
        SheetLookupResponse: {
            address: string;
            /** Format: double */
            averageRating: number;
            /** Format: int64 */
            editionId: number;
            /** Format: int64 */
            novelId: number;
            /** Format: int64 */
            ratingCount: number;
            /** Format: int64 */
            readerCount: number;
            source: string;
        };
        SheetReportRequest: {
            address: string;
            author?: string | null;
            chapters: components["schemas"]["SheetChapterRequest"][];
            coverUrl?: string | null;
            /** Format: int64 */
            joinWorkId?: number | null;
            language: string;
            source: string;
            title: string;
        };
        SheetReportResponse: {
            /** Format: int32 */
            added: number;
            chapters: components["schemas"]["ReportedChapterResponse"][];
            created: boolean;
            /** Format: int64 */
            editionId: number;
            /** Format: int64 */
            novelId: number;
        };
        ShowcaseNovelResponse: {
            author: string;
            coverImageUrl: string | null;
            /** Format: int64 */
            id: number;
            novelRef: components["schemas"]["NovelRefResponse"] | null;
            title: string;
        };
        SocialActorResponse: {
            avatarUrl: string | null;
            /** @default false */
            deleted: boolean;
            /** Format: int64 */
            id: number;
            pseudo: string;
        };
        SocialInboxResponse: {
            items: components["schemas"]["SocialNoticeResponse"][];
            nextCursor: string | null;
            /** Format: int64 */
            unreadCount: number;
        };
        SocialMediaResponse: {
            /** Format: int32 */
            colour: number;
            /** Format: int32 */
            height: number;
            /** Format: int64 */
            id: number;
            url: string;
            /** Format: int32 */
            width: number;
        };
        SocialNoticeResponse: {
            actorAvatarUrl: string | null;
            /** @default false */
            actorDeleted: boolean;
            /** Format: int64 */
            actorId: number | null;
            actorPseudo: string | null;
            /** Format: int32 */
            blockIndex: number | null;
            /** Format: int64 */
            chapterId: number | null;
            /** Format: int32 */
            chapterNumber: number | null;
            chapterRef: components["schemas"]["ChapterRefResponse"] | null;
            /** Format: int64 */
            commentId: number | null;
            commentKind: string | null;
            /** Format: int64 */
            conversationId: number | null;
            /** Format: date-time */
            createdAt: string;
            /** Format: int32 */
            eventCount: number;
            excerpt: string | null;
            id: string;
            kind: string;
            /** Format: int64 */
            messageId: number | null;
            /** Format: int64 */
            novelId: number | null;
            novelRef: components["schemas"]["NovelRefResponse"] | null;
            novelTitle: string | null;
            /** Format: int64 */
            postId: number | null;
            read: boolean;
            /** Format: int64 */
            replyId: number | null;
            /** Format: int64 */
            reviewId?: number | null;
            secondActor?: components["schemas"]["SocialActorResponse"] | null;
            /** Format: int64 */
            seq: number;
        };
        /** @enum {string} */
        SocialPostKind: "NOTE" | "QUOTE" | "REVIEW";
        SocialPostResponse: {
            /** @default false */
            attachmentDeleted: boolean;
            author: components["schemas"]["SocialActorResponse"];
            book: components["schemas"]["PostBookResponse"] | null;
            content: components["schemas"]["PostContentResponse"] | null;
            /** @default false */
            deleted: boolean;
            /** @default false */
            edited: boolean;
            /** Format: int64 */
            id: number;
            kind: components["schemas"]["SocialPostKind"];
            mine: boolean;
            /** Format: date-time */
            publishedAt: string;
            reacted: boolean;
            /** Format: int64 */
            reactionCount: number;
            /** Format: int64 */
            replyCount: number;
            /** @default false */
            spoiler: boolean;
            spoilerHidden: boolean;
            takenDown: boolean;
            /** Format: date-time */
            updatedAt: string;
            veil: components["schemas"]["PostVeilResponse"] | null;
        };
        SocialPreferencesRequest: {
            accent?: string | null;
            privateProfile?: boolean | null;
            shareLibrary?: boolean | null;
            sharedShelfIds?: number[] | null;
            showComments?: boolean | null;
            showStats?: boolean | null;
            showcaseNovelIds?: number[] | null;
            spoilers?: components["schemas"]["SpoilerMode"] | null;
        };
        SocialPreferencesResponse: {
            accent: string | null;
            /** Format: int64 */
            pinnedPostId: number | null;
            privateProfile: boolean;
            shareLibrary: boolean;
            sharedShelfIds: number[];
            showComments: boolean;
            showStats: boolean;
            showcaseNovelIds: number[];
            spoilers: components["schemas"]["SpoilerMode"];
        };
        SocialReplyRequest: {
            body: string;
        };
        SocialReplyResponse: {
            author: components["schemas"]["SocialActorResponse"];
            body: string;
            /** Format: int64 */
            id: number;
            mine: boolean;
            /** Format: date-time */
            publishedAt: string;
            removable: boolean;
        };
        SocialReportRequest: {
            reason?: string | null;
            reasonCode?: components["schemas"]["ReportReason"] | null;
        };
        SourceInsightListResponse: {
            period: components["schemas"]["InsightPeriodResponse"];
            /** Format: int64 */
            readers: number;
            sources: components["schemas"]["SourceInsightResponse"][];
        };
        SourceInsightResponse: {
            /** Format: int64 */
            addedLastWeek: number;
            /** Format: int64 */
            catalogueNovels: number;
            /** Format: int64 */
            finishedChapters: number;
            languages: string[];
            /** Format: date-time */
            lastAddedAt: string | null;
            /** Format: int64 */
            libraryNovels: number;
            /** Format: int64 */
            novelsRead: number;
            readers: components["schemas"]["MetricResponse"];
            /** Format: int64 */
            readingTimeMs: number;
            source: string;
        };
        /** @enum {string} */
        SourceKind: "CHAPTER_COMMENT" | "PASSAGE_COMMENT";
        /** @enum {string} */
        SpoilerMode: "READING" | "ALWAYS" | "NEVER";
        StatsDayResponse: {
            /** Format: int64 */
            chapters: number;
            /** Format: date */
            date: string;
        };
        StatsMonthResponse: {
            /** Format: int64 */
            chapters: number;
            month: string;
        };
        StatsNovelResponse: {
            /** Format: int64 */
            chapters: number;
            coverImageUrl: string | null;
            /** Format: int64 */
            novelId: number;
            novelRef: components["schemas"]["NovelRefResponse"] | null;
            title: string;
        };
        /** @enum {string} */
        StatsPeriod: "YEAR" | "ALL";
        SubmissionResponse: {
            /** Format: date-time */
            createdAt: string;
            expired: boolean;
            /** Format: int64 */
            id: number;
            /** Format: int32 */
            images: number;
            /** Format: int64 */
            memberId: number;
            reason: string | null;
            reasonCode: string | null;
            /** Format: int64 */
            reporterId: number;
            reviewed: boolean;
            snapshot: string | null;
        };
        SuggestedChapter: {
            /** Format: int64 */
            chapterId: number;
            /** Format: int32 */
            chapterNumber: number;
            chapterRef: components["schemas"]["ChapterRefResponse"] | null;
            coverImageUrl: string | null;
            /** Format: int64 */
            novelId: number;
            novelRef: components["schemas"]["NovelRefResponse"] | null;
            novelTitle: string;
        };
        SuggestedNovel: {
            coverImageUrl: string | null;
            /** Format: int64 */
            novelId: number;
            novelRef: components["schemas"]["NovelRefResponse"] | null;
            novelTitle: string;
        };
        SuggestedQuote: {
            /** Format: int64 */
            chapterId: number;
            /** Format: int32 */
            chapterNumber: number;
            chapterRef: components["schemas"]["ChapterRefResponse"] | null;
            chapterTitle: string;
            coverImageUrl: string | null;
            /** Format: int64 */
            novelId: number;
            novelRef: components["schemas"]["NovelRefResponse"] | null;
            novelTitle: string;
            /** Format: int64 */
            quoteId: number;
            quotedText: string;
        };
        /** @enum {string} */
        SuggestionKind: "SHARED_NOVELS" | "FOLLOWED_BY" | "FOLLOWS_YOU" | "ACTIVE";
        SuggestionReasonResponse: {
            /** Format: int64 */
            faceCount: number;
            faces: components["schemas"]["MemberFaceResponse"][];
            kind: components["schemas"]["SuggestionKind"];
            /** Format: int64 */
            novelCount: number;
            novels: components["schemas"]["NovelFaceResponse"][];
        };
        SuspendMemberRequest: {
            length: components["schemas"]["SuspensionLengthType"];
            message?: string | null;
            reason: components["schemas"]["ReportReason"];
        };
        /** @enum {string} */
        SuspensionLengthType: "ONE_DAY" | "SEVEN_DAYS" | "THIRTY_DAYS" | "FINAL";
        SuspensionResponse: {
            /** Format: date-time */
            endsAt: string | null;
            /** Format: int64 */
            id: number;
            reason: components["schemas"]["ReportReason"];
            /** Format: date-time */
            startedAt: string;
        };
        SyncCategoryMerge: {
            /** Format: uuid */
            absorbed: string;
            /** Format: uuid */
            kept: string;
        };
        SyncCategoryPull: {
            /** Format: int64 */
            deletedAt: number | null;
            flags: components["schemas"]["SyncNumber"] | null;
            name: components["schemas"]["SyncText"] | null;
            order: components["schemas"]["SyncNumber"] | null;
            /** Format: int64 */
            serverId: number;
            /** Format: uuid */
            uuid: string;
        };
        SyncCategoryPush: {
            /** Format: int64 */
            deletedAt?: number | null;
            flags?: components["schemas"]["SyncNumber"] | null;
            name?: components["schemas"]["SyncText"] | null;
            order?: components["schemas"]["SyncNumber"] | null;
            /** Format: uuid */
            uuid: string;
        };
        SyncChapterLink: {
            /** Format: int64 */
            chapterId: number;
            /** Format: int32 */
            ordinal: number;
        };
        SyncChapterPull: {
            bookmark: components["schemas"]["SyncFlag"] | null;
            /** Format: int64 */
            durationTotal: number;
            finished: components["schemas"]["SyncFinished"] | null;
            history: components["schemas"]["SyncReading"] | null;
            link: components["schemas"]["SyncChapterLink"] | null;
            name: string;
            /** Format: double */
            number: number;
            position: components["schemas"]["SyncPosition"] | null;
            read: components["schemas"]["SyncFlag"] | null;
            url: string;
        };
        SyncChapterPush: {
            bookmark?: components["schemas"]["SyncFlag"] | null;
            /** Format: int64 */
            durationAdd: number;
            finished?: components["schemas"]["SyncFinished"] | null;
            finishes?: number[] | null;
            history?: components["schemas"]["SyncReading"] | null;
            name: string;
            /** Format: double */
            number: number;
            position?: components["schemas"]["SyncPosition"] | null;
            read?: components["schemas"]["SyncFlag"] | null;
            url: string;
        };
        SyncClamped: {
            /** Format: uuid */
            categoryUuid: string | null;
            chapterUrl: string | null;
            group: components["schemas"]["SyncGroup"];
            preferenceKey: string | null;
            source: string | null;
            url: string | null;
        };
        SyncCover: {
            /** Format: int64 */
            at: number;
            sha256: string | null;
        };
        /** @enum {string} */
        SyncEntity: "NOVEL" | "CHAPTER" | "CATEGORY" | "PREFERENCE" | "HISTORY_CLEAR";
        SyncFavorite: {
            /** Format: int64 */
            addedAt: number | null;
            /** Format: int64 */
            at: number;
        };
        SyncFinished: {
            /** Format: int64 */
            at: number;
            /** Format: int64 */
            value: number | null;
        };
        SyncFlag: {
            /** Format: int64 */
            at: number;
            value: boolean;
        };
        /** @enum {string} */
        SyncGroup: "FAVORITE" | "NOTES" | "CHAPTER_FLAGS" | "MOVED_TO" | "CUSTOM_COVER" | "MEMBERSHIP" | "READ" | "BOOKMARK" | "FINISHED" | "POSITION" | "HISTORY" | "CATEGORY_NAME" | "CATEGORY_ORDER" | "CATEGORY_FLAGS" | "CATEGORY_DELETED" | "HISTORY_CLEAR" | "PREFERENCE";
        SyncHistoryClear: {
            /** Format: int64 */
            at: number;
            scope: string;
        };
        SyncMembership: {
            /** Format: int64 */
            at: number;
            member: boolean;
            /** Format: uuid */
            uuid: string;
        };
        SyncMove: {
            /** Format: int64 */
            at: number;
            source: string | null;
            url: string | null;
        };
        SyncNovelLink: {
            /** Format: int64 */
            editionId: number;
            /** Format: int64 */
            novelId: number;
        };
        SyncNovelPull: {
            categories: components["schemas"]["SyncMembership"][];
            chapterFlags: components["schemas"]["SyncNumber"] | null;
            chapters: components["schemas"]["SyncChapterPull"][];
            customCover: components["schemas"]["SyncCover"] | null;
            favorite: components["schemas"]["SyncFavorite"] | null;
            link: components["schemas"]["SyncNovelLink"] | null;
            movedTo: components["schemas"]["SyncMove"] | null;
            notes: components["schemas"]["SyncText"] | null;
            snapshot: components["schemas"]["SyncSnapshot"];
            source: string;
            url: string;
        };
        SyncNovelPush: {
            categories: components["schemas"]["SyncMembership"][];
            chapterFlags?: components["schemas"]["SyncNumber"] | null;
            chapters: components["schemas"]["SyncChapterPush"][];
            customCover?: components["schemas"]["SyncCover"] | null;
            favorite?: components["schemas"]["SyncFavorite"] | null;
            movedTo?: components["schemas"]["SyncMove"] | null;
            notes?: components["schemas"]["SyncText"] | null;
            snapshot: components["schemas"]["SyncSnapshot"];
            source: string;
            url: string;
        };
        SyncNumber: {
            /** Format: int64 */
            at: number;
            /** Format: int64 */
            value: number;
        };
        SyncPosition: {
            /** Format: int64 */
            at: number;
            /** Format: int32 */
            block: number;
            /** Format: int32 */
            offset: number;
        };
        SyncPreference: {
            /** Format: int64 */
            at: number;
            key: string;
            value: string;
        };
        SyncReading: {
            /** Format: int64 */
            at: number;
            /** Format: int64 */
            readAt: number | null;
        };
        SyncRejection: {
            /** Format: uuid */
            categoryUuid: string | null;
            chapterUrl: string | null;
            entity: components["schemas"]["SyncEntity"];
            message: string;
            preferenceKey: string | null;
            reason: components["schemas"]["SyncRejectionKind"];
            retryable: boolean;
            source: string | null;
            url: string | null;
        };
        /** @enum {string} */
        SyncRejectionKind: "SYNC_SOURCE_INVALID" | "SYNC_ADDRESS_INVALID" | "SYNC_NOTES_TOO_LONG" | "SYNC_PREFERENCE_INVALID" | "SYNC_QUOTA_REACHED";
        SyncRequest: {
            /** Format: int64 */
            accountId: number;
            /** Format: uuid */
            batchId: string;
            categories: components["schemas"]["SyncCategoryPush"][];
            /** Format: int64 */
            clock: number;
            cursor?: string | null;
            /** Format: uuid */
            deviceId: string;
            historyClears: components["schemas"]["SyncHistoryClear"][];
            /** Format: uuid */
            lastBatchId?: string | null;
            novels: components["schemas"]["SyncNovelPush"][];
            preferences: components["schemas"]["SyncPreference"][];
        };
        SyncResponse: {
            /** Format: uuid */
            appliedBatch: string;
            categories: components["schemas"]["SyncCategoryPull"][];
            categoryMerges: components["schemas"]["SyncCategoryMerge"][];
            clamped: components["schemas"]["SyncClamped"][];
            cursor: string;
            historyClears: components["schemas"]["SyncHistoryClear"][];
            merges: components["schemas"]["SyncWorkMerge"][];
            more: boolean;
            novels: components["schemas"]["SyncNovelPull"][];
            preferences: components["schemas"]["SyncPreference"][];
            rejected: components["schemas"]["SyncRejection"][];
            reset: boolean;
            /** Format: int64 */
            serverTime: number;
        };
        SyncSnapshot: {
            author: string | null;
            cover: string | null;
            /** Format: int32 */
            status: number | null;
            title: string;
        };
        SyncText: {
            /** Format: int64 */
            at: number;
            value: string;
        };
        SyncWorkMerge: {
            /** Format: int64 */
            absorbed: number;
            /** Format: int64 */
            kept: number;
        };
        /** @enum {string} */
        Target: "MEMBER" | "POST" | "REPLY" | "CHAPTER_COMMENT" | "PASSAGE_COMMENT" | "REVIEW" | "MESSAGE" | "CONVERSATION";
        TeamMembershipRequest: {
            team: boolean;
        };
        TemporaryPasswordResponse: {
            password: string;
        };
        ThreadLineResponse: {
            body: string | null;
            /** Format: int64 */
            memberId: number;
            pseudo: string;
            reported: boolean;
        };
        TypingRequest: {
            typing: boolean;
        };
        UnreadCountResponse: {
            /** Format: int64 */
            count: number;
        };
        UnreadResponse: {
            /** Format: int64 */
            archivedCount: number;
            /** Format: int64 */
            requestCount: number;
            /** Format: int64 */
            requestUnreadCount: number;
            /** Format: int64 */
            unreadConversationCount: number;
            /** Format: int64 */
            unreadCount: number;
        };
        UpdateCardStyleRequest: {
            /** Format: uuid */
            clientId?: string | null;
            first?: boolean | null;
            name?: string | null;
        };
        UpdateChapterCommentRequest: {
            body: string;
            mentionedUserIds?: number[] | null;
            spoiler?: boolean | null;
        };
        UpdatePassageCommentRequest: {
            body: string;
            mentionedUserIds?: number[] | null;
            spoiler?: boolean | null;
        };
        UpdateProfileRequest: {
            bio?: string | null;
            /** @description Member language tag. Omitting it or sending null preserves the current language. */
            language?: string | null;
            pseudo?: string | null;
        };
        UpdateSocialPostRequest: {
            /** Format: int64 */
            chapterId?: number | null;
            mentionedUserIds?: number[] | null;
            /** Format: int64 */
            novelId?: number | null;
            spoiler?: boolean | null;
            text?: string | null;
        };
        UpsertReviewRequest: {
            body?: string | null;
            /**
             * Format: int64
             * @description The review being edited. Zero creates only when absent. Omit for a legacy upsert.
             */
            expectedReviewId?: number | null;
            /** Format: int32 */
            rating: number;
            spoiler?: boolean | null;
        };
        UserResponse: {
            admin: boolean;
            avatarUrl: string | null;
            bannerUrl: string | null;
            bio: string | null;
            /** Format: date-time */
            createdAt: string;
            email: string | null;
            /** Format: int64 */
            id: number;
            language: string | null;
            provider: components["schemas"]["AuthProviderType"];
            pseudo: string;
        };
        UserSearchResponse: {
            avatarUrl: string | null;
            /** Format: int64 */
            id: number;
            pseudo: string;
        };
        ValidationErrorResponse: {
            args: {
                [key: string]: string;
            };
            code: string;
            errors: {
                [key: string]: string;
            };
            message: string;
            /** Format: int32 */
            status: number;
            /** Format: date-time */
            timestamp: string;
            violations: components["schemas"]["FieldViolation"][];
        };
        VoteOnCommentRequest: {
            active?: boolean | null;
            /** Format: int32 */
            value: number;
        };
        WorkMergeRequest: {
            /** Format: int64 */
            absorbedNovelId: number;
            /** Format: int64 */
            keptNovelId: number;
        };
        WorkMergeResponse: {
            /** Format: int64 */
            absorbedNovelId: number;
            absorbedTitle: string;
            /** Format: int64 */
            keptNovelId: number;
            /** Format: date-time */
            mergedAt: string;
            /** Format: int64 */
            mergedBy: number | null;
        };
        WritingMemberResponse: {
            /** Format: int64 */
            chapterComments: number;
            /** Format: int64 */
            feedMessages: number;
            /** Format: date-time */
            lastAt: string;
            /** Format: int64 */
            memberId: number;
            /** Format: int64 */
            messages: number;
            /** Format: int64 */
            passageComments: number;
            pseudo: string;
            /** Format: int64 */
            reviews: number;
        };
        /** @enum {string} */
        WrittenMessageKind: "PASSAGE_COMMENT" | "CHAPTER_COMMENT" | "REVIEW" | "POST" | "REPLY";
        WrittenMessagePageResponse: {
            messages: components["schemas"]["WrittenMessageResponse"][];
            /** Format: int64 */
            total: number;
        };
        WrittenMessageResponse: {
            body: string | null;
            /** Format: int64 */
            chapter: number | null;
            hidden: boolean;
            /** Format: int64 */
            id: number;
            kind: components["schemas"]["WrittenMessageKind"];
            /** Format: int64 */
            memberId: number;
            /** Format: int64 */
            novelId: number | null;
            novelTitle: string | null;
            pseudo: string;
            /** Format: int32 */
            rating: number | null;
            spoiler: boolean;
            /** Format: date-time */
            writtenAt: string;
        };
    };
    responses: never;
    parameters: never;
    requestBodies: never;
    headers: never;
    pathItems: never;
}
export type ActionMailResponse = components['schemas']['ActionMailResponse'];
export type AnnotationAnchorResponse = components['schemas']['AnnotationAnchorResponse'];
export type AppVersionInsightResponse = components['schemas']['AppVersionInsightResponse'];
export type AppVersionStatus = components['schemas']['AppVersionStatus'];
export type ApplicationInsightResponse = components['schemas']['ApplicationInsightResponse'];
export type AudienceChoice = components['schemas']['AudienceChoice'];
export type AuthProviderType = components['schemas']['AuthProviderType'];
export type BlockActivityResponse = components['schemas']['BlockActivityResponse'];
export type CardAlign = components['schemas']['CardAlign'];
export type CardCredits = components['schemas']['CardCredits'];
export type CardFamily = components['schemas']['CardFamily'];
export type CardLayer = components['schemas']['CardLayer'];
export type CardLayerPlacement = components['schemas']['CardLayerPlacement'];
export type CardLook = components['schemas']['CardLook'];
export type CardMark = components['schemas']['CardMark'];
export type CardMoves = components['schemas']['CardMoves'];
export type CardPicture = components['schemas']['CardPicture'];
export type CardPictureSource = components['schemas']['CardPictureSource'];
export type CardRange = components['schemas']['CardRange'];
export type CardRatio = components['schemas']['CardRatio'];
export type CardRecipe = components['schemas']['CardRecipe'];
export type CardRecipeLook = components['schemas']['CardRecipeLook'];
export type CardRecipePicture = components['schemas']['CardRecipePicture'];
export type CardRecipeRange = components['schemas']['CardRecipeRange'];
export type CardSignature = components['schemas']['CardSignature'];
export type CardStyleRequest = components['schemas']['CardStyleRequest'];
export type CardStyleResponse = components['schemas']['CardStyleResponse'];
export type CardTemplate = components['schemas']['CardTemplate'];
export type CardText = components['schemas']['CardText'];
export type CardTint = components['schemas']['CardTint'];
export type CaseMemberResponse = components['schemas']['CaseMemberResponse'];
export type CaseReportResponse = components['schemas']['CaseReportResponse'];
export type CaseResponse = components['schemas']['CaseResponse'];
export type ChangePasswordRequest = components['schemas']['ChangePasswordRequest'];
export type ChapterActivityResponse = components['schemas']['ChapterActivityResponse'];
export type ChapterCommentResponse = components['schemas']['ChapterCommentResponse'];
export type ChapterInsightListResponse = components['schemas']['ChapterInsightListResponse'];
export type ChapterInsightResponse = components['schemas']['ChapterInsightResponse'];
export type ChapterLiveResponse = components['schemas']['ChapterLiveResponse'];
export type ChapterQuoteResponse = components['schemas']['ChapterQuoteResponse'];
export type ChapterRefResponse = components['schemas']['ChapterRefResponse'];
export type CommentCountResponse = components['schemas']['CommentCountResponse'];
export type CommentReactionsResponse = components['schemas']['CommentReactionsResponse'];
export type CommentVotesResponse = components['schemas']['CommentVotesResponse'];
export type CommonNovel = components['schemas']['CommonNovel'];
export type CommonNovelsResponse = components['schemas']['CommonNovelsResponse'];
export type ComposerContextResponse = components['schemas']['ComposerContextResponse'];
export type ConversationRole = components['schemas']['ConversationRole'];
export type ConversationStatus = components['schemas']['ConversationStatus'];
export type CreateChapterCommentRequest = components['schemas']['CreateChapterCommentRequest'];
export type CreatePassageCommentRequest = components['schemas']['CreatePassageCommentRequest'];
export type CreateQuoteRequest = components['schemas']['CreateQuoteRequest'];
export type CreateSocialPostRequest = components['schemas']['CreateSocialPostRequest'];
export type CursorPageResponseCaseResponse = components['schemas']['CursorPageResponseCaseResponse'];
export type CursorPageResponseDirectAlertResponse = components['schemas']['CursorPageResponseDirectAlertResponse'];
export type CursorPageResponseDirectConversationResponse = components['schemas']['CursorPageResponseDirectConversationResponse'];
export type CursorPageResponseMemberCommentResponse = components['schemas']['CursorPageResponseMemberCommentResponse'];
export type CursorPageResponseMemberSuggestionResponse = components['schemas']['CursorPageResponseMemberSuggestionResponse'];
export type CursorPageResponseMemberSummaryResponse = components['schemas']['CursorPageResponseMemberSummaryResponse'];
export type CursorPageResponseMessagingCandidateResponse = components['schemas']['CursorPageResponseMessagingCandidateResponse'];
export type CursorPageResponseModerationCaseResponse = components['schemas']['CursorPageResponseModerationCaseResponse'];
export type CursorPageResponseSharedShelfNovelResponse = components['schemas']['CursorPageResponseSharedShelfNovelResponse'];
export type CursorPageResponseSocialPostResponse = components['schemas']['CursorPageResponseSocialPostResponse'];
export type CursorPageResponseSocialReplyResponse = components['schemas']['CursorPageResponseSocialReplyResponse'];
export type CursorPageResponseSubmissionResponse = components['schemas']['CursorPageResponseSubmissionResponse'];
export type DeliveryStatus = components['schemas']['DeliveryStatus'];
export type DirectAlertResponse = components['schemas']['DirectAlertResponse'];
export type DirectConversationRequest = components['schemas']['DirectConversationRequest'];
export type DirectConversationResponse = components['schemas']['DirectConversationResponse'];
export type DirectMemberResponse = components['schemas']['DirectMemberResponse'];
export type DirectMentionResponse = components['schemas']['DirectMentionResponse'];
export type DirectMessagePageResponse = components['schemas']['DirectMessagePageResponse'];
export type DirectMessageRequest = components['schemas']['DirectMessageRequest'];
export type DirectMessageResponse = components['schemas']['DirectMessageResponse'];
export type DirectReactionRequest = components['schemas']['DirectReactionRequest'];
export type DiscussedNovelResponse = components['schemas']['DiscussedNovelResponse'];
export type DiscussionInsightResponse = components['schemas']['DiscussionInsightResponse'];
export type DuplicatedNovelListResponse = components['schemas']['DuplicatedNovelListResponse'];
export type DuplicatedNovelResponse = components['schemas']['DuplicatedNovelResponse'];
export type DuplicatedWorkResponse = components['schemas']['DuplicatedWorkResponse'];
export type EditRequest = components['schemas']['EditRequest'];
export type EditionAfterRequest = components['schemas']['EditionAfterRequest'];
export type EditionChapterResponse = components['schemas']['EditionChapterResponse'];
export type EditionChaptersRequest = components['schemas']['EditionChaptersRequest'];
export type EditionChaptersResponse = components['schemas']['EditionChaptersResponse'];
export type EffectiveAudience = components['schemas']['EffectiveAudience'];
export type EmojiTallyResponse = components['schemas']['EmojiTallyResponse'];
export type ErrorResponse = components['schemas']['ErrorResponse'];
export type EventKind = components['schemas']['EventKind'];
export type FieldViolation = components['schemas']['FieldViolation'];
export type FirstStepsResponse = components['schemas']['FirstStepsResponse'];
export type FollowAlerts = components['schemas']['FollowAlerts'];
export type FollowRequestSummaryResponse = components['schemas']['FollowRequestSummaryResponse'];
export type FoundMemberResponse = components['schemas']['FoundMemberResponse'];
export type FoundNovelResponse = components['schemas']['FoundNovelResponse'];
export type FrequentReactionResponse = components['schemas']['FrequentReactionResponse'];
export type GifAvailabilityResponse = components['schemas']['GifAvailabilityResponse'];
export type GifFavoriteImportRequest = components['schemas']['GifFavoriteImportRequest'];
export type GifFavoriteRequest = components['schemas']['GifFavoriteRequest'];
export type GifFavoriteResponse = components['schemas']['GifFavoriteResponse'];
export type GifPageResponse = components['schemas']['GifPageResponse'];
export type GifResponse = components['schemas']['GifResponse'];
export type InsightGroupType = components['schemas']['InsightGroupType'];
export type InsightPeriodResponse = components['schemas']['InsightPeriodResponse'];
export type InsightSearchResponse = components['schemas']['InsightSearchResponse'];
export type Kind = components['schemas']['Kind'];
export type LanguageInsightResponse = components['schemas']['LanguageInsightResponse'];
export type LatestReleaseResponse = components['schemas']['LatestReleaseResponse'];
export type LikerResponse = components['schemas']['LikerResponse'];
export type LoginRequest = components['schemas']['LoginRequest'];
export type LoginResponse = components['schemas']['LoginResponse'];
export type MemberAction = components['schemas']['MemberAction'];
export type MemberActivityStatus = components['schemas']['MemberActivityStatus'];
export type MemberAlertsRequest = components['schemas']['MemberAlertsRequest'];
export type MemberAudience = components['schemas']['MemberAudience'];
export type MemberCommentKind = components['schemas']['MemberCommentKind'];
export type MemberCommentResponse = components['schemas']['MemberCommentResponse'];
export type MemberFaceResponse = components['schemas']['MemberFaceResponse'];
export type MemberFollowResponse = components['schemas']['MemberFollowResponse'];
export type MemberInsightDetailResponse = components['schemas']['MemberInsightDetailResponse'];
export type MemberInsightListResponse = components['schemas']['MemberInsightListResponse'];
export type MemberInsightResponse = components['schemas']['MemberInsightResponse'];
export type MemberNovelInsightResponse = components['schemas']['MemberNovelInsightResponse'];
export type MemberProfileResponse = components['schemas']['MemberProfileResponse'];
export type MemberRelationStatus = components['schemas']['MemberRelationStatus'];
export type MemberSection = components['schemas']['MemberSection'];
export type MemberStatsResponse = components['schemas']['MemberStatsResponse'];
export type MemberSuggestionResponse = components['schemas']['MemberSuggestionResponse'];
export type MemberSummaryResponse = components['schemas']['MemberSummaryResponse'];
export type MentionResponse = components['schemas']['MentionResponse'];
export type MentionSuggestionResponse = components['schemas']['MentionSuggestionResponse'];
export type MessageKind = components['schemas']['MessageKind'];
export type MessagePostResponse = components['schemas']['MessagePostResponse'];
export type MessageShareResponse = components['schemas']['MessageShareResponse'];
export type MessagingCandidateResponse = components['schemas']['MessagingCandidateResponse'];
export type MessagingReach = components['schemas']['MessagingReach'];
export type MessagingSettingsRequest = components['schemas']['MessagingSettingsRequest'];
export type MessagingSettingsResponse = components['schemas']['MessagingSettingsResponse'];
export type MessagingStreamResponse = components['schemas']['MessagingStreamResponse'];
export type MetricKind = components['schemas']['MetricKind'];
export type MetricResponse = components['schemas']['MetricResponse'];
export type ModerationActionKind = components['schemas']['ModerationActionKind'];
export type ModerationActionPageResponse = components['schemas']['ModerationActionPageResponse'];
export type ModerationActionResponse = components['schemas']['ModerationActionResponse'];
export type ModerationCaseDetailResponse = components['schemas']['ModerationCaseDetailResponse'];
export type ModerationCaseResponse = components['schemas']['ModerationCaseResponse'];
export type ModerationDecisionRequest = components['schemas']['ModerationDecisionRequest'];
export type ModerationMoveKind = components['schemas']['ModerationMoveKind'];
export type MyCommentResponse = components['schemas']['MyCommentResponse'];
export type NewMemberResponse = components['schemas']['NewMemberResponse'];
export type NotificationReadResponse = components['schemas']['NotificationReadResponse'];
export type NotificationResponse = components['schemas']['NotificationResponse'];
export type NotificationStreamResponse = components['schemas']['NotificationStreamResponse'];
export type NotificationType = components['schemas']['NotificationType'];
export type NovelFaceResponse = components['schemas']['NovelFaceResponse'];
export type NovelInsightDetailResponse = components['schemas']['NovelInsightDetailResponse'];
export type NovelInsightListResponse = components['schemas']['NovelInsightListResponse'];
export type NovelInsightResponse = components['schemas']['NovelInsightResponse'];
export type NovelQuoteCountResponse = components['schemas']['NovelQuoteCountResponse'];
export type NovelReaderResponse = components['schemas']['NovelReaderResponse'];
export type NovelRefResponse = components['schemas']['NovelRefResponse'];
export type NovelReviewResponse = components['schemas']['NovelReviewResponse'];
export type NovelSheetResponse = components['schemas']['NovelSheetResponse'];
export type OverviewResponse = components['schemas']['OverviewResponse'];
export type OverviewTodoResponse = components['schemas']['OverviewTodoResponse'];
export type PageResponseChapterCommentResponse = components['schemas']['PageResponseChapterCommentResponse'];
export type PageResponseLikerResponse = components['schemas']['PageResponseLikerResponse'];
export type PageResponseMyCommentResponse = components['schemas']['PageResponseMyCommentResponse'];
export type PageResponseNotificationResponse = components['schemas']['PageResponseNotificationResponse'];
export type PageResponseQuoteResponse = components['schemas']['PageResponseQuoteResponse'];
export type PageResponseReviewResponse = components['schemas']['PageResponseReviewResponse'];
export type PassageActivityResponse = components['schemas']['PassageActivityResponse'];
export type PassageAnnotationKind = components['schemas']['PassageAnnotationKind'];
export type PassageCommentResponse = components['schemas']['PassageCommentResponse'];
export type PassageReactionResponse = components['schemas']['PassageReactionResponse'];
export type PinnedPostRequest = components['schemas']['PinnedPostRequest'];
export type PostBookResponse = components['schemas']['PostBookResponse'];
export type PostChapterRequest = components['schemas']['PostChapterRequest'];
export type PostCommentLocationResponse = components['schemas']['PostCommentLocationResponse'];
export type PostContentResponse = components['schemas']['PostContentResponse'];
export type PostGifResponse = components['schemas']['PostGifResponse'];
export type PostMediaRequest = components['schemas']['PostMediaRequest'];
export type PostMediaResponse = components['schemas']['PostMediaResponse'];
export type PostShape = components['schemas']['PostShape'];
export type PostVeilResponse = components['schemas']['PostVeilResponse'];
export type PreferencesRequest = components['schemas']['PreferencesRequest'];
export type PreviewResponse = components['schemas']['PreviewResponse'];
export type PrintUpload = components['schemas']['PrintUpload'];
export type ProfileTabKind = components['schemas']['ProfileTabKind'];
export type PushDeviceRemovalRequest = components['schemas']['PushDeviceRemovalRequest'];
export type PushDeviceRequest = components['schemas']['PushDeviceRequest'];
export type QuoteAnchorResponse = components['schemas']['QuoteAnchorResponse'];
export type QuoteCardDesign = components['schemas']['QuoteCardDesign'];
export type QuoteCardResponse = components['schemas']['QuoteCardResponse'];
export type QuotePrintResponse = components['schemas']['QuotePrintResponse'];
export type QuoteResponse = components['schemas']['QuoteResponse'];
export type ReactToCommentRequest = components['schemas']['ReactToCommentRequest'];
export type ReactToPassageRequest = components['schemas']['ReactToPassageRequest'];
export type ReactionResponse = components['schemas']['ReactionResponse'];
export type ReactorResponse = components['schemas']['ReactorResponse'];
export type ReadingStepResponse = components['schemas']['ReadingStepResponse'];
export type ReceiptRequest = components['schemas']['ReceiptRequest'];
export type RegisterRequest = components['schemas']['RegisterRequest'];
export type RenameMemberRequest = components['schemas']['RenameMemberRequest'];
export type ReplyResponse = components['schemas']['ReplyResponse'];
export type ReportReason = components['schemas']['ReportReason'];
export type ReportedChapterResponse = components['schemas']['ReportedChapterResponse'];
export type RetentionGroupResponse = components['schemas']['RetentionGroupResponse'];
export type RetentionInsightResponse = components['schemas']['RetentionInsightResponse'];
export type RetentionMarkResponse = components['schemas']['RetentionMarkResponse'];
export type RetentionWeekResponse = components['schemas']['RetentionWeekResponse'];
export type ReviewResponse = components['schemas']['ReviewResponse'];
export type ReviewSummaryResponse = components['schemas']['ReviewSummaryResponse'];
export type SharedShelfNovelResponse = components['schemas']['SharedShelfNovelResponse'];
export type SharedShelfResponse = components['schemas']['SharedShelfResponse'];
export type SheetAddressRequest = components['schemas']['SheetAddressRequest'];
export type SheetChapterRequest = components['schemas']['SheetChapterRequest'];
export type SheetLookupRequest = components['schemas']['SheetLookupRequest'];
export type SheetLookupResponse = components['schemas']['SheetLookupResponse'];
export type SheetReportRequest = components['schemas']['SheetReportRequest'];
export type SheetReportResponse = components['schemas']['SheetReportResponse'];
export type ShowcaseNovelResponse = components['schemas']['ShowcaseNovelResponse'];
export type SocialActorResponse = components['schemas']['SocialActorResponse'];
export type SocialInboxResponse = components['schemas']['SocialInboxResponse'];
export type SocialMediaResponse = components['schemas']['SocialMediaResponse'];
export type SocialNoticeResponse = components['schemas']['SocialNoticeResponse'];
export type SocialPostKind = components['schemas']['SocialPostKind'];
export type SocialPostResponse = components['schemas']['SocialPostResponse'];
export type SocialPreferencesRequest = components['schemas']['SocialPreferencesRequest'];
export type SocialPreferencesResponse = components['schemas']['SocialPreferencesResponse'];
export type SocialReplyRequest = components['schemas']['SocialReplyRequest'];
export type SocialReplyResponse = components['schemas']['SocialReplyResponse'];
export type SocialReportRequest = components['schemas']['SocialReportRequest'];
export type SourceInsightListResponse = components['schemas']['SourceInsightListResponse'];
export type SourceInsightResponse = components['schemas']['SourceInsightResponse'];
export type SourceKind = components['schemas']['SourceKind'];
export type SpoilerMode = components['schemas']['SpoilerMode'];
export type StatsDayResponse = components['schemas']['StatsDayResponse'];
export type StatsMonthResponse = components['schemas']['StatsMonthResponse'];
export type StatsNovelResponse = components['schemas']['StatsNovelResponse'];
export type StatsPeriod = components['schemas']['StatsPeriod'];
export type SubmissionResponse = components['schemas']['SubmissionResponse'];
export type SuggestedChapter = components['schemas']['SuggestedChapter'];
export type SuggestedNovel = components['schemas']['SuggestedNovel'];
export type SuggestedQuote = components['schemas']['SuggestedQuote'];
export type SuggestionKind = components['schemas']['SuggestionKind'];
export type SuggestionReasonResponse = components['schemas']['SuggestionReasonResponse'];
export type SuspendMemberRequest = components['schemas']['SuspendMemberRequest'];
export type SuspensionLengthType = components['schemas']['SuspensionLengthType'];
export type SuspensionResponse = components['schemas']['SuspensionResponse'];
export type SyncCategoryMerge = components['schemas']['SyncCategoryMerge'];
export type SyncCategoryPull = components['schemas']['SyncCategoryPull'];
export type SyncCategoryPush = components['schemas']['SyncCategoryPush'];
export type SyncChapterLink = components['schemas']['SyncChapterLink'];
export type SyncChapterPull = components['schemas']['SyncChapterPull'];
export type SyncChapterPush = components['schemas']['SyncChapterPush'];
export type SyncClamped = components['schemas']['SyncClamped'];
export type SyncCover = components['schemas']['SyncCover'];
export type SyncEntity = components['schemas']['SyncEntity'];
export type SyncFavorite = components['schemas']['SyncFavorite'];
export type SyncFinished = components['schemas']['SyncFinished'];
export type SyncFlag = components['schemas']['SyncFlag'];
export type SyncGroup = components['schemas']['SyncGroup'];
export type SyncHistoryClear = components['schemas']['SyncHistoryClear'];
export type SyncMembership = components['schemas']['SyncMembership'];
export type SyncMove = components['schemas']['SyncMove'];
export type SyncNovelLink = components['schemas']['SyncNovelLink'];
export type SyncNovelPull = components['schemas']['SyncNovelPull'];
export type SyncNovelPush = components['schemas']['SyncNovelPush'];
export type SyncNumber = components['schemas']['SyncNumber'];
export type SyncPosition = components['schemas']['SyncPosition'];
export type SyncPreference = components['schemas']['SyncPreference'];
export type SyncReading = components['schemas']['SyncReading'];
export type SyncRejection = components['schemas']['SyncRejection'];
export type SyncRejectionKind = components['schemas']['SyncRejectionKind'];
export type SyncRequest = components['schemas']['SyncRequest'];
export type SyncResponse = components['schemas']['SyncResponse'];
export type SyncSnapshot = components['schemas']['SyncSnapshot'];
export type SyncText = components['schemas']['SyncText'];
export type SyncWorkMerge = components['schemas']['SyncWorkMerge'];
export type Target = components['schemas']['Target'];
export type TeamMembershipRequest = components['schemas']['TeamMembershipRequest'];
export type TemporaryPasswordResponse = components['schemas']['TemporaryPasswordResponse'];
export type ThreadLineResponse = components['schemas']['ThreadLineResponse'];
export type TypingRequest = components['schemas']['TypingRequest'];
export type UnreadCountResponse = components['schemas']['UnreadCountResponse'];
export type UnreadResponse = components['schemas']['UnreadResponse'];
export type UpdateCardStyleRequest = components['schemas']['UpdateCardStyleRequest'];
export type UpdateChapterCommentRequest = components['schemas']['UpdateChapterCommentRequest'];
export type UpdatePassageCommentRequest = components['schemas']['UpdatePassageCommentRequest'];
export type UpdateProfileRequest = components['schemas']['UpdateProfileRequest'];
export type UpdateSocialPostRequest = components['schemas']['UpdateSocialPostRequest'];
export type UpsertReviewRequest = components['schemas']['UpsertReviewRequest'];
export type UserResponse = components['schemas']['UserResponse'];
export type UserSearchResponse = components['schemas']['UserSearchResponse'];
export type ValidationErrorResponse = components['schemas']['ValidationErrorResponse'];
export type VoteOnCommentRequest = components['schemas']['VoteOnCommentRequest'];
export type WorkMergeRequest = components['schemas']['WorkMergeRequest'];
export type WorkMergeResponse = components['schemas']['WorkMergeResponse'];
export type WritingMemberResponse = components['schemas']['WritingMemberResponse'];
export type WrittenMessageKind = components['schemas']['WrittenMessageKind'];
export type WrittenMessagePageResponse = components['schemas']['WrittenMessagePageResponse'];
export type WrittenMessageResponse = components['schemas']['WrittenMessageResponse'];
export type $defs = Record<string, never>;
export interface operations {
    ApplicationInsight_application: {
        parameters: {
            query?: {
                group?: components["schemas"]["InsightGroupType"];
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ApplicationInsightResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ChapterInsight_chapters: {
        parameters: {
            query?: {
                days?: number;
                group?: components["schemas"]["InsightGroupType"];
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ChapterInsightListResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DiscussionInsight_discussions: {
        parameters: {
            query?: {
                days?: number;
                group?: components["schemas"]["InsightGroupType"];
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["DiscussionInsightResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberInsight_members: {
        parameters: {
            query?: {
                days?: number;
                group?: components["schemas"]["InsightGroupType"];
                source?: string;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MemberInsightListResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberInsight_member: {
        parameters: {
            query?: {
                days?: number;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MemberInsightDetailResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    WrittenMessage_messages: {
        parameters: {
            query?: {
                days?: number;
                group?: components["schemas"]["InsightGroupType"];
                memberId?: number;
                page?: number;
                size?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["WrittenMessagePageResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    NovelInsight_novels: {
        parameters: {
            query?: {
                days?: number;
                group?: components["schemas"]["InsightGroupType"];
                source?: string;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["NovelInsightListResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    NovelInsight_novel: {
        parameters: {
            query?: {
                days?: number;
                group?: components["schemas"]["InsightGroupType"];
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["NovelInsightDetailResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Overview_overview: {
        parameters: {
            query?: {
                days?: number;
                group?: components["schemas"]["InsightGroupType"];
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["OverviewResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    RetentionInsight_retention: {
        parameters: {
            query?: {
                days?: number;
                group?: components["schemas"]["InsightGroupType"];
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["RetentionInsightResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    InsightSearch_search: {
        parameters: {
            query: {
                q: string;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["InsightSearchResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SourceInsight_sources: {
        parameters: {
            query?: {
                days?: number;
                group?: components["schemas"]["InsightGroupType"];
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SourceInsightListResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ModerationAction_actions: {
        parameters: {
            query?: {
                memberId?: number;
                page?: number;
                size?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ModerationActionPageResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ModerationAction_undoAction: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ModerationCase_cases: {
        parameters: {
            query?: {
                cursor?: string;
                limit?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseModerationCaseResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ModerationCase_openCase: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ModerationCaseDetailResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    CaseDecision_decide: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ModerationDecisionRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ModerationActionResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberDecision_rename: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RenameMemberRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ModerationActionResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberDecision_suspend: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SuspendMemberRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ModerationActionResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberDecision_lift: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ModerationActionResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberDecision_setTeam: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["TeamMembershipRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberDecision_resetPassword: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["TemporaryPasswordResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    CaseDecision_hide: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                kind: components["schemas"]["Target"];
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ModerationActionResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ReportQueue_cases: {
        parameters: {
            query?: {
                kind?: string;
                reason?: string;
                reviewed?: boolean;
                cursor?: string;
                limit?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseCaseResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ReportQueue_image: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
                position: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "image/jpeg": string;
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ReportQueue_reviewCase: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ReportQueue_submissions: {
        parameters: {
            query?: {
                cursor?: string;
                limit?: number;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseSubmissionResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostModeration_anchor: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PostChapterRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostModeration_takeDown: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostModeration_restore: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DuplicatedNovel_duplicates: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["DuplicatedNovelListResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    WorkMerge_merge: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["WorkMergeRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["WorkMergeResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Auth_login: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["LoginRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["LoginResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Auth_logout: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Auth_register: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["RegisterRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["UserResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    CardStyle_list: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CardStyleResponse"][];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    CardStyle_create: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CardStyleRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CardStyleResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    CardStyle_delete: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    CardStyle_update: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateCardStyleRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CardStyleResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PassageActivity_activity: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                chapterId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ChapterActivityResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ChapterComment_list: {
        parameters: {
            query?: {
                sort?: string;
                page?: number;
                size?: number;
            };
            header?: never;
            path: {
                chapterId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PageResponseChapterCommentResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ChapterComment_create: {
        parameters: {
            query?: never;
            header?: {
                "Idempotency-Key"?: string | null;
            };
            path: {
                chapterId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateChapterCommentRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ChapterCommentResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ChapterComment_count: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                chapterId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CommentCountResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ChapterLive_live: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                chapterId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Events named discussion, whose data is this body */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "text/event-stream": components["schemas"]["ChapterLiveResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description The chapter does not exist */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ChapterLive_follow: {
        parameters: {
            query: {
                /** @description The id of the installation that opened the messaging stream (GET /api/messaging/stream) */
                device: string;
            };
            header?: never;
            path: {
                chapterId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description The stream of the device follows the chapter */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description The chapter does not exist */
            404: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description The device has no stream open: it follows the chapter again once its stream is open */
            409: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ChapterLive_unfollow: {
        parameters: {
            query: {
                /** @description The id of the installation that opened the messaging stream (GET /api/messaging/stream) */
                device: string;
            };
            header?: never;
            path: {
                chapterId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description The stream of the device no longer follows the chapter */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ChapterMention_suggest: {
        parameters: {
            query?: {
                q?: string;
                replyTo?: number;
            };
            header?: never;
            path: {
                chapterId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MentionSuggestionResponse"][];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PassageComment_comment: {
        parameters: {
            query?: never;
            header?: {
                "Idempotency-Key"?: string | null;
            };
            path: {
                chapterId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreatePassageCommentRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PassageCommentResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PassageActivity_react: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                chapterId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ReactToPassageRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PassageReactionResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PassageComment_thread: {
        parameters: {
            query?: {
                hash?: string;
                prev?: string;
                next?: string;
            };
            header?: never;
            path: {
                chapterId: number;
                block: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PassageCommentResponse"][];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PassageMention_suggest: {
        parameters: {
            query?: {
                q?: string;
                replyTo?: number;
                hash?: string;
                prev?: string;
                next?: string;
            };
            header?: never;
            path: {
                chapterId: number;
                block: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MentionSuggestionResponse"][];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Quote_listInChapter: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                chapterId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ChapterQuoteResponse"][];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Quote_create: {
        parameters: {
            query?: never;
            header?: {
                "Idempotency-Key"?: string | null;
            };
            path: {
                chapterId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateQuoteRequest"];
            };
        };
        responses: {
            /** @description Kept already over the same range */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["QuoteResponse"];
                };
            };
            /** @description Kept */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["QuoteResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ChapterComment_delete: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                commentId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ChapterComment_update: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                commentId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateChapterCommentRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ChapterCommentResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ChapterCommentFeedback_reactors: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                commentId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ReactorResponse"][];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ChapterCommentFeedback_react: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                commentId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ReactToCommentRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CommentReactionsResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ChapterCommentFeedback_vote: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                commentId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["VoteOnCommentRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CommentVotesResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberSafety_reportPostComment: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SocialReportRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberSafety_reportContribution: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                kind: components["schemas"]["Target"];
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SocialReportRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    EditionChapter_chaptersAfter: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["EditionChaptersRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["EditionChaptersResponse"][];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Gif_availability: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["GifAvailabilityResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Gif_featured: {
        parameters: {
            query?: {
                limit?: number;
                pos?: string;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["GifPageResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Gif_search: {
        parameters: {
            query: {
                q: string;
                limit?: number;
                pos?: string;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["GifPageResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberSafety_blocks: {
        parameters: {
            query?: {
                cursor?: string;
                limit?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseMemberSummaryResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberSafety_block: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                memberId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberSafety_unblock: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                memberId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Composer_acceptTerms: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PushDevice_register: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PushDeviceRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PushDevice_remove: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PushDeviceRemovalRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberFollow_requests: {
        parameters: {
            query?: {
                q?: string;
                cursor?: string;
                limit?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseMemberSummaryResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberFollow_sentRequests: {
        parameters: {
            query?: {
                q?: string;
                cursor?: string;
                limit?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseMemberSummaryResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberFollow_requestSummary: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["FollowRequestSummaryResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberFollow_refuse: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                memberId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberFollow_accept: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                memberId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberFollow_removeFollower: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                memberId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberFollow_follow: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                memberId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MemberFollowResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberFollow_unfollow: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                memberId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberAlerts_update: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                memberId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["MemberAlertsRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MemberFollowResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    GifFavorite_list: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["GifFavoriteResponse"][];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    GifFavorite_importAll: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["GifFavoriteImportRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["GifFavoriteResponse"][];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    GifFavorite_add: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                gifId: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["GifFavoriteRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["GifFavoriteResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    GifFavorite_remove: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                gifId: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberSafety_mutes: {
        parameters: {
            query?: {
                cursor?: string;
                limit?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseMemberSummaryResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberSafety_mute: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                memberId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberSafety_unmute: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                memberId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberProfile_pin: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PinnedPostRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SocialPreferencesResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberProfile_unpin: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SocialPreferencesResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Quote_list: {
        parameters: {
            query?: {
                novelId?: number;
                q?: string;
                sort?: string;
                days?: number;
                page?: number;
                size?: number;
                novelIds?: number[];
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PageResponseQuoteResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Quote_counts: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["NovelQuoteCountResponse"][];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ReactionFrequency_frequent: {
        parameters: {
            query?: {
                limit?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["FrequentReactionResponse"][];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberProfile_preferences: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SocialPreferencesResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberProfile_updatePreferences: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SocialPreferencesRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SocialPreferencesResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberSuggestion_dismiss: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                memberId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberSuggestion_restore: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                memberId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberFollow_search: {
        parameters: {
            query: {
                q: string;
                cursor?: string;
                limit?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseMemberSummaryResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberSuggestion_suggestions: {
        parameters: {
            query?: {
                cursor?: string;
                limit?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseMemberSuggestionResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberComments_comments: {
        parameters: {
            query?: {
                cursor?: string;
                limit?: number;
                preview?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseMemberCommentResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberComments_reveal: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
                kind: components["schemas"]["MemberCommentKind"];
                commentId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MemberCommentResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberFollow_followers: {
        parameters: {
            query?: {
                q?: string;
                cursor?: string;
                limit?: number;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseMemberSummaryResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberFollow_knownFollowers: {
        parameters: {
            query?: {
                q?: string;
                cursor?: string;
                limit?: number;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseMemberSummaryResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberFollow_following: {
        parameters: {
            query?: {
                q?: string;
                cursor?: string;
                limit?: number;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseMemberSummaryResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialFeed_memberPosts: {
        parameters: {
            query?: {
                cursor?: string;
                limit?: number;
                kind?: components["schemas"]["SocialPostKind"][];
                preview?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseSocialPostResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberProfile_profile: {
        parameters: {
            query?: {
                preview?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MemberProfileResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberSafety_reportMember: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SocialReportRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberProfile_shelfNovels: {
        parameters: {
            query?: {
                cursor?: string;
                limit?: number;
            };
            header?: never;
            path: {
                id: number;
                shelfId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseSharedShelfNovelResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberStats_stats: {
        parameters: {
            query?: {
                period?: components["schemas"]["StatsPeriod"];
                tz?: string;
                preview?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MemberStatsResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberSuggestion_similar: {
        parameters: {
            query?: {
                limit?: number;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MemberSuggestionResponse"][];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MessagingCandidate_candidates: {
        parameters: {
            query?: {
                q?: string;
                cursor?: string;
                limit?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseMessagingCandidateResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MessagingCandidate_candidate: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                memberId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MessagingCandidateResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectConversation_conversations: {
        parameters: {
            query?: {
                filter?: "inbox" | "unread" | "requests" | "archived";
                q?: string;
                cursor?: string;
                limit?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseDirectConversationResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectConversation_open: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["DirectConversationRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["DirectConversationResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectConversation_alerts: {
        parameters: {
            query?: {
                after?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseDirectAlertResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectConversation_conversation: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["DirectConversationResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectConversation_delete: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectConversation_update: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["PreferencesRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["DirectConversationResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectConversation_accept: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectConversation_delivered: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ReceiptRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectMessage_messages: {
        parameters: {
            query?: {
                before?: number;
                after?: number;
                limit?: number;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["DirectMessagePageResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectMessage_send: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["DirectMessageRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["DirectMessageResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectMessage_message: {
        parameters: {
            query?: {
                reveal?: boolean;
            };
            header?: never;
            path: {
                id: number;
                messageId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["DirectMessageResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectMessage_deleteForMe: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
                messageId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectMessage_edit: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
                messageId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["EditRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["DirectMessageResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectMessage_anchor: {
        parameters: {
            query?: {
                reveal?: boolean;
            };
            header?: never;
            path: {
                id: number;
                messageId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["QuoteAnchorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectMessage_unsend: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
                messageId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectMessage_react: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
                messageId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["DirectReactionRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectMessage_unreact: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
                messageId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MessageReport_reportMessage: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
                messageId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SocialReportRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectConversation_read: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ReceiptRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MessageReport_reportConversation: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SocialReportRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectConversation_decline: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    DirectConversation_typing: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["TypingRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MessagingSettings_settings: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MessagingSettingsResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MessagingSettings_update: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["MessagingSettingsRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MessagingSettingsResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MessagingStream_stream: {
        parameters: {
            query?: {
                /** @description An id the app draws once per installation; its new stream replaces its previous one. */
                device?: string;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description An authenticated SSE stream with events named messaging. */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "text/event-stream": components["schemas"]["MessagingStreamResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MessagingStream_unread: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["UnreadResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Notification_list: {
        parameters: {
            query?: {
                unreadOnly?: boolean;
                /** @description Read changes after this sequence, oldest first. Start unread catch-up at zero. Omit for newest first. With unreadOnly=false, zero still requests the newest page. */
                after?: number;
                page?: number;
                size?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PageResponseNotificationResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Notification_markCommentRead: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                kind: components["schemas"]["SourceKind"];
                commentId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["NotificationReadResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Notification_markAllRead: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    NotificationStream_stream: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description Events named notification, whose data is this body */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "text/event-stream": components["schemas"]["NotificationStreamResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Notification_unreadCount: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["UnreadCountResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Notification_unreadIds: {
        parameters: {
            query: {
                ids: number[];
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": number[];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Notification_get: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["NotificationResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Notification_markRead: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Novel_findById: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["NovelRefResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    ChapterComment_countsByNovel: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                novelId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": {
                        [key: string]: number;
                    };
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Review_list: {
        parameters: {
            query?: {
                page?: number;
                size?: number;
            };
            header?: never;
            path: {
                novelId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PageResponseReviewResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Review_upsert: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                novelId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpsertReviewRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ReviewResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Review_myReview: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                novelId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ReviewResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Review_deleteMine: {
        parameters: {
            query?: {
                reviewId?: number;
            };
            header?: never;
            path: {
                novelId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Review_summary: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                novelId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ReviewSummaryResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PassageComment_delete: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                annotationId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    AnnotationAnchor_anchor: {
        parameters: {
            query?: {
                reveal?: boolean;
            };
            header?: never;
            path: {
                annotationId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["AnnotationAnchorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PassageComment_updatePassageComment: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                annotationId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdatePassageCommentRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PassageCommentResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PassageComment_commentReactors: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                annotationId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ReactorResponse"][];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PassageComment_reactToComment: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                annotationId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ReactToCommentRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CommentReactionsResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PassageComment_voteOnComment: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                annotationId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["VoteOnCommentRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CommentVotesResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PassageActivity_emojis: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": string[];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Quote_delete: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                quoteId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Quote_anchor: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                quoteId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["QuoteAnchorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    QuoteCard_save: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                quoteId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["QuoteCardDesign"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["QuoteCardResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    QuoteCard_savePhoto: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                quoteId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "multipart/form-data": {
                    /** Format: binary */
                    image: Blob;
                };
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["QuoteCardResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    QuotePrint_create: {
        parameters: {
            query?: never;
            header?: {
                "Idempotency-Key"?: string;
            };
            path: {
                quoteId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "multipart/form-data": components["schemas"]["PrintUpload"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["QuotePrintResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Quote_markSpoiler: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                quoteId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Quote_unmarkSpoiler: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                quoteId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Release_latest: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["LatestReleaseResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Sheet_report: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SheetReportRequest"];
            };
        };
        responses: {
            /** @description Edition known already */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SheetReportResponse"];
                };
            };
            /** @description Work and edition created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SheetReportResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Sheet_lookup: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SheetLookupRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SheetLookupResponse"][];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostComment_locate: {
        parameters: {
            query?: {
                sort?: string;
                size?: number;
                reveal?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PostCommentLocationResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostComment_delete: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostComment_update: {
        parameters: {
            query?: {
                reveal?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateChapterCommentRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ChapterCommentResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostLike_ofComment: {
        parameters: {
            query?: {
                page?: number;
                size?: number;
                reveal?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PageResponseLikerResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostComment_reactors: {
        parameters: {
            query?: {
                reveal?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ReactorResponse"][];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostComment_react: {
        parameters: {
            query?: {
                reveal?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ReactToCommentRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CommentReactionsResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostComment_vote: {
        parameters: {
            query?: {
                reveal?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["VoteOnCommentRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CommentVotesResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Composer_context: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ComposerContextResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialFeed_feed: {
        parameters: {
            query?: {
                scope?: "following" | "community";
                cursor?: string;
                limit?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseSocialPostResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialMedia_upload: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "multipart/form-data": {
                    /** Format: binary */
                    image: Blob;
                };
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SocialMediaResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberSuggestion_postMentionSuggestions: {
        parameters: {
            query?: {
                query?: string;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MentionSuggestionResponse"][];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialInbox_notifications: {
        parameters: {
            query?: {
                unreadOnly?: boolean;
                cursor?: string;
                limit?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SocialInboxResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialInbox_activeAlerts: {
        parameters: {
            query: {
                keys: string[];
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": string[];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialInbox_alerts: {
        parameters: {
            query: {
                after: number;
                limit?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SocialNoticeResponse"][];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialInbox_readGroup: {
        parameters: {
            query: {
                keys: string[];
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialInbox_markAllRead: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialInbox_readTarget: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                kind: string;
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialInbox_unreadGroup: {
        parameters: {
            query: {
                keys: string[];
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialInbox_inboxUnreadCount: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["UnreadCountResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialInbox_noticeTarget: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SocialNoticeResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialInbox_markRead: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialInbox_markUnread: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialPublication_publish: {
        parameters: {
            query?: never;
            header: {
                "Idempotency-Key": string;
            };
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateSocialPostRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SocialPostResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialFeed_post: {
        parameters: {
            query?: {
                preview?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SocialPostResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialPublication_withdraw: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialPublication_updateSocialPost: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateSocialPostRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SocialPostResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialPublication_anchor: {
        parameters: {
            query?: {
                reveal?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["QuoteAnchorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostComment_list: {
        parameters: {
            query?: {
                sort?: string;
                page?: number;
                size?: number;
                reveal?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PageResponseChapterCommentResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostComment_create: {
        parameters: {
            query?: {
                reveal?: boolean;
            };
            header?: {
                "Idempotency-Key"?: string | null;
            };
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["CreateChapterCommentRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ChapterCommentResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostModeration_hide: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostModeration_unhide: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostLike_ofPost: {
        parameters: {
            query?: {
                page?: number;
                size?: number;
                reveal?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PageResponseLikerResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostComment_suggest: {
        parameters: {
            query?: {
                query?: string;
                replyTo?: number;
                reveal?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["MentionSuggestionResponse"][];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialFeed_profileQuote: {
        parameters: {
            query?: {
                preview?: boolean;
                reveal?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SocialPostResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostConversation_react: {
        parameters: {
            query?: {
                reveal?: boolean;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SocialPostResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostConversation_removeReaction: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SocialPostResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostConversation_replies: {
        parameters: {
            query?: {
                reveal?: boolean;
                cursor?: string;
                limit?: number;
            };
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["CursorPageResponseSocialReplyResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostConversation_reply: {
        parameters: {
            query?: {
                reveal?: boolean;
            };
            header?: {
                "Idempotency-Key"?: string | null;
            };
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SocialReplyRequest"];
            };
        };
        responses: {
            /** @description Created */
            201: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SocialReplyResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    PostConversation_removeReply: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
                replyId: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberSafety_reportReply: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
                replyId: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SocialReportRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MemberSafety_reportPost: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SocialReportRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SocialFeed_reveal: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SocialPostResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Sync_sync: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["SyncRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["SyncResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SyncCover_download: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                sha256: string;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "image/jpeg": Blob;
                    "image/png": Blob;
                    "image/webp": Blob;
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    SyncCover_upload: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                sha256: string;
            };
            cookie?: never;
        };
        requestBody: {
            content: {
                "multipart/form-data": {
                    /** Format: binary */
                    image: Blob;
                };
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Profile_me: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["UserResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Profile_deleteMe: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Profile_updateMe: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["UpdateProfileRequest"];
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["UserResponse"];
                };
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Profile_uploadAvatar: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "multipart/form-data": {
                    /** Format: binary */
                    file: Blob;
                };
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["UserResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Profile_deleteAvatar: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["UserResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Profile_uploadBanner: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "multipart/form-data": {
                    /** Format: binary */
                    file: Blob;
                };
            };
        };
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["UserResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Profile_deleteBanner: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["UserResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    MyComments_list: {
        parameters: {
            query?: {
                page?: number;
                size?: number;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["PageResponseMyCommentResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    Profile_changePassword: {
        parameters: {
            query?: never;
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody: {
            content: {
                "application/json": components["schemas"]["ChangePasswordRequest"];
            };
        };
        responses: {
            /** @description No Content */
            204: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Invalid body */
            400: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ValidationErrorResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    User_search: {
        parameters: {
            query: {
                q: string;
            };
            header?: never;
            path?: never;
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["UserSearchResponse"][];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
    User_findById: {
        parameters: {
            query?: never;
            header?: never;
            path: {
                id: number;
            };
            cookie?: never;
        };
        requestBody?: never;
        responses: {
            /** @description OK */
            200: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["UserResponse"];
                };
            };
            /** @description Not authenticated */
            401: {
                headers: {
                    [name: string]: unknown;
                };
                content?: never;
            };
            /** @description Error */
            default: {
                headers: {
                    [name: string]: unknown;
                };
                content: {
                    "application/json": components["schemas"]["ErrorResponse"];
                };
            };
        };
    };
}
