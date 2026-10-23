package com.cloudbrain.triage.service;

import com.cloudbrain.common.triage.TriageContracts.Ref;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.triage.domain.TriageResult;
import com.cloudbrain.triage.repository.TriageResultRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.*;

class TriageHandoffServiceTest {
    private final TriageResultRepository results = mock(TriageResultRepository.class);
    private final TriageHandoffService service = new TriageHandoffService(results);

    /** Patient.getId() is final (not mockable), so build a real patient and set its id by reflection. */
    private static Patient patient(long id) {
        Patient p = new Patient("u" + id, "x", "姓名" + id, "13800000000");
        ReflectionTestUtils.setField(p, "id", id);
        return p;
    }

    private static TriageResult result(long id, long patientId, String reason, boolean model, Department department) {
        TriageResult t = new TriageResult(null, patient(patientId), "咳嗽", "3天", 30, "男", null, null, null,
                false, null, department, "中风险", reason, "[]", !model, model, false);
        ReflectionTestUtils.setField(t, "id", id);
        ReflectionTestUtils.setField(t, "status", "CONFIRMED");
        return t;
    }

    @Test
    void returnsOnlyResultsThatBelongToTheClaimedPatient() {
        // id 1 really belongs to patient 10; id 2 belongs to 99 but the caller claims 10 (a forged reference).
        when(results.findAllById(anyIterable())).thenReturn(List.of(
                result(1, 10, "咳嗽三天", true, null), result(2, 99, "头痛", true, null)));
        var out = service.handoffs(List.of(new Ref(1L, 10L), new Ref(2L, 10L)));
        assertThat(out).extracting(h -> h.triageId()).containsExactly(1L);
    }

    @Test
    void flagsTheCodeSideRedFlagPath() {
        when(results.findAllById(anyIterable())).thenReturn(List.of(
                result(5, 7, TriageHandoffService.RED_FLAG_PREFIX + "：剧烈胸痛。可能是急性心梗。", false, null)));
        var h = service.handoffs(List.of(new Ref(5L, 7L))).get(0);
        assertThat(h.redFlag()).isTrue();
        assertThat(h.modelUsed()).isFalse();
    }

    @Test
    void emptyOrNullRequestReturnsEmpty() {
        assertThat(service.handoffs(null)).isEmpty();
        assertThat(service.handoffs(List.of())).isEmpty();
        verifyNoInteractions(results);
    }

    @Test
    void departmentNameIsCarriedWhenPresent() {
        Department d = new Department("消化内科", "");
        when(results.findAllById(anyIterable())).thenReturn(List.of(result(3, 4, "腹痛", true, d)));
        assertThat(service.handoffs(List.of(new Ref(3L, 4L))).get(0).recommendedDepartment()).isEqualTo("消化内科");
    }
}
