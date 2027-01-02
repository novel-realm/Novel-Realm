package com.novelrealm.module.sync.setting;

import com.novelrealm.module.sync.exchange.SyncNovelId;
import com.novelrealm.module.sync.exchange.SyncRequest.SyncHistoryClear;

/**
 * A clear of a member's history as the server holds it.
 *
 * @param source  the source of the novel it clears, empty for the whole history
 * @param address the address of that novel, empty for the whole history
 * @param at      the stamp before which every reading it covers is cleared
 */
public record HistoryClearProjection(String source, String address, long at, long seq) {

    /** The scope of a clear of the whole history. */
    public static final String EVERYTHING = "*";

    /** What separates the source, which never holds it, from the address in the scope of a clear of one novel. */
    public static final String SCOPE_SEPARATOR = "|";

    public boolean coversEverything() {
        return source.isEmpty() && address.isEmpty();
    }

    public boolean covers(SyncNovelId novel) {
        return coversEverything() || (source.equals(novel.source()) && address.equals(novel.url()));
    }

    public SyncHistoryClear toPull() {
        return new SyncHistoryClear(coversEverything() ? EVERYTHING : source + SCOPE_SEPARATOR + address, at);
    }
}
