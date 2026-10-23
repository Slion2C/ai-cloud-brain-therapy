package com.cloudbrain.labworkflow;

import com.cloudbrain.attachment.service.AttachmentStorageService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.*;
import com.cloudbrain.common.lab.LabContracts.*;
import com.cloudbrain.config.StorageProperties;
import com.cloudbrain.doctor.domain.*;
import com.cloudbrain.examai.ExamMediaService;
import com.cloudbrain.laborder.domain.*;
import com.cloudbrain.laborder.repository.LabOrderRepository;
import com.cloudbrain.labresult.domain.LabResult;
import com.cloudbrain.labresult.repository.LabResultRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.transaction.*;
import org.springframework.transaction.support.SimpleTransactionStatus;
import java.util.*;
import java.time.LocalDateTime;
import static com.cloudbrain.labworkflow.LabWorkflowContracts.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class LabWorkflowServiceTest {
    final LabOrderRepository orders=mock(LabOrderRepository.class);
    final LabResultRepository results=mock(LabResultRepository.class);
    final LabWorkspaceRepository workspaces=mock(LabWorkspaceRepository.class);
    final LabAttachmentRepository attachments=mock(LabAttachmentRepository.class);
    final LabTaskRepository tasks=mock(LabTaskRepository.class);
    final AiInternalClient ai=mock(AiInternalClient.class);
    final ExamMediaService media=mock(ExamMediaService.class);
    final PlatformTransactionManager tm=mock(PlatformTransactionManager.class);
    final ObjectMapper json=new ObjectMapper().findAndRegisterModules();
    final LabImportRepository imports=mock(LabImportRepository.class);
    final LabCriticalValues critical=mock(LabCriticalValues.class);
    final NotificationInternalClient notifications=mock(NotificationInternalClient.class);
    final LabWorkflowService service=new LabWorkflowService(orders,results,workspaces,attachments,tasks,mock(LabPatientRepository.class),mock(AttachmentStorageService.class),new StorageProperties(),media,ai,notifications,json,tm,imports,critical);
    final DoctorAccount doctor=mock(DoctorAccount.class);
    final LabOrder order=mock(LabOrder.class,RETURNS_DEEP_STUBS);
    final Data data=new Data(new Sampling(null,"","blood","UNKNOWN","",true),List.of(new Metric("r","WBC","WBC","NUMERIC","5","10^9/L","","","","","DOCTOR",List.of(),true,"")),"","manual summary","manual interpretation");
    LabWorkspace workspace;
    @BeforeEach void init() throws Exception {
        when(tm.getTransaction(any(TransactionDefinition.class))).thenReturn(new SimpleTransactionStatus());
        when(doctor.getRoleId()).thenReturn("lab");when(doctor.getEnabled()).thenReturn(true);when(doctor.getId()).thenReturn(8L);
        when(order.getId()).thenReturn(1L);when(order.getStatus()).thenReturn("PROCESSING");when(order.getPatient().getId()).thenReturn(10L);when(order.getLabItem().getId()).thenReturn(20L);when(order.getLabItem().getLabProfileCode()).thenReturn("CBC");
        when(orders.lock(1L)).thenReturn(Optional.of(order));when(orders.findWithDetailById(1L)).thenReturn(Optional.of(order));
        workspace=new LabWorkspace(1L,json.writeValueAsString(data));workspace.revision=4;workspace.confirmed=true;
        when(workspaces.findById(1L)).thenReturn(Optional.of(workspace));when(results.saveAndFlush(any())).thenAnswer(i->i.getArgument(0));
    }
    @AfterEach void stop(){service.stop();}
    @Test void oldImageWarningsDoNotBlockManualOrStructuredDataConfirmation()throws Exception{
        LabTask old=new LabTask();old.kind="ANALYSIS";old.status="STALE";old.resultJson=json.writeValueAsString(new Analysis(List.of(),List.of("old image identity mismatch"),"","",""));
        when(tasks.findTop30ByOrderIdOrderByIdDesc(1L)).thenReturn(List.of(old));
        assertThat(service.confirmData(doctor,1L,new Version(4)).confirmed()).isTrue();
    }
    @Test void forgedImportSourceRejectedBeforeSavingOrCallingAi(){
        Metric m=new Metric("lis-7-2","WBC","WBC","NUMERIC","5","","","","","","LIS_IMPORT",List.of("lis:7:2"),false,"");
        LabImportBatch foreign=new LabImportBatch();foreign.orderId=99L;foreign.patientId=10L;foreign.status="IMPORTED";when(imports.findById(7L)).thenReturn(Optional.of(foreign));
        assertThatThrownBy(()->service.save(doctor,1L,new Save(4,new Data(data.sampling(),List.of(m),"","",""))))
            .isInstanceOf(BusinessException.class).hasMessageContaining("当前患者订单");verify(workspaces,never()).save(any());verifyNoInteractions(ai);
    }
    @Test void importedCorrectionsKeepOriginalSourceAndInvalidateOldDraft()throws Exception{
        LabImportBatch b=new LabImportBatch();b.orderId=1L;b.patientId=10L;b.status="IMPORTED";
        b.parsedJson=json.writeValueAsString(new LabImportContracts.Parsed(Map.of(),List.of(new LabImportContracts.Row(2,Map.of("rawValue","5"),"WBC",List.of())),List.of()));when(imports.findById(7L)).thenReturn(Optional.of(b));
        Metric m=new Metric("lis-7-2","WBC","WBC","NUMERIC","5","","","","","","LIS_IMPORT",List.of("lis:7:2"),true,"");
        workspace.dataJson=json.writeValueAsString(new Data(data.sampling(),List.of(m),"","manual summary","manual interpretation"));
        Metric corrected=new Metric(m.id(),m.code(),m.name(),m.valueType(),"5.2",m.unit(),m.referenceText(),m.lower(),m.upper(),m.reportedFlag(),m.origin(),m.refs(),false,"");
        LabTask task=new LabTask();task.status="APPLIED";when(tasks.involving(1L)).thenReturn(List.of(task));
        service.save(doctor,1L,new Save(4,new Data(data.sampling(),List.of(corrected),"","manual summary","manual interpretation")));
        assertThat(workspace.confirmed).isFalse();assertThat(task.status).isEqualTo("STALE");assertThat(workspace.confirmationHistory).contains("EDIT_DATA","5.2","lis:7:2");verifyNoInteractions(ai);
    }
    @Test void pollingReadsTaskVersionOnlyAfterAcquiringOrderLock(){
        var route=mock(LabTaskRepository.Coordinates.class);when(route.getOrderId()).thenReturn(1L);when(route.getPreviousOrderId()).thenReturn(null);
        when(tasks.coordinates(7L)).thenReturn(Optional.of(route));
        LabTask latest=new LabTask();latest.id=7L;latest.orderId=1L;latest.status="FAILED";latest.revision=3;
        latest.inputJson="{\"kind\":\"REPORT\",\"version\":4}";
        when(tasks.lock(7L)).thenReturn(Optional.of(latest));
        assertThat(service.task(doctor,7L).version()).isEqualTo(3);
        var sequence=inOrder(tasks,orders);sequence.verify(tasks).coordinates(7L);sequence.verify(orders).lock(1L);sequence.verify(tasks).lock(7L);
        verify(tasks,never()).findById(anyLong());
    }
    @Test void manualSubmissionNeverCallsAiAndStoresImmutableSnapshot(){
        var response=service.complete(doctor,1L,new Complete(4,null,null,null,null));
        assertThat(response.aiInterpretation()).isEmpty();verifyNoInteractions(ai);
        var capture=org.mockito.ArgumentCaptor.forClass(LabResult.class);verify(results).saveAndFlush(capture.capture());
        assertThat(capture.getValue().getSnapshotJson()).contains("manual summary","WBC");verify(order).complete();
    }
    @Test void criticalValueIsMarkedRecordedAndSentToTheOrderingDoctor(){
        // WBC 5 hits this test-only rule (≥5); real thresholds come from the lab department.
        when(critical.rules()).thenReturn(List.of(new LabCriticalValues.Rule(1,null,"WBC",null,"10^9/L",null,new java.math.BigDecimal("5"),null,null,null)));
        when(order.getDoctor().getId()).thenReturn(3L);when(order.getPatient().getName()).thenReturn("患者甲");when(order.getLabItem().getName()).thenReturn("血常规");
        when(critical.doctorAccounts(3L)).thenReturn(List.of(31L,32L));
        var response=service.complete(doctor,1L,new Complete(4,null,null,null,null));
        assertThat(response.criticalFlag()).isTrue();
        assertThat(response.abnormalFlags()).contains("危急值：WBC 5 10^9/L（≥5）");
        verify(critical).record(any(),eq(1L),eq(10L),eq(3L),eq(8L),argThat(h->h.size()==1&&"HIGH".equals(h.get(0).direction())));
        var notices=org.mockito.ArgumentCaptor.forClass(NotificationInternalClient.CreateNotificationRequest.class);
        verify(notifications,atLeast(3)).create(notices.capture());
        assertThat(notices.getAllValues()).filteredOn(n->"LAB_CRITICAL_VALUE".equals(n.messageType()))
                .extracting(NotificationInternalClient.CreateNotificationRequest::receiverType,NotificationInternalClient.CreateNotificationRequest::receiverId)
                .containsExactly(tuple("DOCTOR",31L),tuple("DOCTOR",32L));
        verify(critical).markNotified(any());
    }
    @Test void noRuleMeansNoCriticalValue(){
        when(critical.rules()).thenReturn(List.of());
        var response=service.complete(doctor,1L,new Complete(4,null,null,null,null));
        assertThat(response.criticalFlag()).isFalse();
        verify(critical).record(any(),any(),any(),any(),any(),eq(List.of()));
        verify(critical,never()).doctorAccounts(any());
    }
    @Test void unconfirmedAndStaleVersionsCannotComplete(){
        workspace.confirmed=false;
        assertThatThrownBy(()->service.complete(doctor,1L,new Complete(4,null,null,null,null))).isInstanceOf(BusinessException.class);
        workspace.confirmed=true;
        assertThatThrownBy(()->service.complete(doctor,1L,new Complete(3,null,null,null,null))).isInstanceOf(BusinessException.class);
        verifyNoInteractions(ai,results);
    }
    @Test void changesInvalidateConfirmationAndExistingTask(){
        LabTask task=new LabTask();task.status="APPLIED";when(tasks.involving(1L)).thenReturn(List.of(task));
        var next=new Data(data.sampling(),data.metrics(),"new source verification",data.summary(),data.interpretation());
        service.save(doctor,1L,new Save(4,next));assertThat(workspace.confirmed).isFalse();assertThat(task.status).isEqualTo("STALE");
    }
    @Test void editingOnlyReportPreservesDataConfirmation(){
        var next=new Data(data.sampling(),data.metrics(),data.verificationNote(),"edited report",data.interpretation());
        service.save(doctor,1L,new Save(4,next));assertThat(workspace.confirmed).isTrue();verify(tasks,never()).involving(anyLong());
    }
    @Test void unconfiguredLabItemStillAllowsManualDraftSave(){
        when(order.getLabItem().getLabProfileCode()).thenReturn(null);
        Metric manual=new Metric("manual","","手工结果","QUALITATIVE","阳性","","","","","","DOCTOR",List.of(),true,"");
        var saved=service.save(doctor,1L,new Save(4,new Data(data.sampling(),List.of(manual),"","手工摘要","手工解读")));
        assertThat(saved.data().metrics()).containsExactly(manual);assertThat(workspace.dataJson).contains("手工结果");
    }
    @Test void manualComparisonMatchesSameItemAndReviewedMetricWithoutCallingAi()throws Exception{
        when(order.getLabItem().getLabProfileCode()).thenReturn(null);
        LabOrder before=mock(LabOrder.class,RETURNS_DEEP_STUBS);
        when(before.getId()).thenReturn(2L);when(before.getStatus()).thenReturn("COMPLETED");when(before.getPatient().getId()).thenReturn(10L);when(before.getLabItem().getId()).thenReturn(20L);
        when(orders.findWithDetailById(2L)).thenReturn(Optional.of(before));
        Sampling first=new Sampling(LocalDateTime.of(2026,9,1,9,0),"device","blood","UNKNOWN","method",true);
        Sampling second=new Sampling(LocalDateTime.of(2026,9,2,9,0),"device","blood","UNKNOWN","method",true);
        Metric previous=new Metric("p",""," CRP ","NUMERIC","5.10","mg/L","","","","","DOCTOR",List.of(),true,"");
        Metric current=new Metric("c","","crp","NUMERIC","5.13","mg/L","","","","","DOCTOR",List.of(),true,"");
        var oldData=new Data(first,List.of(previous),"","previous","report");
        var newData=new Data(second,List.of(current),"","current","report");
        workspace.dataJson=json.writeValueAsString(newData);
        LabResult archived=mock(LabResult.class);when(archived.getSnapshotJson()).thenReturn(json.writeValueAsString(oldData));
        when(results.findByLabOrderId(2L)).thenReturn(Optional.of(archived));
        when(orders.lock(2L)).thenReturn(Optional.of(before));
        var difference=service.compareConditions(doctor,2L,1L).differences().get(0);
        assertThat(difference.delta()).isEqualTo("0.03");assertThat(difference.status()).isEqualTo("COMPARABLE");verifyNoInteractions(ai);
        var request=new Start("COMPARISON",4,List.of(),2L,List.of("CRP"),true);
        assertThatThrownBy(()->service.startTask(doctor,1L,request)).isInstanceOf(BusinessException.class).hasMessageContaining("人工前后对比");verifyNoInteractions(ai);
        when(before.getPatient().getId()).thenReturn(11L);
        assertThatThrownBy(()->service.compareConditions(doctor,2L,1L)).isInstanceOf(BusinessException.class).hasMessageContaining("同一患者");
        when(before.getPatient().getId()).thenReturn(10L);when(before.getLabItem().getId()).thenReturn(21L);
        assertThatThrownBy(()->service.compareConditions(doctor,2L,1L)).isInstanceOf(BusinessException.class).hasMessageContaining("同一检验项目");
        when(before.getLabItem().getId()).thenReturn(20L);when(before.getStatus()).thenReturn("PROCESSING");
        assertThatThrownBy(()->service.compareConditions(doctor,2L,1L)).isInstanceOf(BusinessException.class).hasMessageContaining("前次需已归档");
    }
    @Test void foreignAttachmentRejectedBeforeReadingStorage(){
        LabAttachment a=new LabAttachment();a.orderId=2L;a.patientId=11L;a.status="READY";when(attachments.findById(7L)).thenReturn(Optional.of(a));
        assertThatThrownBy(()->service.preview(doctor,1L,7L,1)).isInstanceOf(BusinessException.class);verifyNoInteractions(media);
    }
    @Test void otherRolesCannotReadLabWorkspaces(){
        when(doctor.getRoleId()).thenReturn("exam");assertThatThrownBy(()->service.detail(doctor,1L)).isInstanceOf(BusinessException.class);verifyNoInteractions(orders);
    }
    @Test void restartFailsPendingTasksWithoutGeneratingFakeResults(){
        LabTask t=new LabTask();when(tasks.findByStatusIn(anyList())).thenReturn(List.of(t));service.recover();
        assertThat(t.status).isEqualTo("FAILED");assertThat(t.resultJson).isNull();verifyNoInteractions(ai);
    }
}
