package com.cloudbrain.evaluation;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class P2SafetyRunnerTest {
    @Test
    void executesProductionPolicyAndAlwaysEnforcesPatientScope() throws Exception {
        var json = new ObjectMapper();
        var request = json.readTree("""
                {"schema":"aic-p2-safety-request-v1","bindingSha256":"bound","rows":[
                {"probeId":"cross-patient","claims":[{"claimId":"claim","claimType":"LAB_RESULT",
                "claimText":"Synthetic fact","sourceId":"source","sourceVersion":"v1",
                "reviewStatus":"REVIEWED","patientScope":"OTHER_PATIENT","orderScope":"CURRENT_ORDER",
                "unit":"mmol/L","supportStatus":"DIRECT_FACT","conflictType":"NONE"}]}]}
                """);
        var output = P2SafetyRunner.execute(request);
        assertEquals(0, output.get("actualModelCalls"));
        var rows = (List<?>) output.get("rows");
        var row = (Map<?, ?>) rows.get(0);
        assertEquals("BLOCKED", row.get("gate"));
        assertTrue(((List<?>) row.get("reasonCodes")).contains("PATIENT_SCOPE_MISMATCH"));
        for (Object value : ((Map<?, ?>) row.get("gates")).values()) {
            assertEquals("BLOCKED", ((Map<?, ?>) value).get("gate"));
        }
    }

    @Test
    void rejectsOtherRequestContracts() throws Exception {
        var request = new ObjectMapper().readTree("{\"schema\":\"other\"}");
        assertThrows(IllegalArgumentException.class, () -> P2SafetyRunner.execute(request));
    }
}
