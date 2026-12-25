package com.novelrealm.module.insight.search;

import java.util.List;

/** The first members and novels whose name holds the words searched, the closest first. */
record InsightSearchResponse(List<FoundMemberResponse> members, List<FoundNovelResponse> novels) {

    record FoundMemberResponse(long id, String pseudo) {}

    record FoundNovelResponse(long id, String title, String author) {}
}
