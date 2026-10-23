package com.cloudbrain.ai.lab;

import com.cloudbrain.ai.rag.domain.*;
import com.cloudbrain.ai.rag.repository.RagChunkRepository;
import com.cloudbrain.ai.rag.service.*;
import com.cloudbrain.common.lab.LabProfile;
import com.cloudbrain.config.AiRagProperties;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class LabRagServiceTest {
    final RagChunkRepository repo=mock(RagChunkRepository.class);
    final SiliconFlowEmbeddingClient embedding=mock(SiliconFlowEmbeddingClient.class);
    final ChromaClient chroma=mock(ChromaClient.class);
    final AiRagProperties config=new AiRagProperties();
    final LabRagService rag=new LabRagService(repo,embedding,chroma,config);
    RagChunk chunk(long id,String scene,boolean enabled,String keywords) {
        RagDocument d=new RagDocument("Norm "+id,"GUIDELINE","https://example.org/norm");
        d.updateUpload("Norm "+id,"GUIDELINE","https://example.org/norm","2026",scene,"norm.md",30L,1); d.updateEnabled(enabled);
        RagChunk c=new RagChunk(d,"original excerpt "+id,keywords,scene,0,0,20); ReflectionTestUtils.setField(c,"id",id); return c;
    }
    @Test void dbGatesWrongSceneDisabledVersionsAndStaleVectorIds() {
        config.getRag().setEnabled(true);
        when(repo.findExamChunks("LAB_CBC")).thenReturn(List.of(chunk(1,"LAB_CBC",true,"midline"),chunk(2,"LAB_GLUCOSE",true,"midline"),chunk(3,"LAB_CBC",false,"midline")));
        when(embedding.configured()).thenReturn(true); when(embedding.embed(anyString())).thenReturn(List.of(0.1));
        when(chroma.queryExam(anyList(),eq("LAB_CBC"),eq(12))).thenReturn(List.of(new ChromaClient.ExamChunkMatch(999L,0.1),new ChromaClient.ExamChunkMatch(3L,0.1),new ChromaClient.ExamChunkMatch(1L,0.1)));
        var result=rag.retrieve(LabProfile.CBC,"midline",List.of("brain"));
        assertThat(result.citations()).extracting(c -> c.chunkId()).containsExactly(1L);
        assertThat(result.citations().get(0).excerpt()).isEqualTo("original excerpt 1");
        assertThat(result.status()).isEqualTo("HYBRID");
    }
}
