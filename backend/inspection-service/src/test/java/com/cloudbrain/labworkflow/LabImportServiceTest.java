package com.cloudbrain.labworkflow;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.lab.*;
import com.cloudbrain.common.lab.LabContracts.*;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.laborder.domain.LabOrder;
import com.cloudbrain.laborder.repository.LabOrderRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import java.util.*;
import static com.cloudbrain.labworkflow.LabImportContracts.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
class LabImportServiceTest {
    final LabImportRepository repo=mock(LabImportRepository.class);
    final LabOrderRepository orders=mock(LabOrderRepository.class);
    final LabWorkflowService workflow=mock(LabWorkflowService.class);
    final LabImportService service=new LabImportService(repo,orders,new LabImportParser(),workflow,new ObjectMapper().findAndRegisterModules());
    final DoctorAccount doctor=mock(DoctorAccount.class);final LabOrder order=mock(LabOrder.class,RETURNS_DEEP_STUBS);
    final Data data=new Data(new Sampling(null,"","blood","UNKNOWN","",true),List.of(new Metric("manual","WBC","WBC","NUMERIC","4","","","","","","DOCTOR",List.of(),true,"")),"","physician summary","physician interpretation");
    final LabWorkflowContracts.Workspace workspace=new LabWorkflowContracts.Workspace(4,true,data);
    LabImportBatch stored;
    @BeforeEach void setup(){when(doctor.getRoleId()).thenReturn("lab");when(doctor.getEnabled()).thenReturn(true);when(doctor.getId()).thenReturn(8L);when(order.getStatus()).thenReturn("PROCESSING");when(order.getOrderNo()).thenReturn("LAB1");when(order.getPatient().getId()).thenReturn(2L);when(order.getLabItem().getLabProfileCode()).thenReturn("CBC");when(orders.lock(1L)).thenReturn(Optional.of(order));when(orders.findWithDetailById(1L)).thenReturn(Optional.of(order));when(repo.saveAndFlush(any())).thenAnswer(i->{stored=i.getArgument(0);stored.id=7L;when(repo.findById(7L)).thenReturn(Optional.of(stored));return stored;});when(workflow.detail(doctor,1L)).thenReturn(new LabWorkflowContracts.Detail(null,"CBC",workspace,List.of(),null,null,null));when(workflow.save(eq(doctor),eq(1L),any())).thenAnswer(i->{LabWorkflowContracts.Save r=i.getArgument(2);return new LabWorkflowContracts.Workspace(5,false,r.data());});}
    View preview()throws Exception{return service.preview(doctor,1L,"r.csv",LabImportParserTest.csv(List.of(LabImportParserTest.row(LabProfile.CBC))));}
    Confirm confirm(boolean replace){return new Confirm(4,replace,List.of(new Mapping(2,"WBC")));}
    @Test void importRequiresReplacementAndPreservesReportWithUnreviewedSourceMetrics()throws Exception{
        preview();assertThatThrownBy(()->service.confirm(doctor,1L,7L,confirm(false))).isInstanceOf(BusinessException.class).hasMessageContaining("替换");
        var applied=service.confirm(doctor,1L,7L,confirm(true));assertThat(applied.workspace().confirmed()).isFalse();assertThat(applied.workspace().data().summary()).isEqualTo(data.summary());var m=applied.workspace().data().metrics().get(0);assertThat(m.rawValue()).isEqualTo("<0.010");assertThat(m.origin()).isEqualTo("LIS_IMPORT");assertThat(m.refs()).containsExactly("lis:7:2");assertThat(m.reviewed()).isFalse();assertThat(stored.auditJson).contains("replacedData","physician summary");
    }
    @Test void duplicatesAreIdempotentAndSameVersionConflictCannotOverwrite()throws Exception{
        preview();service.confirm(doctor,1L,7L,confirm(true));when(repo.findByAcceptedKey(anyString())).thenReturn(Optional.of(stored));clearInvocations(workflow);
        assertThat(service.confirm(doctor,1L,7L,confirm(true)).duplicate()).isTrue();verify(workflow,never()).save(any(),any(),any());
        var conflict=new LabImportBatch();conflict.id=9L;conflict.orderId=1L;conflict.patientId=2L;conflict.contentHash="different";when(repo.findByAcceptedKey(anyString())).thenReturn(Optional.of(conflict));assertThatThrownBy(()->service.confirm(doctor,1L,7L,confirm(true))).isInstanceOf(BusinessException.class).hasMessageContaining("内容不同");
    }
    @Test void invalidVersionForeignSourceAndCompletedOrderAreRejected()throws Exception{
        preview();assertThatThrownBy(()->service.confirm(doctor,1L,7L,new Confirm(3,true,List.of(new Mapping(2,"WBC"))))).isInstanceOf(BusinessException.class).hasMessageContaining("版本");
        stored.orderId=3L;assertThatThrownBy(()->service.get(doctor,1L,7L)).isInstanceOf(BusinessException.class);stored.orderId=1L;
        when(order.getStatus()).thenReturn("COMPLETED");assertThatThrownBy(()->service.confirm(doctor,1L,7L,confirm(true))).isInstanceOf(BusinessException.class).hasMessageContaining("归档");verify(workflow,never()).save(any(),any(),any());
    }
    @Test void invalidSourceStatusCannotBeBypassedAtConfirmation()throws Exception{var r=LabImportParserTest.row(LabProfile.CBC);r.put("reviewStatus","DRAFT");var v=service.preview(doctor,1L,"r.csv",LabImportParserTest.csv(List.of(r)));assertThat(v.status()).isEqualTo("INVALID");assertThatThrownBy(()->service.confirm(doctor,1L,7L,confirm(true))).isInstanceOf(BusinessException.class);verify(workflow,never()).save(any(),any(),any());}
}
