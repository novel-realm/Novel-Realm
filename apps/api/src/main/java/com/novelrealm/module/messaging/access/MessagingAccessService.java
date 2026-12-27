package com.novelrealm.module.messaging.access;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.platform.web.ApiException;

@Service
public class MessagingAccessService {

    private static final String PARTICIPANTS = """
            SELECT c.id, m.user_id AS viewer, p.user_id AS peer, c.first_sender, m.state, p.state AS peer_state,
            """ + closedTo("m", "p") + """
             AS closed,
            """ + blockedBy("p", "m") + """
             AS blocked
            FROM dm_member m JOIN dm_conversation c ON c.id = m.conversation_id
            JOIN dm_member p ON p.conversation_id = c.id AND p.user_id <> m.user_id
            WHERE c.kind = 'DIRECT' AND c.id = ? AND m.user_id = ? AND
            """ + readableBy("m", "p");

    private final JdbcClient jdbc;
    private final UserDirectoryService directory;

    public MessagingAccessService(JdbcClient jdbc, UserDirectoryService directory) {
        this.jdbc = jdbc;
        this.directory = directory;
    }

    /**
     * The SQL condition for a member to read a direct conversation, given the aliases of both rows of {@code dm_member}.
     * A block takes it from the member who placed it only: the other must still be able to report what they received.
     */
    public static String readableBy(String member, String peer) {
        return "(" + member + ".state <> 'DECLINED' AND NOT " + blockedBy(member, peer) + ")";
    }

    /** The SQL condition, with the same aliases, for a conversation the member may read but no longer write in. */
    public static String closedTo(String member, String peer) {
        return "(" + blockedBy(peer, member) + " OR EXISTS (SELECT 1 FROM users former WHERE former.id = " + peer
                + ".user_id AND former.deleted_at IS NOT NULL))";
    }

    /**
     * The SQL condition, given the alias of the member's own row, for the messages of a conversation to count in the envelope
     * and to ring: the member neither muted it nor left it in the archives, which the next message brings it back from.
     */
    public static String heardBy(String member) {
        return "(NOT " + member + ".muted AND NOT " + member + ".archived)";
    }

    /** The SQL condition, given the alias of a message and the id of a member, for the member to have deleted it for themselves. */
    public static String hiddenFrom(String message, String member) {
        return "EXISTS (SELECT 1 FROM dm_hidden h WHERE h.message_id = " + message + ".id AND h.user_id = " + member + ")";
    }

    private static String blockedBy(String owner, String member) {
        return "EXISTS (SELECT 1 FROM social_restriction r WHERE r.kind = 'BLOCK' AND r.owner_id = " + owner
                + ".user_id AND r.member_id = " + member + ".user_id)";
    }

    public long viewer(String email) {
        return directory.requireIdByEmail(email);
    }

    public void lockPair(long viewer, long peer) {
        if (viewer == peer) {
            throw invalid(MessagingErrorKind.MESSAGE_SELF_TARGET);
        }

        lockParticipants(viewer, peer);
        boolean available = jdbc.sql("SELECT id FROM users WHERE id = ? AND deleted_at IS NULL AND NOT social_blocked(?, id)")
                .params(peer, viewer).query(Long.class).optional().isPresent();

        if (!available) {
            throw unavailable();
        }
    }

    /** A former member still owns one side of the history. Always lock both identities in ascending order. */
    private void lockParticipants(long viewer, long peer) {
        if (viewer < peer) {
            directory.lockWriter(viewer);
            directory.lockIdentity(peer);
        } else {
            directory.lockIdentity(peer);
            directory.lockWriter(viewer);
        }
    }

    public boolean visible(long viewer, long conversation) {
        return jdbc.sql("SELECT EXISTS (" + PARTICIPANTS + ")").params(conversation, viewer).query(Boolean.class).single();
    }

    public ConversationAccessProjection require(long viewer, long conversation) {
        return jdbc.sql(PARTICIPANTS).params(conversation, viewer).query(ConversationAccessProjection.class)
                .optional().orElseThrow(MessagingAccessService::unavailable);
    }

    public ConversationAccessProjection lock(long viewer, long conversation) {
        var current = require(viewer, conversation);
        lockParticipants(viewer, current.peer());

        return require(viewer, conversation);
    }

    public void requireContact(ConversationAccessProjection context) {
        if (context.closed()) {
            throw new ApiException(MessagingErrorKind.RECIPIENT_REFUSES_MESSAGES);
        }
    }

    public void requireAccepted(ConversationAccessProjection context) {
        requireContact(context);

        if (!context.accepted()) {
            throw conflict(MessagingErrorKind.REQUEST_NOT_ACCEPTED);
        }
    }

    /** A request is answered, never emptied: without its only message it could be neither accepted nor declined. */
    public void requireAnswered(ConversationAccessProjection context) {
        if (context.state().equals("REQUEST")) {
            throw conflict(MessagingErrorKind.REQUEST_DECLINE_REQUIRED);
        }
    }

    public static ApiException unavailable() {
        return new ApiException(MessagingErrorKind.CONVERSATION_UNAVAILABLE);
    }

    public static ApiException invalid(MessagingErrorKind code) {
        return new ApiException(code);
    }

    public static ApiException conflict(MessagingErrorKind code) {
        return new ApiException(code);
    }
}
