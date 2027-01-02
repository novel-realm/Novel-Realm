package com.novelrealm.module.catalog.sheet;

import java.util.Map;

/**
 * A report created an edition or added chapters to one. It is published in the transaction of the report, so that the
 * module that keeps the members' own copies of their novels links, there, the rows it held by this address and by the
 * addresses of these chapters to the ids the catalogue gave them.
 *
 * @param source        the source of the edition: a family key, or a fixed name in a repository
 * @param address       the address of the novel at the source, as the edition keeps it
 * @param created       whether the report created the edition
 * @param addedChapters the id of each chapter the report added, by its address at the source
 */
public record SheetStoredEvent(
        long novelId, long editionId, String source, String address, boolean created,
        Map<String, Long> addedChapters) {

    public SheetStoredEvent {
        addedChapters = Map.copyOf(addedChapters);
    }
}
