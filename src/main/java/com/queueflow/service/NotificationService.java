package com.queueflow.service;

import com.queueflow.entity.Notification;
import com.queueflow.entity.Token;
import com.queueflow.entity.User;
import com.queueflow.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;

    @Transactional
    public void notify(User user, Token token, String type, String message) {
        if (token != null
                && notificationRepository.existsByUserAndTokenAndType(user, token, type)) {
            return; // avoid duplicates
        }
        notificationRepository.save(Notification.builder()
                .user(user)
                .token(token)
                .type(type)
                .message(message)
                .read(false)
                .build());
    }

    @Transactional(readOnly = true)
    public long unreadCount(User user) {
        return notificationRepository.countByUserAndReadFalse(user);
    }

    @Transactional(readOnly = true)
    public List<Notification> recentFor(User user, int limit) {
        return notificationRepository.findTop10ByUserOrderByCreatedAtDesc(user);
    }

    @Transactional
    public void markRead(Notification notification, User owner) {
        if (!notification.getUser().getId().equals(owner.getId())) {
            throw new com.queueflow.exception.AppException("Not your notification");
        }
        notification.setRead(true);
        notificationRepository.save(notification);
    }

    @Transactional
    public void markAllRead(User user) {
        notificationRepository.findByUserOrderByCreatedAtDesc(user).stream()
                .filter(n -> !n.isRead())
                .forEach(n -> n.setRead(true));
    }
}
