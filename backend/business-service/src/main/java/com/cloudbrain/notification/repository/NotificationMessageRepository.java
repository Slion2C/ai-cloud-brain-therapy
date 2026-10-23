package com.cloudbrain.notification.repository;

import com.cloudbrain.notification.domain.NotificationMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface NotificationMessageRepository extends JpaRepository<NotificationMessage, Long> {

    List<NotificationMessage> findTop50ByReceiverTypeAndReceiverIdOrderByCreatedAtDesc(String receiverType,
                                                                                       Long receiverId);

    long countByReceiverTypeAndReceiverIdAndStatus(String receiverType, Long receiverId, String status);

    Optional<NotificationMessage> findByEventId(String eventId);

    List<NotificationMessage> findTop50ByReceiverTypeAndReceiverIdAndDeliveryStatusInAndAckedAtIsNullOrderByCreatedAtDesc(
            String receiverType,
            Long receiverId,
            List<String> deliveryStatuses
    );

    @Query("""
            select message from NotificationMessage message
            where message.ackedAt is null
              and message.deliveryStatus in ('PENDING', 'DELIVERED')
              and message.retryCount < :maxAttempts
              and (message.nextRetryAt is null or message.nextRetryAt <= :now)
            order by message.createdAt asc
            """)
    List<NotificationMessage> findDueForRetry(@Param("now") LocalDateTime now,
                                               @Param("maxAttempts") int maxAttempts);

    @Query("""
            select message from NotificationMessage message
            where (:receiverType is null or message.receiverType = :receiverType)
              and (:messageType is null or message.messageType = :messageType)
              and (:status is null or message.status = :status)
              and (:deliveryStatus is null or message.deliveryStatus = :deliveryStatus)
              and (
                    :keyword is null
                    or lower(message.title) like lower(concat('%', :keyword, '%'))
                    or lower(message.content) like lower(concat('%', :keyword, '%'))
                    or lower(message.messageType) like lower(concat('%', :keyword, '%'))
                  )
            """)
    List<NotificationMessage> searchForAdmin(@Param("receiverType") String receiverType,
                                             @Param("messageType") String messageType,
                                             @Param("status") String status,
                                             @Param("deliveryStatus") String deliveryStatus,
                                             @Param("keyword") String keyword,
                                             Pageable pageable);
}
