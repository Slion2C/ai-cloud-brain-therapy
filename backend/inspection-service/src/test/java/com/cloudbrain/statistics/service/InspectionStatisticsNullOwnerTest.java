package com.cloudbrain.statistics.service;
import com.cloudbrain.examorder.repository.ExamOrderRepository;
import com.cloudbrain.examresult.repository.ExamResultRepository;
import com.cloudbrain.laborder.domain.LabOrder;
import com.cloudbrain.laborder.repository.LabOrderRepository;
import com.cloudbrain.labresult.repository.LabResultRepository;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;

class InspectionStatisticsNullOwnerTest {
    @Test void labOrdersWithoutAssignedDoctorAreIncludedInHospitalTotals() {
        var exams=mock(ExamOrderRepository.class);var labs=mock(LabOrderRepository.class);
        var service=new InspectionStatisticsService(exams,labs,mock(ExamResultRepository.class),mock(LabResultRepository.class));
        var order=mock(LabOrder.class);
        when(order.getCreatedAt()).thenReturn(LocalDateTime.now());when(labs.findAll()).thenReturn(List.of(order));
        assertThat(service.overview(LocalDate.now(),LocalDate.now(),null,null).labOrderCount()).isEqualTo(1);
        assertThat(service.overview(LocalDate.now(),LocalDate.now(),null,1L).labOrderCount()).isZero();
        assertThat(service.overview(LocalDate.now(),LocalDate.now(),1L,null).labOrderCount()).isZero();
        assertThat(service.inspection(LocalDate.now(),LocalDate.now(),null,null).labOrderCount()).isEqualTo(1);
    }
}
