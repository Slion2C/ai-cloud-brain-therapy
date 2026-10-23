package com.cloudbrain.notification.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.notification.domain.NotificationMessage;
import com.cloudbrain.notification.repository.NotificationMessageRepository;
import com.cloudbrain.notification.template.dto.NotificationTemplateDtos.RenderedNotification;
import com.cloudbrain.notification.template.service.NotificationTemplateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationMessageRepository repository;

    @Mock
    private NotificationDeliveryService deliveryService;

    @Mock
    private NotificationTemplateService templateService;

    private NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(repository, deliveryService, templateService);
    }

    @Test
    void createRendersAndSavesAndPublishes() {
        when(templateService.render("PATIENT", 1L, "TYPE", "title", "content"))
                .thenReturn(new RenderedNotification("RenderedTitle", "RenderedContent"));
        var saved = mock(NotificationMessage.class);
        when(repository.save(any())).thenReturn(saved);

        var result = service.create("PATIENT", 1L, "TYPE", "title", "content");

        verify(templateService).render("PATIENT", 1L, "TYPE", "title", "content");
        verify(repository).save(any());
        verify(deliveryService).publishCreated(saved);
    }

    @Test
    void listReturnsMessages() {
        when(repository.findTop50ByReceiverTypeAndReceiverIdOrderByCreatedAtDesc("PATIENT", 1L))
                .thenReturn(List.of(mock(NotificationMessage.class)));

        var result = service.list("PATIENT", 1L);

        assertThat(result).hasSize(1);
    }

    @Test
    void listWithUnreadOnlyFiltersUnread() {
        var unread = mock(NotificationMessage.class);
        when(unread.getStatus()).thenReturn("UNREAD");
        var read = mock(NotificationMessage.class);
        when(read.getStatus()).thenReturn("READ");
        when(repository.findTop50ByReceiverTypeAndReceiverIdOrderByCreatedAtDesc("PATIENT", 1L))
                .thenReturn(List.of(unread, read));

        var result = service.list("PATIENT", 1L, true);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getStatus()).isEqualTo("UNREAD");
    }

    @Test
    void listWithUnreadOnlyFalseReturnsAll() {
        when(repository.findTop50ByReceiverTypeAndReceiverIdOrderByCreatedAtDesc("PATIENT", 1L))
                .thenReturn(List.of(mock(NotificationMessage.class), mock(NotificationMessage.class)));

        var result = service.list("PATIENT", 1L, false);

        assertThat(result).hasSize(2);
    }

    @Test
    void markReadByCorrectReceiverMarksAndSaves() {
        var msg = mock(NotificationMessage.class);
        when(msg.belongsTo("PATIENT", 1L)).thenReturn(true);
        when(repository.findById(1L)).thenReturn(Optional.of(msg));
        when(repository.save(msg)).thenReturn(msg);

        var result = service.markRead("PATIENT", 1L, 1L);

        verify(msg).markRead();
        verify(repository).save(msg);
        verify(deliveryService).publishRead(msg);
    }

    @Test
    void markReadByWrongReceiverThrows403() {
        var msg = mock(NotificationMessage.class);
        when(msg.belongsTo("PATIENT", 1L)).thenReturn(false);
        when(repository.findById(1L)).thenReturn(Optional.of(msg));

        assertThatThrownBy(() -> service.markRead("PATIENT", 1L, 1L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("无权操作该通知");
    }

    @Test
    void markReadNonExistentThrows404() {
        when(repository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markRead("PATIENT", 1L, 999L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("通知不存在");
    }

    @Test
    void ackDelegatesToDeliveryService() {
        when(deliveryService.ack("PATIENT", 1L, 1L)).thenReturn(mock(NotificationMessage.class));

        service.ack("PATIENT", 1L, 1L);

        verify(deliveryService).ack("PATIENT", 1L, 1L);
    }

    @Test
    void unreadCountReturnsCount() {
        when(repository.countByReceiverTypeAndReceiverIdAndStatus("PATIENT", 1L, "UNREAD")).thenReturn(3L);

        assertThat(service.unreadCount("PATIENT", 1L)).isEqualTo(3L);
    }

    @Test
    void unreadCountZeroWhenNoUnread() {
        when(repository.countByReceiverTypeAndReceiverIdAndStatus("PATIENT", 1L, "UNREAD")).thenReturn(0L);

        assertThat(service.unreadCount("PATIENT", 1L)).isZero();
    }
}
