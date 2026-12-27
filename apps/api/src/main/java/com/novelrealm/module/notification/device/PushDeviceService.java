package com.novelrealm.module.notification.device;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novelrealm.module.account.directory.AccountDeletedEvent;
import com.novelrealm.module.account.directory.UserDirectoryService;

/**
 * The devices of the users. A token names one installation of the app: registering it from another account moves it
 * to that account, so that a phone shared by two accounts rings for the one signed in.
 */
@Service
public class PushDeviceService {

    /** A device unseen this long has been uninstalled, or has not opened the app for months: it is forgotten. */
    static final Duration FORGOTTEN_AFTER = Duration.ofDays(60);

    /** The devices an account rings at most: a phone, a tablet, and the tokens a reinstallation leaves behind. */
    static final int MAX_DEVICES_PER_USER = 10;

    private final PushDeviceRepository deviceRepository;
    private final UserDirectoryService userDirectory;

    PushDeviceService(PushDeviceRepository deviceRepository, UserDirectoryService userDirectory) {
        this.deviceRepository = deviceRepository;
        this.userDirectory = userDirectory;
    }

    /**
     * Registers the device for the account, or tells again the state of its channels, then forgets the devices of the
     * account past the {@value #MAX_DEVICES_PER_USER} most recently seen: a token renewed often must not ring a phone
     * through every one of its past tokens.
     */
    @Transactional
    void register(String email, PushDeviceRequest request) {
        Long userId = userDirectory.requireIdByEmail(email);
        userDirectory.lockWriter(userId);

        deviceRepository.upsert(userId, request.token(), request.notificationsEnabled(), request.socialEnabled(),
                request.reactionsEnabled(), !Boolean.FALSE.equals(request.directEnabled()),
                request.disabledKinds(), request.appVersion(),
                Objects.toString(request.syncDeviceId(), null), Instant.now());
        deviceRepository.deleteAllButLatestSeen(userId, MAX_DEVICES_PER_USER);
    }

    @EventListener
    @Transactional
    void onAccountDeleted(AccountDeletedEvent event) {
        deviceRepository.deleteDevicesOf(event.userId());
    }

    /** Only a device of the account: another account cannot silence a device it does not own. */
    @Transactional
    void remove(String email, String token) {
        deviceRepository.deleteByTokenAndUserId(token, userDirectory.requireIdByEmail(email));
    }

    /** The tokens of the devices of the user that show a notification of this type. */
    @Transactional(readOnly = true)
    public List<String> tokensShowing(long userId, String kind) {
        return deviceRepository.findByUserId(userId).stream()
                .filter(device -> device.shows(kind))
                .map(PushDeviceEntity::getToken)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<Long, List<String>> tokensByMember(List<Long> recipients, String kind) {
        return deviceRepository.findByUserIdIn(recipients).stream().filter(device -> device.shows(kind))
                .collect(Collectors.groupingBy(PushDeviceEntity::getUserId,
                        Collectors.mapping(PushDeviceEntity::getToken, Collectors.toList())));
    }

    /** Read sync must reach devices even after their notification channels are disabled. */
    @Transactional(readOnly = true)
    public List<String> tokensOf(Long userId) {
        return deviceRepository.findByUserId(userId).stream().map(PushDeviceEntity::getToken).toList();
    }

    /** The devices of the user but the one the sync names so, which a sync it pushed need not ring. */
    @Transactional(readOnly = true)
    public List<String> tokensExcept(Long userId, UUID syncDeviceId) {
        return deviceRepository.tokensExcept(userId, syncDeviceId);
    }

    /** A token that FCM no longer knows: the app was uninstalled, or its data cleared. */
    @Transactional
    public void forget(String token) {
        deviceRepository.deleteByToken(token);
    }

    @Transactional
    int forgetUnseen() {
        return deviceRepository.deleteUnseenSince(Instant.now().minus(FORGOTTEN_AFTER));
    }
}
