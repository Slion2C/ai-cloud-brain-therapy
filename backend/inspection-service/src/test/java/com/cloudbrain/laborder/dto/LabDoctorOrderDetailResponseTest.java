package com.cloudbrain.laborder.dto;

import com.cloudbrain.laborder.domain.LabOrder;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class LabDoctorOrderDetailResponseTest {
    @Test
    void legacyOrderWithoutRegistrationStillProducesWorkbenchRow() {
        LabOrder order = mock(LabOrder.class, RETURNS_DEEP_STUBS);
        when(order.getId()).thenReturn(11L);
        when(order.getRegistration()).thenReturn(null);
        when(order.getDepartment()).thenReturn(null);
        when(order.getPatient().getId()).thenReturn(2L);
        when(order.getPatient().getName()).thenReturn("患者");
        when(order.getLabItem().getId()).thenReturn(3L);
        when(order.getLabItem().getName()).thenReturn("血常规");

        var response = LabDoctorOrderDetailResponse.of(order);

        assertThat(response.orderId()).isEqualTo(11L);
        assertThat(response.registrationId()).isNull();
        assertThat(response.registrationNo()).isEmpty();
        assertThat(response.departmentName()).isEmpty();
    }
}
