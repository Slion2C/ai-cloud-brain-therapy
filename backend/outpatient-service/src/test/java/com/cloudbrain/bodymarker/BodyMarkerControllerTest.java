package com.cloudbrain.bodymarker;
import com.cloudbrain.bodymarker.controller.*;
import com.cloudbrain.bodymarker.service.*;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.outpatient.auth.*;
import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
class BodyMarkerControllerTest {
    OutpatientCurrentUserService users=mock(OutpatientCurrentUserService.class);
    BodyMarkerService service=mock(BodyMarkerService.class);
    MockMvc mvc=MockMvcBuilders.standaloneSetup(new BodyMarkerController(users,service),new BodyAnatomyController(new BodyAnatomyCatalog())).build();
    @Test void preservesPatient403WithoutFallingBackToDoctor() throws Exception {
        when(users.role(any())).thenReturn("PATIENT");when(service.patientList(any(),eq(1L))).thenThrow(new BusinessException(403,"无权访问"));
        mvc.perform(get("/api/body-markers/registration/1").header("Authorization","Bearer p")).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(403));verify(users,never()).requireDoctor(any());
    }
    @Test void doctorUsesExplicitRoleRoute() throws Exception {
        when(users.role(any())).thenReturn("DOCTOR_USER");mvc.perform(get("/api/body-markers/registration/1").header("Authorization","Bearer d")).andExpect(status().isOk());verify(service).doctorList(any(),eq(1L));verify(users,never()).requirePatient(any());
    }
    @Test void invalidRoleRejected() throws Exception {
        when(users.role(any())).thenReturn("ADMIN_USER");mvc.perform(get("/api/body-markers/registration/1").header("Authorization","Bearer a")).andExpect(status().isForbidden());verifyNoInteractions(service);
    }
    @Test void missingAuthRejected() throws Exception {mvc.perform(get("/api/body-markers/registration/1")).andExpect(status().isBadRequest());}
    @Test void sharedCatalogContainsChineseLabelsAndConstraints() throws Exception {
        mvc.perform(get("/api/body-anatomy/catalog")).andExpect(status().isOk()).andExpect(jsonPath("$.data[0].id").value("head")).andExpect(jsonPath("$.data[0].allowedLayers[0]").value("SUPERFICIAL"));
    }
}
