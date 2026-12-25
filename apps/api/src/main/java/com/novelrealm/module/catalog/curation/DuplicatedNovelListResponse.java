package com.novelrealm.module.catalog.curation;

import java.util.List;

/** The novels the catalogue holds as several works, those whose readers are cut from the discussion first. */
record DuplicatedNovelListResponse(List<DuplicatedNovelResponse> novels) {

    /** {@code sameAuthor} is false when the works name their author differently, which calls for a look. */
    record DuplicatedNovelResponse(String title, boolean sameAuthor, List<DuplicatedWorkResponse> works) {}

    /** {@code readers} are the members who opened it, {@code comments} those on its passages and under its chapters. */
    record DuplicatedWorkResponse(long novelId, String title, String author, List<String> sources, long readers,
            long comments, long reviews) {}
}
