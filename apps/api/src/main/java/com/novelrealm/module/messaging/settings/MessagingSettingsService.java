package com.novelrealm.module.messaging.settings;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.UserDirectoryService;
import com.novelrealm.module.messaging.access.MessagingAccessService;
import com.novelrealm.module.messaging.access.MessagingErrorKind;
import com.novelrealm.module.messaging.delivery.DirectAlertEvent;

@Service
public class MessagingSettingsService {

    private final JdbcClient jdbc;
    private final UserDirectoryService directory;

    private final ApplicationEventPublisher events;

    MessagingSettingsService(JdbcClient jdbc, UserDirectoryService directory, ApplicationEventPublisher events) {
        this.events = events;
        this.jdbc = jdbc;
        this.directory = directory;
    }

    /** The SQL expression for who may write to {@code user}: the {@code chosen} audience, else the one of their profile. */
    public static String effectiveAudience(String chosen, String user) {
        return "coalesce(" + chosen + ", " + defaultAudience(user) + ")";
    }

    private static String defaultAudience(String user) {
        return "CASE WHEN social_in_audience(0, " + user + ") THEN 'EVERYONE' ELSE 'FOLLOWERS' END";
    }

    public MessagingSettingsResponse get(long user) {
        return jdbc.sql("SELECT audience AS who_can_write, " + effectiveAudience("audience", ":user") + " AS effective_audience, "
                + defaultAudience(":user") + " AS default_audience, " + """
                    coalesce(read_receipts, true) AS read_receipts, coalesce(push_previews, true) AS push_previews
                FROM (SELECT 1) defaults LEFT JOIN dm_settings ON user_id = :user
                """).param("user", user).query(MessagingSettingsResponse.class).single();
    }

    @Transactional
    public MessagingSettingsResponse update(long user, MessagingSettingsRequest request) {
        if (Boolean.TRUE.equals(request.useProfileDefault()) && request.whoCanWrite() != null) {
            throw MessagingAccessService.invalid(MessagingErrorKind.UNKNOWN_MESSAGING_RULE);
        }

        directory.lockWriter(user);
        jdbc.sql("""
                INSERT INTO dm_settings(user_id, audience, read_receipts, push_previews)
                VALUES (:user, :audience, coalesce(:receipts, true), coalesce(:previews, true))
                ON CONFLICT (user_id) DO UPDATE SET
                    audience = CASE WHEN :reset THEN NULL ELSE coalesce(excluded.audience, dm_settings.audience) END,
                    read_receipts = coalesce(:receipts, dm_settings.read_receipts),
                    push_previews = coalesce(:previews, dm_settings.push_previews)
                """).param("user", user).param("audience", request.whoCanWrite() == null ? null : request.whoCanWrite().name())
                .param("receipts", request.readReceipts()).param("previews", request.pushPreviews())
                .param("reset", Boolean.TRUE.equals(request.useProfileDefault())).update();

        if (Boolean.FALSE.equals(request.readReceipts())) {
            jdbc.sql("UPDATE dm_member SET seen_id = 0 WHERE user_id = ? AND seen_id <> 0").param(user).update();
        }

        if (request.pushPreviews() != null) {
            events.publishEvent(new DirectAlertEvent(user));
        }

        return get(user);
    }
}
