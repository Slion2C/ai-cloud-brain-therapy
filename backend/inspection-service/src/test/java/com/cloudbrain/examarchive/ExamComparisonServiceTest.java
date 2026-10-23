package com.cloudbrain.examarchive;

import com.cloudbrain.attachment.domain.ExamAttachment;
import com.cloudbrain.attachment.repository.ExamAttachmentRepository;
import com.cloudbrain.attachment.service.AttachmentStorageService;
import com.cloudbrain.common.examai.ExamAiContracts.*;
import com.cloudbrain.common.examai.ExamComparisonContracts.*;
import com.cloudbrain.common.internal.client.AiInternalClient;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.examai.*;
import com.cloudbrain.examorder.domain.*;
import com.cloudbrain.examorder.repository.ExamOrderRepository;
import com.cloudbrain.examresult.repository.ExamResultRepository;
import com.cloudbrain.patient.domain.Patient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import java.time.LocalDateTime;
import java.util.*;
import static com.cloudbrain.examarchive.ArchiveContracts.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExamComparisonServiceTest {
    final ExamOrderRepository orders=mock(ExamOrderRepository.class);
    final ExamArchiveMetadataRepository metadata=mock(ExamArchiveMetadataRepository.class);
    final ExamComparisonTaskRepository tasks=mock(ExamComparisonTaskRepository.class);
    final ExamAttachmentRepository files=mock(ExamAttachmentRepository.class);
    final AttachmentStorageService storage=mock(AttachmentStorageService.class);
    final ExamAiTaskRepository analyses=mock(ExamAiTaskRepository.class);
    final ExamMediaService media=mock(ExamMediaService.class);
    final AiInternalClient ai=mock(AiInternalClient.class);
    final PlatformTransactionManager tm=mock(PlatformTransactionManager.class);
    final ExamArchiveService archive=new ExamArchiveService(orders,metadata,tasks,mock(ExamResultRepository.class),files,storage,mock(ArchivePatientRepository.class),new ObjectMapper().findAndRegisterModules());
    final ExamComparisonService service=new ExamComparisonService(archive,tasks,analyses,media,ai,tm,files,storage,orders,metadata);
    final DoctorAccount doctor=mock(DoctorAccount.class);
    final Map<Long,ExamComparisonTask> saved=new java.util.concurrent.ConcurrentHashMap<>();
    final ExamOrder current=mock(ExamOrder.class);
    @BeforeEach void setup(){
        when(tm.getTransaction(any())).thenAnswer(i->new SimpleTransactionStatus());
        when(doctor.getId()).thenReturn(7L);when(doctor.getRoleId()).thenReturn("exam");when(doctor.getEnabled()).thenReturn(true);
        Patient patient=mock(Patient.class);when(patient.getId()).thenReturn(10L);
        ExamItem item=mock(ExamItem.class);when(item.getExamProfileCode()).thenReturn("HEAD_CT");
        for(long id=1;id<=2;id++){
            ExamOrder o=id==2?current:mock(ExamOrder.class);when(o.getId()).thenReturn(id);when(o.getPatient()).thenReturn(patient);when(o.getExamItem()).thenReturn(item);when(o.getStatus()).thenReturn(id==1?"COMPLETED":"PROCESSING");when(o.getOrderNo()).thenReturn("EX"+id);
            when(orders.lock(id)).thenReturn(Optional.of(o));when(orders.findWithDetailById(id)).thenReturn(Optional.of(o));
            var m=new ExamArchiveMetadata(id);m.revision=1;m.dataJson=archive.encode(new Metadata(LocalDateTime.of(2026,7,(int)id,10,0),"设备记录","头颅","LEFT","脑窗","NO","","","","NO","所选切片","确认事实",true,1));when(metadata.findById(id)).thenReturn(Optional.of(m));
            var a=mock(ExamAttachment.class);when(a.getId()).thenReturn(id*10);when(a.getOrderId()).thenReturn(id);when(a.getPatientId()).thenReturn(10L);when(a.isReady()).thenReturn(true);when(a.getObjectKey()).thenReturn("sealed-"+id);when(a.getBucketName()).thenReturn("exam");when(a.getMimeType()).thenReturn("image/png");
            when(files.findById(id*10)).thenReturn(Optional.of(a));when(files.findByOrderIdAndStatusOrderByCreatedAtDesc(id,"READY")).thenReturn(List.of(a));
            var source=new Source((id*10)+":1",id*10,1,"ORIGINAL_IMAGE","脑窗","头颅");when(media.prepare(eq(a),any(),eq(1))).thenReturn(List.of(new ImageInput(source,"data:image/png;base64,aGVsbG8=","")));
        }
        when(storage.objectFingerprint(anyString(),anyString())).thenReturn("etag");
        when(tasks.saveAndFlush(any())).thenAnswer(i->{ExamComparisonTask t=i.getArgument(0);t.id=9L;saved.put(t.id,t);return t;});
        when(tasks.findById(anyLong())).thenAnswer(i->Optional.ofNullable(saved.get(i.getArgument(0))));when(tasks.lock(anyLong())).thenAnswer(i->Optional.ofNullable(saved.get(i.getArgument(0))));
        when(ai.compareExams(any())).thenReturn(new Response(List.of(new Change("脑","INDETERMINATE","资料有限","资料有限","无法判断变化","IMAGE",List.of("10:1"),List.of("20:1"),"仅限所选页"))));
    }
    @AfterEach void cleanup(){service.stop();}
    Start input(){return new Start(1L,2L,List.of(new Pair(new Selection(10L,List.of(1),"ORIGINAL_IMAGE","脑窗","头颅"),new Selection(20L,List.of(1),"ORIGINAL_IMAGE","脑窗","头颅"))),true,"左侧基底节所选层面",1,1);}
    TaskView completed() throws Exception{service.start(doctor,input());for(int i=0;i<100;i++){TaskView t=service.get(doctor,9L);if(!Set.of("PENDING","RUNNING").contains(t.status())){assertThat(t.status()).isEqualTo("SUCCEEDED");return t;}Thread.sleep(10);}throw new AssertionError("Worker did not complete");}
    @Test void fullWorkflowRequiresConfirmationAndValidatesAdoptionAtFinalSubmission() throws Exception{
        TaskView t=completed();assertThatThrownBy(()->service.apply(doctor,9L,new Version(t.version()))).hasMessageContaining("确认");
        TaskView confirmed=service.confirm(doctor,9L,new Review(t.version(),t.changes()));
        Applied applied=service.apply(doctor,9L,new Version(confirmed.version()));assertThat(applied.text()).contains("无法判断变化");
        assertThat(service.apply(doctor,9L,new Version(applied.version()))).isEqualTo(applied);
        assertThatThrownBy(()->service.acceptForCompletion(999L,9L,applied.version())).hasMessageContaining("不属于");
        assertThat(service.acceptForCompletion(2L,9L,applied.version())).contains("仅限所选页");assertThat(saved.get(9L).status).isEqualTo("FINALIZED");
    }
    @Test void changedImagesInvalidateConfirmedResult() throws Exception{
        TaskView t=completed();TaskView c=service.confirm(doctor,9L,new Review(t.version(),t.changes()));
        when(storage.objectFingerprint(anyString(),anyString())).thenReturn("changed-etag");
        assertThatThrownBy(()->service.apply(doctor,9L,new Version(c.version()))).hasMessageContaining("过期");assertThat(service.get(doctor,9L).status()).isEqualTo("STALE");
    }
    @Test void historicalReportsCannotBeModifiedAndOtherDoctorsCannotAdopt() throws Exception{
        TaskView t=completed();TaskView c=service.confirm(doctor,9L,new Review(t.version(),t.changes()));when(current.getStatus()).thenReturn("COMPLETED");
        assertThatThrownBy(()->service.apply(doctor,9L,new Version(c.version()))).hasMessageContaining("只读");
        when(doctor.getId()).thenReturn(8L);assertThatThrownBy(()->service.confirm(doctor,9L,new Review(c.version(),c.changes()))).hasMessageContaining("本人");
    }
    @Test void differentPatientCannotBePairedEvenWithSameType(){Patient other=mock(Patient.class);when(other.getId()).thenReturn(11L);when(current.getPatient()).thenReturn(other);
        assertThatThrownBy(()->service.start(doctor,input())).hasMessageContaining("同一患者");verifyNoInteractions(ai);}
    @Test void foreignAttachmentRejectedBeforeModelRequest(){var input=new Start(1L,2L,List.of(new Pair(new Selection(20L,List.of(1),"ORIGINAL_IMAGE","",""),new Selection(10L,List.of(1),"ORIGINAL_IMAGE","",""))),true,"scope",1,1);
        assertThatThrownBy(()->service.start(doctor,input)).hasMessageContaining("不属于");verifyNoInteractions(ai);}
    @Test void restartMarksInterruptedJobsFailedWithoutFallback(){var t=new ExamComparisonTask();when(tasks.findByStatusIn(anyList())).thenReturn(List.of(t));service.recover();assertThat(t.status).isEqualTo("FAILED");verifyNoInteractions(ai);}
    @Test void manualCompletionDoesNotInvokeTheModel(){assertThat(service.acceptForCompletion(2L,null,null)).isNull();verifyNoInteractions(ai,tasks);}
}
