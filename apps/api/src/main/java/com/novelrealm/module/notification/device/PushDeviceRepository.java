package com.novelrealm.module.notification.device;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.jspecify.annotations.Nullable;

interface PushDeviceRepository extends JpaRepository<PushDeviceEntity, Long> {

    Optional<PushDeviceEntity> findByToken(String token);

    /**
     * Registers a device, or updates the one of its token, in one statement: two first registrations of a token at
     * once, as a sign-in and a renewed token can be, meet in the unique index instead of failing on it.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            INSERT INTO push_device (user_id, token, notifications_enabled, social_enabled, reactions_enabled,
                                     direct_enabled, disabled_kinds, app_version, sync_device_id, created_at, last_seen_at)
            VALUES (:userId, :token, :notificationsEnabled, :socialEnabled, :reactionsEnabled,
                    :direct, :disabled, :appVersion, CAST(:syncDeviceId AS uuid), :now, :now)
            ON CONFLICT (token) DO UPDATE SET
                user_id = EXCLUDED.user_id,
                notifications_enabled = EXCLUDED.notifications_enabled,
                social_enabled = EXCLUDED.social_enabled,
                reactions_enabled = EXCLUDED.reactions_enabled,
                direct_enabled = EXCLUDED.direct_enabled,
                disabled_kinds = EXCLUDED.disabled_kinds,
                app_version = EXCLUDED.app_version,
                sync_device_id = COALESCE(EXCLUDED.sync_device_id, push_device.sync_device_id),
                last_seen_at = EXCLUDED.last_seen_at
            """,
            nativeQuery = true)
    void upsert(
            @Param("userId") Long userId,
            @Param("token") String token,
            @Param("notificationsEnabled") boolean notificationsEnabled,
            @Param("socialEnabled") boolean socialEnabled,
            @Param("reactionsEnabled") boolean reactionsEnabled,
            @Param("direct") boolean direct,
            @Param("disabled") @Nullable String disabled,
            @Param("appVersion") @Nullable String appVersion,
            @Param("syncDeviceId") @Nullable String syncDeviceId,
            @Param("now") Instant now);

    /** Forgets the devices of a user past the most recently seen ones. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            DELETE FROM push_device
            WHERE user_id = :userId
              AND id NOT IN (SELECT id FROM push_device
                             WHERE user_id = :userId
                             ORDER BY last_seen_at DESC, id DESC
                             LIMIT :kept)
            """,
            nativeQuery = true)
    int deleteAllButLatestSeen(@Param("userId") Long userId, @Param("kept") int kept);

    List<PushDeviceEntity> findByUserId(Long userId);

    List<PushDeviceEntity> findByUserIdIn(List<Long> userIds);

    /** Every device of the user but the one the sync names so, which holds the change already. */
    @Query("""
            select d.token from PushDeviceEntity d
            where d.userId = :userId and (d.syncDeviceId is null or d.syncDeviceId <> :syncDeviceId)
            """)
    List<String> tokensExcept(@Param("userId") Long userId, @Param("syncDeviceId") UUID syncDeviceId);

    @Modifying
    @Query("delete from PushDeviceEntity x where x.userId = :userId")
    void deleteDevicesOf(@Param("userId") Long userId);

    @Modifying
    @Query("delete from PushDeviceEntity x where x.token = :token")
    int deleteByToken(@Param("token") String token);

    @Modifying
    @Query("delete from PushDeviceEntity x where x.token = :token and x.userId = :userId")
    int deleteByTokenAndUserId(@Param("token") String token, @Param("userId") Long userId);

    @Modifying
    @Query("delete from PushDeviceEntity x where x.lastSeenAt < :before")
    int deleteUnseenSince(@Param("before") Instant before);
}
