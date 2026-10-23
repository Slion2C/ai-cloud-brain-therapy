package com.cloudbrain.outpatient;

import com.cloudbrain.copilot.controller.CopilotController;
import com.cloudbrain.copilot.controller.InternalCopilotController;
import com.cloudbrain.copilot.domain.CopilotAlert;
import com.cloudbrain.copilot.domain.CopilotAuditLog;
import com.cloudbrain.copilot.domain.CopilotDraft;
import com.cloudbrain.copilot.domain.CopilotSession;
import com.cloudbrain.copilot.domain.CopilotTranscriptSegment;
import com.cloudbrain.copilot.dto.CopilotDtos;
import com.cloudbrain.copilot.repository.CopilotAlertRepository;
import com.cloudbrain.copilot.repository.CopilotAuditLogRepository;
import com.cloudbrain.copilot.repository.CopilotDraftRepository;
import com.cloudbrain.copilot.repository.CopilotSessionRepository;
import com.cloudbrain.copilot.repository.CopilotTranscriptRepository;
import com.cloudbrain.copilot.service.CopilotService;
import com.cloudbrain.outpatient.auth.CurrentDoctorContext;
import com.cloudbrain.outpatient.auth.OutpatientCurrentUserService;
import jakarta.persistence.Entity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.AnnotatedBeanDefinitionReader;
import org.springframework.context.annotation.ClassPathBeanDefinitionScanner;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.core.type.filter.TypeFilter;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.data.repository.Repository;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockServletContext;
import org.springframework.stereotype.Service;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.GenericWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Guards against packaging Copilot classes while excluding them from the deployed application's scans. */
class OutpatientCopilotRegistrationTest {

    @Test
    void productionComponentScanRegistersDoctorSessionEndpoint() throws Exception {
        var users = mock(OutpatientCurrentUserService.class);
        var service = mock(CopilotService.class);
        var doctor = new CurrentDoctorContext(1L, "doctor001", "演示医生", "doctor",
                "门诊医生", "呼吸内科", "医师", 2L);
        var request = new CopilotDtos.SessionRequest(11L, 22L);
        when(users.requireDoctor("Bearer test-token")).thenReturn(doctor);
        when(service.resume(doctor, request)).thenReturn(new CopilotDtos.SessionResponse(
                "copilot-test", 11L, 22L, 1L, "ACTIVE", List.of(), null,
                List.of(), List.of(), null, "2026-10-04T12:00:00"));

        try (var context = controllerContext(users, service)) {
            assertThat(context.getBeansOfType(CopilotController.class)).hasSize(1);
            MockMvcBuilders.webAppContextSetup(context).build()
                    .perform(post("/api/doctor/copilot/sessions")
                            .header("Authorization", "Bearer test-token")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"registrationId\":11,\"patientId\":22}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.id").value("copilot-test"));
        }
        verify(service).resume(doctor, request);
    }

    @Test
    void productionComponentScanRegistersInternalCompletionEndpoint() throws Exception {
        var service = mock(CopilotService.class);
        when(service.completionStatus(11L, "copilot-test", 2L, null, null))
                .thenReturn(new CopilotDtos.CompleteStatus(11L, "copilot-test", true, List.of(), null));

        try (var context = controllerContext(mock(OutpatientCurrentUserService.class), service)) {
            assertThat(context.getBeansOfType(InternalCopilotController.class)).hasSize(1);
            MockMvcBuilders.webAppContextSetup(context).build()
                    .perform(get("/internal/copilot/registrations/11/completion-status")
                            .param("doctorId", "2").param("sessionId", "copilot-test"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.allowed").value(true));
        }
        verify(service).completionStatus(11L, "copilot-test", 2L, null, null);
    }

    @Test
    void productionComponentScanDiscoversCopilotService() {
        assertThat(discover(componentPackages(), new AnnotationTypeFilter(Service.class), false))
                .contains(CopilotService.class.getName());
    }

    @Test
    void productionEntityScanDiscoversAllCopilotEntities() {
        var packages = OutpatientServiceApplication.class.getAnnotation(EntityScan.class).basePackages();
        assertThat(discover(packages, new AnnotationTypeFilter(Entity.class), false))
                .contains(CopilotSession.class.getName(), CopilotTranscriptSegment.class.getName(),
                        CopilotDraft.class.getName(), CopilotAlert.class.getName(), CopilotAuditLog.class.getName());
    }

    @Test
    void productionRepositoryScanDiscoversAllCopilotRepositories() {
        var packages = OutpatientServiceApplication.class.getAnnotation(EnableJpaRepositories.class).basePackages();
        assertThat(discover(packages, new AssignableTypeFilter(Repository.class), true))
                .contains(CopilotSessionRepository.class.getName(), CopilotTranscriptRepository.class.getName(),
                        CopilotDraftRepository.class.getName(), CopilotAlertRepository.class.getName(),
                        CopilotAuditLogRepository.class.getName());
    }

    private static String[] componentPackages() {
        return OutpatientServiceApplication.class.getAnnotation(SpringBootApplication.class).scanBasePackages();
    }

    private static GenericWebApplicationContext controllerContext(
            OutpatientCurrentUserService users, CopilotService service) {
        var context = new GenericWebApplicationContext();
        context.setServletContext(new MockServletContext());
        new AnnotatedBeanDefinitionReader(context).register(WebConfig.class);
        // Only the surrounding services are mocked. The controllers must be discovered using production roots.
        context.addBeanFactoryPostProcessor(factory -> {
            factory.registerSingleton("outpatientCurrentUserService", users);
            factory.registerSingleton("copilotService", service);
        });
        var scanner = new ClassPathBeanDefinitionScanner(context, false);
        scanner.addIncludeFilter(new AssignableTypeFilter(CopilotController.class));
        scanner.addIncludeFilter(new AssignableTypeFilter(InternalCopilotController.class));
        scanner.scan(componentPackages());
        context.refresh();
        return context;
    }

    private static Set<String> discover(String[] packages, TypeFilter filter, boolean interfaces) {
        var scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(AnnotatedBeanDefinition definition) {
                return interfaces ? definition.getMetadata().isIndependent() : super.isCandidateComponent(definition);
            }
        };
        scanner.addIncludeFilter(filter);
        return Arrays.stream(packages).flatMap(base -> scanner.findCandidateComponents(base).stream())
                .map(definition -> definition.getBeanClassName()).collect(Collectors.toSet());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    static class WebConfig {
    }
}
