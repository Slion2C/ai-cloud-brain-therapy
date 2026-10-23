package com.cloudbrain.auth.dto;

import java.time.LocalDateTime;

/** Training student account as shown in the admin "实训学生" page. */
public record InternalStudentAccountSummary(
        Long doctorAccountId,
        String username,
        Boolean enabled,
        LocalDateTime createdAt,
        Long trainingInviteId,
        String inviteLabel,
        Integer startedCount,
        Integer submittedCount
) {
}
