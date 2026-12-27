package com.novelrealm.module.notification.read;

import java.util.List;

import org.springframework.context.ApplicationEventPublisher;

public record NotificationReadEvent(Long userId) {

    public static void signal(ApplicationEventPublisher events, List<Long> members) {
        members.stream().distinct().forEach(member -> events.publishEvent(new NotificationReadEvent(member)));
    }
}
