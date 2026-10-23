package com.cloudbrain.examai;

import com.cloudbrain.ai.rag.service.ChromaClient;
import com.cloudbrain.config.AiRagProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ExamChromaTransportTest {
    @Test void usesV2CollectionUuidAndReturnsChunkId() {
        var config=new AiRagProperties();config.getChroma().setBaseUrl("http://chroma:8000");
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        var client=new ChromaClient(config,builder);
        String base="http://chroma:8000/api/v2/tenants/default_tenant/databases/default_database/collections";
        server.expect(requestTo(base)).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.name").value("cloudbrain_exam"))
                .andRespond(withSuccess("{\"id\":\"collection-uuid\"}",MediaType.APPLICATION_JSON));
        server.expect(requestTo(base+"/collection-uuid/query"))
                .andExpect(jsonPath("$.where.scene").value("EXAM_HEAD_CT"))
                .andRespond(withSuccess("{\"metadatas\":[[{\"chunkId\":42}]],\"distances\":[[0.2]]}",MediaType.APPLICATION_JSON));
        var hits=client.queryExam(List.of(0.1,0.2),"EXAM_HEAD_CT",5);
        assertThat(hits).hasSize(1);assertThat(hits.get(0).chunkId()).isEqualTo(42L);server.verify();
    }
}
