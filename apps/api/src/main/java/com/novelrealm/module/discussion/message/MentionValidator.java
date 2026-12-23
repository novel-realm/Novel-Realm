package com.novelrealm.module.discussion.message;

import java.util.BitSet;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/** Which members a text mentions, by their {@code @pseudo} as it is written there. */
public final class MentionValidator {

    private MentionValidator() {
    }

    /** A longer pseudo can include a space or a dot. Only a separate occurrence can mention the shorter one too. */
    public static Set<String> written(@Nullable String body, Collection<String> pseudos) {
        if (body == null || !body.contains("@")) {
            return Set.of();
        }

        List<String> handles = pseudos.stream().distinct().sorted(Comparator.comparingInt(String::length).reversed()).toList();
        var occupied = new BitSet(body.length());
        Set<String> written = new HashSet<>();

        for (String handle : handles) {
            var matches = Pattern.compile("(?<![\\p{L}\\p{N}_])@" + Pattern.quote(handle)
                    + "(?![\\p{L}\\p{N}_'’-])").matcher(body);

            while (matches.find()) {
                int next = occupied.nextSetBit(matches.start());

                if (next < 0 || next >= matches.end()) {
                    occupied.set(matches.start(), matches.end());
                    written.add(handle);
                }
            }
        }

        return written;
    }
}
