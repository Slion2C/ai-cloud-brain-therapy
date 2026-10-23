package com.cloudbrain.notification.template.repository;

import com.cloudbrain.notification.template.domain.NotificationTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NotificationTemplateRepository extends JpaRepository<NotificationTemplate, Long> {

    Optional<NotificationTemplate> findByMessageTypeAndReceiverType(String messageType, String receiverType);

    List<NotificationTemplate> findByMessageTypeContainingIgnoreCaseOrSceneNameContainingIgnoreCaseOrderByIdAsc(
            String messageType,
            String sceneName
    );
}
