package com.cloudbrain.examai;

import com.cloudbrain.ai.rag.domain.*;
import com.cloudbrain.ai.rag.repository.RagChunkRepository;
import com.cloudbrain.ai.rag.service.*;
import com.cloudbrain.common.examai.ExamProfile;
import com.cloudbrain.config.AiRagProperties;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExamRagServiceTest {
    final RagChunkRepository repo=mock(RagChunkRepository.class);
    final SiliconFlowEmbeddingClient embedding=mock(SiliconFlowEmbeddingClient.class);
    final ChromaClient chroma=mock(ChromaClient.class);
    final AiRagProperties config=new AiRagProperties();
    final ExamRagService rag=new ExamRagService(repo,embedding,chroma,config);
    RagChunk chunk(long id,String scene,boolean enabled,String keywords) {
        RagDocument d=new RagDocument("Norm "+id,"GUIDELINE","https://example.org/norm");
        d.updateUpload("Norm "+id,"GUIDELINE","https://example.org/norm","2026",scene,"norm.md",30L,1); d.updateEnabled(enabled);
        RagChunk c=new RagChunk(d,"original excerpt "+id,keywords,scene,0,0,20); ReflectionTestUtils.setField(c,"id",id); return c;
    }
    @Test void dbGatesWrongSceneDisabledVersionsAndStaleVectorIds() {
        config.getRag().setEnabled(true);
        when(repo.findExamChunks("EXAM_HEAD_CT")).thenReturn(List.of(chunk(1,"EXAM_HEAD_CT",true,"midline"),chunk(2,"EXAM_CHEST_CT",true,"midline"),chunk(3,"EXAM_HEAD_CT",false,"midline")));
        when(embedding.configured()).thenReturn(true); when(embedding.embed(anyString())).thenReturn(List.of(0.1));
        when(chroma.queryExam(anyList(),eq("EXAM_HEAD_CT"),eq(12))).thenReturn(List.of(new ChromaClient.ExamChunkMatch(999L,0.1),new ChromaClient.ExamChunkMatch(3L,0.1),new ChromaClient.ExamChunkMatch(1L,0.1)));
        var result=rag.retrieve(ExamProfile.HEAD_CT,"midline",List.of("brain"));
        assertThat(result.citations()).extracting(c -> c.chunkId()).containsExactly(1L);
        assertThat(result.citations().get(0).excerpt()).isEqualTo("original excerpt 1");
        assertThat(result.status()).isEqualTo("HYBRID");
    }
    @Test void abdominalKnowledgeFiltersOrgansBeforeRanking() {
        config.getRag().setEnabled(true);
        when(repo.findExamChunks("EXAM_ABDOMINAL_US")).thenReturn(List.of(chunk(1,"EXAM_ABDOMINAL_US",true,"回声,organ:肝"),chunk(2,"EXAM_ABDOMINAL_US",true,"回声,organ:肾")));
        assertThat(rag.retrieve(ExamProfile.ABDOMINAL_US,"回声",List.of("肝")).citations()).extracting(c -> c.chunkId()).containsExactly(1L);
    }
}
