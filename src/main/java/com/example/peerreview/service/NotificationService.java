package com.example.peerreview.service;

import com.example.peerreview.api.ApiModels.NotificationView;
import com.example.peerreview.domain.Notification;
import com.example.peerreview.domain.UserAccount;
import com.example.peerreview.exception.BusinessException;
import com.example.peerreview.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;

    public NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Transactional
    public void create(UserAccount user, String type, String message, String objectType, Long objectId) {
        Notification notification = new Notification();
        notification.setUser(user);
        notification.setType(type);
        notification.setMessage(message);
        notification.setObjectType(objectType);
        notification.setObjectId(objectId);
        notificationRepository.save(notification);
    }

    @Transactional(readOnly = true)
    public List<NotificationView> list(Long userId) {
        return notificationRepository.findAllByUserIdOrderByCreatedAtDesc(userId).stream().map(this::view).toList();
    }

    @Transactional
    public void markRead(Long id, Long userId) {
        Notification notification = notificationRepository.findById(id)
                .orElseThrow(() -> BusinessException.notFound("通知不存在"));
        if (!notification.getUser().getId().equals(userId)) {
            throw BusinessException.forbidden("不能操作其他人的通知");
        }
        notification.setRead(true);
        notificationRepository.save(notification);
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return notificationRepository.countByUserIdAndReadFalse(userId);
    }

    private NotificationView view(Notification item) {
        return new NotificationView(
                item.getId(),
                item.getType(),
                item.getMessage(),
                item.getObjectType(),
                item.getObjectId(),
                item.isRead(),
                item.getCreatedAt()
        );
    }
}
