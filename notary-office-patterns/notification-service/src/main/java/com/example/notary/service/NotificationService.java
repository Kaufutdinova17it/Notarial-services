package com.example.notary.service;

import com.example.notary.model.Application;
import com.example.notary.model.Client;
import com.example.notary.model.Notification;
import com.example.notary.model.NotificationStatus;
import com.example.notary.model.NotificationType;
import com.example.notary.patterns.creational.factory.NotificationFactory;
import com.example.notary.patterns.structural.decorator.NotificationSender;
import com.example.notary.repository.NotificationRepository;

import java.util.List;

public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final NotificationSender sender;

    public NotificationService(NotificationRepository notificationRepository, NotificationSender sender) {
        this.notificationRepository = notificationRepository;
        this.sender = sender;
    }

    public Notification handleEvent(NotificationType eventType, Application application, Client client) {
        Notification notification = NotificationFactory.forEvent(eventType)
                .createNotification(application, client);
        try {
            sender.send(notification, client.getEmail());
            notification.setStatus(NotificationStatus.SENT);
        } catch (RuntimeException e) {
            notification.setStatus(NotificationStatus.FAILED);
        }
        return notificationRepository.save(notification);
    }

    public List<Notification> findByClientId(long clientId) {
        return notificationRepository.findByClientId(clientId);
    }

    public List<Notification> findAll() {
        return notificationRepository.findAll();
    }
}
