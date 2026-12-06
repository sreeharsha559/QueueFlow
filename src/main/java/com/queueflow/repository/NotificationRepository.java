package com.queueflow.repository;

import com.queueflow.entity.Notification;
import com.queueflow.entity.Token;
import com.queueflow.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findByUserOrderByCreatedAtDesc(User user);
    List<Notification> findTop10ByUserOrderByCreatedAtDesc(User user);
    long countByUserAndReadFalse(User user);
    boolean existsByUserAndTokenAndType(User user, Token token, String type);
    List<Notification> findByToken(Token token);
}
