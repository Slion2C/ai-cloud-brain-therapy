package com.cloudbrain.notification.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.notification.template.domain.NotificationTemplate;
import com.cloudbrain.notification.template.dto.NotificationTemplateDtos.RenderedNotification;
import com.cloudbrain.notification.template.dto.NotificationTemplateDtos.TemplateSaveRequest;
import com.cloudbrain.notification.template.repository.NotificationTemplateRepository;
import com.cloudbrain.notification.template.service.NotificationTemplateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationTemplateServiceTest {

    @Mock
    private NotificationTemplateRepository repository;

    private NotificationTemplateService service;

    @BeforeEach
    void setUp() {
        service = new NotificationTemplateService(repository);
    }

    @Test
    void listWithNullKeywordReturnsAll() {
        when(repository.findAll(Sort.by(Sort.Direction.ASC, "id")))
                .thenReturn(List.of(new NotificationTemplate("TYPE", "PATIENT", "scene", "title", "content", null)));

        var result = service.list(null);
        assertThat(result).hasSize(1);
    }

    @Test
    void listWithKeywordFiltersByTypeOrScene() {
        when(repository.findByMessageTypeContainingIgnoreCaseOrSceneNameContainingIgnoreCaseOrderByIdAsc("test", "test"))
                .thenReturn(List.of());

        var result = service.list("test");
        assertThat(result).isEmpty();
    }

    @Test
    void getExistingIdReturnsTemplate() {
        var template = new NotificationTemplate("TYPE", "PATIENT", "scene", "title", "content", null);
        when(repository.findById(1L)).thenReturn(Optional.of(template));

        assertThat(service.get(1L)).isEqualTo(template);
    }

    @Test
    void getNonExistingIdThrows404() {
        when(repository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(999L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("notification template not found");
    }

    @Test
    void getNullIdThrows400() {
        assertThatThrownBy(() -> service.get(null))
                .isInstanceOf(BusinessException.class)
                .hasMessage("notification template id is required");
    }

    @Test
    void saveNewTemplatePersistsAndReturns() {
        var request = new TemplateSaveRequest(null, "MSG_TYPE", "PATIENT", "scene",
                "Title ${title}", "Content ${content}", null, true, true, null);
        when(repository.findByMessageTypeAndReceiverType("MSG_TYPE", "PATIENT")).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.save(request, "admin");

        assertThat(result.getMessageType()).isEqualTo("MSG_TYPE");
        assertThat(result.getReceiverType()).isEqualTo("PATIENT");
        verify(repository).save(any());
    }

    @Test
    void saveDuplicateMessageTypeThrows() {
        var existing = new NotificationTemplate("MSG_TYPE", "PATIENT", "scene", "title", "content", null);
        var request = new TemplateSaveRequest(null, "MSG_TYPE", "PATIENT", "scene",
                "Title", "Content", null, true, true, null);
        when(repository.findByMessageTypeAndReceiverType("MSG_TYPE", "PATIENT")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.save(request, "admin"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("template already exists for messageType and receiverType");
    }

    @Test
    void saveNullRequestThrows() {
        assertThatThrownBy(() -> service.save(null, "admin"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("notification template request is required");
    }

    @Test
    void renderWithMatchingEnabledTemplateInterpolates() {
        var template = mock(NotificationTemplate.class);
        when(template.getTemplateEnabled()).thenReturn(true);
        when(template.getTitleTemplate()).thenReturn("您好 ${title}");
        when(template.getContentTemplate()).thenReturn("内容: ${content}");
        when(repository.findByMessageTypeAndReceiverType("TYPE", "PATIENT")).thenReturn(Optional.of(template));

        RenderedNotification result = service.render("PATIENT", 1L, "TYPE", "通知标题", "通知内容");

        assertThat(result.title()).isEqualTo("您好 通知标题");
        assertThat(result.content()).isEqualTo("内容: 通知内容");
    }

    @Test
    void renderWithDisabledTemplateReturnsFallback() {
        var template = mock(NotificationTemplate.class);
        when(template.getTemplateEnabled()).thenReturn(false);
        when(repository.findByMessageTypeAndReceiverType("TYPE", "PATIENT")).thenReturn(Optional.of(template));

        RenderedNotification result = service.render("PATIENT", 1L, "TYPE", "fallbackTitle", "fallbackContent");

        assertThat(result.title()).isEqualTo("fallbackTitle");
        assertThat(result.content()).isEqualTo("fallbackContent");
    }

    @Test
    void renderWithoutTemplateReturnsFallback() {
        when(repository.findByMessageTypeAndReceiverType("TYPE", "PATIENT")).thenReturn(Optional.empty());

        RenderedNotification result = service.render("PATIENT", 1L, "TYPE", "fbTitle", "fbContent");

        assertThat(result.title()).isEqualTo("fbTitle");
        assertThat(result.content()).isEqualTo("fbContent");
    }

    @Test
    void renderWithUnknownPlaceholderReplacesWithEmpty() {
        var template = mock(NotificationTemplate.class);
        when(template.getTemplateEnabled()).thenReturn(true);
        when(template.getTitleTemplate()).thenReturn("${unknown}");
        when(template.getContentTemplate()).thenReturn("content");
        when(repository.findByMessageTypeAndReceiverType("TYPE", "PATIENT")).thenReturn(Optional.of(template));

        RenderedNotification result = service.render("PATIENT", 1L, "TYPE", "title", "content");

        assertThat(result.title()).isEmpty();
    }

    @Test
    void websocketEnabledReturnsTemplateValue() {
        var template = mock(NotificationTemplate.class);
        when(template.getWebsocketEnabled()).thenReturn(false);
        when(repository.findByMessageTypeAndReceiverType("TYPE", "PATIENT")).thenReturn(Optional.of(template));

        assertThat(service.websocketEnabled("PATIENT", "TYPE")).isFalse();
    }

    @Test
    void websocketEnabledDefaultsToTrue() {
        when(repository.findByMessageTypeAndReceiverType("TYPE", "PATIENT")).thenReturn(Optional.empty());

        assertThat(service.websocketEnabled("PATIENT", "TYPE")).isTrue();
    }

    @Test
    void updateStatusUpdatesAndSaves() {
        var template = mock(NotificationTemplate.class);
        when(repository.findById(1L)).thenReturn(Optional.of(template));
        when(repository.save(template)).thenReturn(template);

        service.updateStatus(1L, false, true, true, "admin");

        verify(template).updateStatus(false, true, true, "admin");
        verify(repository).save(template);
    }
}
