package com.cloudbrain.examorder.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Capability required by an examination item. The mapping is data-driven so a CT cannot satisfy an MRI order. */
@Entity
@Table(name = "diagnostic_exam_device_requirement")
public class ExamDeviceRequirement {
    @Id
    @Column(name = "exam_item_id")
    private Long examItemId;

    @Column(name = "group_code", nullable = false, length = 64)
    private String groupCode;

    @Column(name = "required_device_count", nullable = false)
    private Integer requiredDeviceCount = 1;

    protected ExamDeviceRequirement() {}

    public Long getExamItemId() { return examItemId; }
    public String getGroupCode() { return groupCode; }
    public int getRequiredDeviceCount() { return requiredDeviceCount == null || requiredDeviceCount < 1 ? 1 : requiredDeviceCount; }
}
