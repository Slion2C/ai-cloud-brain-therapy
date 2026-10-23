package com.cloudbrain.patient.service;

import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import com.cloudbrain.patient.domain.Patient;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class CurrentPatientServiceTest {
    private final JwtTokenService tokens = mock(JwtTokenService.class);
    private final AuthInternalClient auth = mock(AuthInternalClient.class);
    private final EntityManager entities = mock(EntityManager.class);
    private final CurrentPatientService service = new CurrentPatientService(tokens, auth, entities);

    @BeforeEach
    void authenticatedToken() {
        when(tokens.parsePatientToken("valid-token")).thenReturn(new JwtTokenService.PatientToken(7L, "patient"));
    }

    private AuthInternalClient.PatientSummary summary(boolean enabled, boolean completed) {
        return new AuthInternalClient.PatientSummary(7L, "patient", "", null, null,
                "13800138000", null, null, null, enabled, completed);
    }

    @Test
    void signedTokenDoesNotGrantClinicalAccessBeforeProfileAndConsentCompletion() {
        when(auth.patient(7L)).thenReturn(summary(true, false));
        assertThatThrownBy(() -> service.requirePatient("Bearer valid-token"))
                .isInstanceOfSatisfying(BusinessException.class, ex -> {
                    assertThat(ex.getCode()).isEqualTo(409);
                    assertThat(ex.getMessage()).isEqualTo("请先完善患者信息后再进行就诊操作");
                });
        verifyNoInteractions(entities);
    }

    @Test
    void disabledAccountCannotUseCompletedProfileToBypassAuthorization() {
        when(auth.patient(7L)).thenReturn(summary(false, true));
        assertThatThrownBy(() -> service.requirePatient("Bearer valid-token"))
                .isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getCode()).isEqualTo(403));
        verifyNoInteractions(entities);
    }

    @Test
    void completedEnabledPatientCanResumeClinicalAccess() {
        when(auth.patient(7L)).thenReturn(summary(true, true));
        Patient patient = mock(Patient.class);
        when(patient.getEnabled()).thenReturn(true);
        when(entities.find(Patient.class, 7L)).thenReturn(patient);
        when(entities.getReference(Patient.class, 7L)).thenReturn(patient);
        assertThat(service.requirePatient("Bearer valid-token")).isSameAs(patient);
    }
}
