package com.cloudbrain.triage.service;

import com.cloudbrain.common.internal.client.RegistrationInternalClient;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.doctor.domain.Doctor;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;

import java.util.Comparator;

@Service
public class DoctorRecommendationService {

    private final RegistrationInternalClient registrationInternalClient;
    private final EntityManager entityManager;

    public DoctorRecommendationService(RegistrationInternalClient registrationInternalClient,
                                       EntityManager entityManager) {
        this.registrationInternalClient = registrationInternalClient;
        this.entityManager = entityManager;
    }

    public Doctor recommend(Department department) {
        if (department == null || department.getId() == null) {
            return null;
        }
        return registrationInternalClient.doctorsByDepartment(department.getId()).stream()
                .filter(doctor -> Boolean.TRUE.equals(doctor.enabled()))
                .sorted(Comparator
                        .comparingInt((RegistrationInternalClient.DoctorSummary doctor) -> titleRank(doctor.title())).reversed()
                        .thenComparing(RegistrationInternalClient.DoctorSummary::doctorId))
                .findFirst()
                .map(doctor -> entityManager.getReference(Doctor.class, doctor.doctorId()))
                .orElse(null);
    }

    private int titleRank(String title) {
        if (title == null) {
            return 0;
        }
        if (title.contains("主任医师") && !title.contains("副主任医师")) {
            return 3;
        }
        if (title.contains("副主任医师")) {
            return 2;
        }
        if (title.contains("主治医师")) {
            return 1;
        }
        return 0;
    }
}
