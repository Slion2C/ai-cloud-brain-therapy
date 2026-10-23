package com.cloudbrain.examresult.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.examresult.dto.InternalClinicalResultSummary;
import com.cloudbrain.examresult.repository.ExamResultRepository;
import com.cloudbrain.labresult.repository.LabResultRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

@RestController
@RequestMapping("/internal/clinical-results")
public class InternalClinicalResultController {

    private final ExamResultRepository examResultRepository;
    private final LabResultRepository labResultRepository;

    public InternalClinicalResultController(ExamResultRepository examResultRepository,
                                            LabResultRepository labResultRepository) {
        this.examResultRepository = examResultRepository;
        this.labResultRepository = labResultRepository;
    }

    @GetMapping("/patients/{patientId}/recent")
    public Result<List<InternalClinicalResultSummary>> recentByPatient(@PathVariable Long patientId,
                                                                       @RequestParam(defaultValue = "4") int limit) {
        Stream<InternalClinicalResultSummary> exams = examResultRepository.findByPatientIdOrderByExamTimeDesc(patientId)
                .stream()
                .map(InternalClinicalResultSummary::fromExam);
        Stream<InternalClinicalResultSummary> labs = labResultRepository.findByPatientIdOrderByCreatedAtDesc(patientId)
                .stream()
                .map(InternalClinicalResultSummary::fromLab);
        return Result.success(Stream.concat(exams, labs)
                .sorted(Comparator.comparing(InternalClinicalResultSummary::resultTime, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(Math.max(1, limit))
                .toList());
    }
}
