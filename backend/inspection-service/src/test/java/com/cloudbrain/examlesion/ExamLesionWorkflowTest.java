package com.cloudbrain.examlesion;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examai.ExamWorkflowService;
import com.cloudbrain.examorder.domain.ExamOrder;
import com.cloudbrain.examorder.domain.ExamItem;
import com.cloudbrain.examorder.repository.ExamOrderRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExamLesionWorkflowTest {
    ObjectMapper json=new ObjectMapper();
    LesionSessionRepository sessions=mock(LesionSessionRepository.class);
    ExamOrderRepository orders=mock(ExamOrderRepository.class);
    LesionGatewayClient gateway=mock(LesionGatewayClient.class);
    ExamWorkflowService reports=mock(ExamWorkflowService.class);
    ObjectProvider<ExamWorkflowService> provider=mock(ObjectProvider.class);
    PlatformTransactionManager tm=mock(PlatformTransactionManager.class);
    DoctorAccount doctor=mock(DoctorAccount.class);
    ExamOrder order=mock(ExamOrder.class);
    ExamLesionWorkflow service;
    LesionSession session;
    @BeforeEach void init(){
        when(tm.getTransaction(any(TransactionDefinition.class))).thenReturn(new SimpleTransactionStatus());when(provider.getObject()).thenReturn(reports);
        when(doctor.getRoleId()).thenReturn("exam");when(doctor.getEnabled()).thenReturn(true);when(doctor.getId()).thenReturn(9L);
        when(order.getStatus()).thenReturn("PROCESSING");ExamItem item=mock(ExamItem.class);when(item.getExamProfileCode()).thenReturn("CHEST_CT");when(order.getExamItem()).thenReturn(item);
        when(orders.lock(1L)).thenReturn(Optional.of(order));session=new LesionSession();session.orderId=1L;session.seriesId="s1";session.patientConfirmed=true;
        session.importJson="{\"batchId\":\"b1\",\"series\":[{\"id\":\"s1\",\"shape\":[20,30,40]}]}";
        when(sessions.findById(1L)).thenReturn(Optional.of(session));
        service=new ExamLesionWorkflow(sessions,orders,gateway,provider,json,tm);
    }
    @AfterEach void close(){service.stop();}
    @Test void changedBoxBecomesDoctorOriginAndCannotForgeDetectionConfidence()throws Exception{
        var old=json.readTree("[{\"lesionId\":\"L1\",\"box\":[1,1,1,3,3,3],\"origin\":\"DETECTOR\",\"confidence\":0.2}]");
        var input=json.readTree("[{\"lesionId\":\"L1\",\"box\":[1,1,1,4,3,3],\"origin\":\"DETECTOR\",\"confidence\":0.99,\"anatomy\":\"肺\",\"description\":\"疑似结节\"}]");
        var result=ExamLesionWorkflow.validateLesions(input,old,json.readTree("[20,30,40]"),json);
        assertThat(result.get(0).path("origin").asText()).isEqualTo("DOCTOR");assertThat(result.get(0).path("mask").isNull()).isTrue();
        ((com.fasterxml.jackson.databind.node.ArrayNode)input.get(0).path("box")).set(3,json.getNodeFactory().numberNode(3));
        result=ExamLesionWorkflow.validateLesions(input,old,json.readTree("[20,30,40]"),json);
        assertThat(result.get(0).path("confidence").asDouble()).isEqualTo(.2);
    }
    @Test void confirmationInvalidatesExistingReportAndAudits()throws Exception{
        session.analysisTaskId=7L;session.retrievalJson="{}";
        service.confirm(doctor,1L,new ExamLesionWorkflow.Review(0,json.readTree("[]")));
        verify(reports).invalidate(doctor,1L);assertThat(session.analysisTaskId).isNull();assertThat(session.retrievalJson).isNull();
        assertThat(session.revision).isEqualTo(1);assertThat(session.status).isEqualTo("CONFIRMED");assertThat(session.auditJson).contains("CONFIRM");
    }
    @Test void staleVersionAndArchivedOrdersRejectMutation()throws Exception{
        session.revision=2;
        assertThatThrownBy(()->service.confirm(doctor,1L,new ExamLesionWorkflow.Review(1,json.readTree("[]")))).hasMessageContaining("版本");
        when(order.getStatus()).thenReturn("COMPLETED");
        assertThatThrownBy(()->service.cancel(doctor,1L,2)).hasMessageContaining("归档");verifyNoInteractions(reports);
    }
    @Test void foreignSeriesCannotBePreviewed(){
        assertThatThrownBy(()->service.preview(doctor,1L,"foreign",0,1500,-600)).hasMessageContaining("不属于");verifyNoInteractions(gateway);
    }
    @Test void wrongRoleRejectedBeforeOrderRead(){
        when(doctor.getRoleId()).thenReturn("lab");assertThatThrownBy(()->service.status(doctor,1L)).isInstanceOf(BusinessException.class);verifyNoInteractions(orders);
    }
    @Test void pixelsMustBeConfirmedBeforeModelCall(){
        assertThatThrownBy(()->service.detect(doctor,1L,0)).hasMessageContaining("像素");verify(gateway,never()).post(anyString(),any());
    }
    @Test void revokedEvidenceCannotBeAdopted()throws Exception{
        session.status="RETRIEVED";session.retrievalJson="{\"matches\":[{\"cases\":[{\"evidenceId\":\"e1\"}]}]}";
        when(sessions.findByAnalysisTaskId(7L)).thenReturn(Optional.of(session));when(gateway.post(eq("/evidence/validate"),any())).thenReturn(json.readTree("{\"valid\":false}"));
        assertThatThrownBy(()->service.validateAnalysis(1L,7L)).hasMessageContaining("停用");
    }
    @Test void restartingFailsPendingWorkWithoutAi(){
        session.status="RUNNING";when(sessions.findByStatusIn(anyList())).thenReturn(List.of(session));service.recover();
        assertThat(session.status).isEqualTo("FAILED");verifyNoInteractions(gateway);
    }
}
