package com.novelrealm.platform.web;

import java.util.List;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.deser.jdk.StringDeserializer;
import tools.jackson.databind.exc.MismatchedInputException;

/**
 * The characters no text of a request may hold: the NUL, which PostgreSQL refuses in a text column, and half of a
 * surrogate pair, which its driver silently stores as "?". {@link WebConfig} applies the rule to every JSON string
 * and every request parameter before a module reads them, so that no module checks it again.
 */
public final class SafeTextValidator {

    private SafeTextValidator() {
    }

    /** Java's strip leaves nonbreaking spaces in place. Keep them in a sentence, but never count them as words. */
    public static @Nullable String words(@Nullable String raw) {
        if (raw == null) {
            return null;
        }

        String text = raw.strip();

        return text.codePoints().anyMatch(c -> !Character.isWhitespace(c) && !Character.isSpaceChar(c)) ? text : null;
    }

    static boolean isSafe(String text) {
        return text.codePoints().noneMatch(SafeTextValidator::isUnsafe);
    }

    // A surrogate stands alone here: codePoints() joins the two halves of a pair into one supplementary code point.
    private static boolean isUnsafe(int codePoint) {
        return codePoint == 0 || Character.getType(codePoint) == Character.SURROGATE;
    }

    /** Reads a JSON string as Jackson does, then refuses it when it breaks the rule. */
    static final class SafeStringDeserializer extends StringDeserializer {

        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) {
            String value = super.deserialize(parser, context);

            if (value != null && !isSafe(value)) {
                throw new UnsafeJsonTextException(parser);
            }

            return value;
        }
    }

    /**
     * A JSON string that breaks the rule. Jackson adds the path of the string on its way out of the body, and Spring
     * wraps the exception in an {@code HttpMessageNotReadableException}.
     */
    static final class UnsafeJsonTextException extends MismatchedInputException {

        UnsafeJsonTextException(JsonParser parser) {
            super(parser, "Disallowed character in JSON string", String.class);
        }

        /** The field as a client names it, such as {@code body} or {@code tags[1]}. */
        String field() {
            List<JacksonException.Reference> path = getPath();

            return path.stream()
                    .map(reference -> reference.getPropertyName() != null
                            ? "." + reference.getPropertyName()
                            : "[" + reference.getIndex() + "]")
                    .collect(Collectors.joining())
                    .replaceFirst("^\\.", "");
        }
    }
}
