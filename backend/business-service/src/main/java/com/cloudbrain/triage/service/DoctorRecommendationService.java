package com.cloudbrain.triage.service;

import com.cloudbrain.department.domain.Department;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.repository.DoctorRepository;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

@Service
public class DoctorRecommendationService {

    private final DoctorRepository doctorRepository;

    public DoctorRecommendationService(DoctorRepository doctorRepository) {
        this.doctorRepository = doctorRepository;
    }

    public Doctor recommend(Department department) {
        if (department == null || department.getId() == null) {
            return null;
        }
        List<Doctor> doctors = doctorRepository.findByDepartmentIdAndEnabledTrue(department.getId());
        return doctors.stream()
                .sorted(Comparator
                        .comparingInt((Doctor doctor) -> titleRank(doctor.getTitle())).reversed()
                        .thenComparing(Doctor::getId))
                .findFirst()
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
