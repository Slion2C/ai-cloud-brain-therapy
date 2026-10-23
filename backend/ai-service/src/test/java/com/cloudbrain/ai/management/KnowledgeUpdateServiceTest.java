package com.cloudbrain.ai.management;
import com.cloudbrain.ai.llm.service.LlmClientService;
import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.ai.rag.service.RagDocumentManagementService;
import com.cloudbrain.ai.rag.service.RagTextExtractor;
import com.cloudbrain.common.BusinessException;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.core.io.ClassPathResource;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.LocalDateTime;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class KnowledgeUpdateServiceTest {
    private KnowledgeUpdateService service;private JdbcTemplate db;private RagDocumentManagementService documents;
    @BeforeEach void setup(){
        var source=new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1","sa","");
        // Test the service against the final schema shape instead of replaying
        // production Flyway files. Replaying migrations made this test depend
        // on the working directory and failed when a migration had already
        // been applied to the H2 fixture. Production migration checksums are
        // intentionally left untouched.
        new ResourceDatabasePopulator(new ClassPathResource("knowledge-test-schema.sql")).execute(source);
        db=new JdbcTemplate(source);documents=mock(RagDocumentManagementService.class);
        service=new KnowledgeUpdateService(db,documents,mock(RagTextExtractor.class),mock(LlmClientService.class),mock(AiCallLogService.class),new TransactionTemplate(new DataSourceTransactionManager(source)),"guide=https://example.org/guide.txt;ops-policy=https://example.org/policy.txt");
    }
    @Test void medicalSourcesCannotAutoPublishAndExternalUrlsMustBeConfigured(){
        assertThatThrownBy(()->service.create(new KnowledgeUpdateService.SourceRequest("医学指南","EXTERNAL","guide",null,"MEDICAL","GENERAL","GUIDELINE","",true,true,24),1)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(()->service.create(new KnowledgeUpdateService.SourceRequest("运营来源","INTERNAL","1",null,"OPERATIONS","MANAGEMENT","WORKFLOW_POLICY","",true,true,24),1)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(()->service.create(new KnowledgeUpdateService.SourceRequest("未配置","EXTERNAL","https://localhost/",null,"MEDICAL","GENERAL","GUIDELINE","",true,false,24),1)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(()->service.create(new KnowledgeUpdateService.SourceRequest("伪装运营","EXTERNAL","guide",null,"OPERATIONS","MANAGEMENT","WORKFLOW_POLICY","",true,true,24),1)).isInstanceOf(BusinessException.class);
        service.create(new KnowledgeUpdateService.SourceRequest("指南","EXTERNAL","guide",null,"MEDICAL","GENERAL","GUIDELINE","",true,false,24),1);
        db.update("UPDATE knowledge_update_source SET next_run_at=?",LocalDateTime.now().minusMinutes(1));
        assertThat(service.due()).hasSize(1);
    }
    @Test void medicalSourceStoresTargetSceneAndRequiresUltrasoundOrganTag(){
        assertThatThrownBy(()->service.create(new KnowledgeUpdateService.SourceRequest("超声指南","EXTERNAL","guide",null,"MEDICAL","EXAM_ABDOMINAL_US","GUIDELINE","肝",true,false,24),1))
                .isInstanceOf(BusinessException.class).hasMessageContaining("organ");
        service.create(new KnowledgeUpdateService.SourceRequest("头颅指南","EXTERNAL","guide",null,"MEDICAL","EXAM_HEAD_CT","GUIDELINE","出血,脑",true,false,24),1);
        assertThat(db.queryForObject("SELECT target_scene FROM knowledge_update_source",String.class)).isEqualTo("EXAM_HEAD_CT");
        assertThat(db.queryForObject("SELECT document_type FROM knowledge_update_source",String.class)).isEqualTo("GUIDELINE");
        service.create(new KnowledgeUpdateService.SourceRequest("开放研究 API","EXTERNAL",null,"https://clinicaltrials.gov/api/v2/studies?query.term=brain", "MEDICAL","GENERAL","GUIDELINE","脑,研究",true,false,24),1);
        assertThat(db.queryForObject("SELECT source_url FROM knowledge_update_source WHERE title='开放研究 API'",String.class)).startsWith("https://clinicaltrials.gov/");
    }
    @Test void htmlAuthorityPagesAreReducedToReviewableText(){
        assertThat(KnowledgeUpdateService.htmlToText("<html><script>ignore()</script><h1>指南更新</h1><p>新增内容 &amp; 范围</p></html>"))
                .isEqualTo("指南更新\n新增内容 & 范围");
    }
    @Test void newerCandidatePreventsPublishingStaleMedicalKnowledge(){
        service.create(new KnowledgeUpdateService.SourceRequest("指南","EXTERNAL","guide",null,"MEDICAL","GENERAL","GUIDELINE","",true,false,24),1);
        String source=db.queryForObject("SELECT id FROM knowledge_update_source",String.class);var now=LocalDateTime.now();
        insert("old",source,"old-content",now.minusMinutes(1));insert("new",source,"new-content",now);
        assertThatThrownBy(()->service.review("old",true,"核对原文",1)).isInstanceOf(BusinessException.class).hasMessageContaining("更新候选");
        assertThat(db.queryForObject("SELECT status FROM knowledge_update_candidate WHERE id='old'",String.class)).isEqualTo("PENDING");
        verifyNoInteractions(documents);
        service.review("old",false,"被新版本替代",1);
        assertThatThrownBy(()->service.review("old",false,"重复审核",1)).isInstanceOf(BusinessException.class);
    }
    @Test void unchangedSnapshotDeduplicatesEvenWhenAiUnavailable(){
        var doc=new RagDocumentManagementService.RagDocumentResponse(1L,"内部医学文档","GUIDELINE","来源","a.txt",1L,"GENERAL","READY",1,"SYNCED",null,null,"v1",true,LocalDateTime.now(),LocalDateTime.now());
        when(documents.getDocument(1L)).thenReturn(doc);
        when(documents.listChunks(1L)).thenReturn(java.util.List.of(new RagDocumentManagementService.RagChunkResponse(1L,1L,1,0,4,"来源正文","","GENERAL",null,false,null,null,true,null,null)));
        service.create(new KnowledgeUpdateService.SourceRequest("内部规范","INTERNAL","1",null,"MEDICAL","GENERAL","GUIDELINE","",true,false,24),1);
        String source=db.queryForObject("SELECT id FROM knowledge_update_source",String.class);service.check(source);service.check(source);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM knowledge_update_candidate",Long.class)).isEqualTo(1);
        assertThat(db.queryForObject("SELECT status FROM knowledge_update_candidate",String.class)).isEqualTo("PENDING");
        assertThat(db.queryForObject("SELECT model_used FROM knowledge_update_candidate",Boolean.class)).isFalse();
        db.update("UPDATE knowledge_update_candidate SET status='INDEX_PENDING',document_id=1");
        when(documents.resync(1L)).thenReturn(doc);
        service.check(source);
        assertThat(db.queryForObject("SELECT status FROM knowledge_update_candidate",String.class)).isEqualTo("PUBLISHED");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM knowledge_update_candidate",Long.class)).isEqualTo(1);
    }
    private void insert(String id,String source,String content,LocalDateTime time){db.update("INSERT INTO knowledge_update_candidate(id,source_id,content_hash,content,summary,model_used,source_reference,status,created_at) VALUES(?,?,?,?,?,FALSE,?,'PENDING',?)",id,source,KnowledgeUpdateService.hash(content),content,"摘要","https://example.org/guide.txt",time);}
}
