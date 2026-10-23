package com.cloudbrain.ai.management;
import com.cloudbrain.ai.rag.service.ChromaClient;
import com.cloudbrain.config.AiRagProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.util.List;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ManagementChromaTransportTest {
    private final String base="http://chroma:8000/api/v2/tenants/default_tenant/databases/default_database/collections";
    @Test void operationalKnowledgeUsesItsOwnV2CollectionAndReturnedUuid() {
        var properties=new AiRagProperties();properties.getChroma().setBaseUrl("http://chroma:8000");
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(base)).andExpect(jsonPath("$.name").value("cloudbrain_management"))
            .andRespond(withSuccess("{\"id\":\"management-uuid\"}",MediaType.APPLICATION_JSON));
        server.expect(requestTo(base+"/management-uuid/upsert")).andExpect(jsonPath("$.metadatas[0].scene").value("MANAGEMENT"))
            .andRespond(withSuccess("{}",MediaType.APPLICATION_JSON));
        new ChromaClient(properties,builder).upsertManagement("chunk-1",List.of(.1,.2),"运营原文",Map.of("scene","MANAGEMENT"));
        server.verify();
    }
    @Test void generalKnowledgeUsesV2InsteadOfRemovedV1Api() {
        var properties=new AiRagProperties();properties.getChroma().setBaseUrl("http://chroma:8000");properties.getChroma().setCollectionName("general");
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(base)).andExpect(jsonPath("$.name").value("general"))
            .andRespond(withSuccess("{\"id\":\"general-uuid\"}",MediaType.APPLICATION_JSON));
        server.expect(requestTo(base+"/general-uuid/query"))
            .andRespond(withSuccess("{\"metadatas\":[[{\"ragKnowledgeId\":42}]],\"distances\":[[0.2]]}",MediaType.APPLICATION_JSON));
        assertThat(new ChromaClient(properties,builder).query(List.of(.1,.2),3).get(0).ragKnowledgeId()).isEqualTo(42L);
        server.verify();
    }
}
