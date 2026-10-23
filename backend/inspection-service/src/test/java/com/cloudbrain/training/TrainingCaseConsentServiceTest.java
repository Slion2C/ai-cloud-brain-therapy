package com.cloudbrain.training;

import com.cloudbrain.attachment.service.AttachmentStorageService;
import com.cloudbrain.common.internal.client.NotificationInternalClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TrainingCaseConsentServiceTest {
    private final TrainingCaseRepository cases = mock(TrainingCaseRepository.class);
    private final TrainingCaseConsentRepository consents = mock(TrainingCaseConsentRepository.class);
    private final TrainingCaseStageRepository stages = mock(TrainingCaseStageRepository.class);
    private final NotificationInternalClient notifications = mock(NotificationInternalClient.class);
    private final AttachmentStorageService storage = mock(AttachmentStorageService.class);
    private final TrainingAttemptRepository attempts = mock(TrainingAttemptRepository.class);
    private final TrainingAiNoteRepository notes = mock(TrainingAiNoteRepository.class);
    private final TrainingAiReportRepository reports = mock(TrainingAiReportRepository.class);
    private final PlatformTransactionManager tm = mock(PlatformTransactionManager.class);
    private final TrainingCaseConsentService service = new TrainingCaseConsentService(cases, consents, stages,
            notifications, storage, new ObjectMapper(), attempts, notes, reports, tm);

    @Test
    void withdrawalRetiresCaseAndPurgesStudentMaterial() {
        when(tm.getTransaction(any(TransactionDefinition.class))).thenReturn(new SimpleTransactionStatus());
        TrainingCase c = new TrainingCase("TC-REAL-1", "授权病例", "CHEST_CT", "ABNORMAL", null,
                null, null, 1, "[{\"ref\":\"m1:1\"}]", "[]", "{}", "[]",
                "患者授权脱敏教学", null, 0, 9L);
        ReflectionTestUtils.setField(c, "id", 9L);
        c.provenanceType("AUTHORIZED_DEIDENTIFIED");
        c.consentTarget(77L, 8L, 10L, 11L);
        c.publish(9L);
        when(stages.findByCaseIdOrderByStageNoAsc(9L)).thenReturn(List.of());
        TrainingCaseConsentRequest request = new TrainingCaseConsentRequest(9L, c.getContentRevision(),
                service.contentHash(c), 77L, 8L, 10L, 11L,
                "[\"TEXT\",\"AI_PROCESSING\"]", TrainingCaseConsentRequest.TERMS_VERSION, 9L,
                LocalDateTime.now(), LocalDateTime.now().plusDays(7));
        ReflectionTestUtils.setField(request, "id", 12L);
        request.consent();

        when(cases.lock(9L)).thenReturn(Optional.of(c));
        when(cases.findById(9L)).thenReturn(Optional.of(c));
        when(consents.findByIdAndPatientId(12L, 77L)).thenReturn(Optional.of(request));
        when(consents.lockOwned(12L, 77L)).thenReturn(Optional.of(request));
        when(attempts.findByCaseId(9L)).thenReturn(List.of());

        var result = service.withdraw(77L, 12L);

        assertThat(result.status()).isEqualTo(TrainingCaseConsentRequest.WITHDRAWN);
        assertThat(c.getStatus()).isEqualTo("RETIRED");
        assertThat(c.getTitle()).isEqualTo("已撤回的教学案例");
        assertThat(c.getSourcesJson()).isEqualTo("[]");
        verify(notes).deleteByCaseId(9L);
        verify(cases).save(c);
    }

    @Test
    void studentVisibilityRequiresCurrentHashAndTextScope() {
        TrainingCase c = new TrainingCase("TC-REAL-2", "授权病例", "CHEST_CT", "ABNORMAL", null,
                null, null, 1, "[]", "[]", "{}", "[]", "已脱敏", null, 0, 9L);
        ReflectionTestUtils.setField(c, "id", 9L);
        c.provenanceType("AUTHORIZED_DEIDENTIFIED");
        TrainingCaseConsentRequest request = new TrainingCaseConsentRequest(9L, c.getContentRevision(),
                service.contentHash(c), 77L, null, null, null, "[\"TEXT\"]", TrainingCaseConsentRequest.TERMS_VERSION,
                9L, LocalDateTime.now(), LocalDateTime.now().plusDays(7));
        request.replaceScopes("[\"TEXT\"]");
        request.consent();
        when(consents.findExpired(any())).thenReturn(List.of());
        when(consents.findForCaseRevision(eq(9L), eq(1), eq(Set.of(TrainingCaseConsentRequest.CONSENTED))))
                .thenReturn(List.of(request));

        assertThat(service.studentVisible(c)).isTrue();
        c.contentChanged();
        assertThat(service.studentVisible(c)).isFalse();
    }

    @Test
    void capturedCaseIsVisibleWithoutPatientConsent() {
        TrainingCase c = new TrainingCase("REAL-5", "De-identified training case", "CHEST_CT", "ABNORMAL", null,
                null, null, 1, "[]", "[]", "{}", "[]", "Server de-identification", null, 0, 9L);
        ReflectionTestUtils.setField(c, "id", 72L);
        c.provenanceType("AUTHORIZED_DEIDENTIFIED");
        c.captured(5L, "{}");

        service.requirePublishable(c);
        assertThat(service.studentVisible(c)).isTrue();
        assertThat(service.grantedScopes(c)).containsExactlyInAnyOrder(
                TrainingCaseConsentService.TEXT,
                TrainingCaseConsentService.MEDIA,
                TrainingCaseConsentService.AI_PROCESSING);
        verifyNoInteractions(consents);
    }
}
