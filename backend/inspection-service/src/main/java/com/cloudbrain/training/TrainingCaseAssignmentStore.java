package com.cloudbrain.training;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/** Persistence boundary for the session-to-case visibility relation. */
public interface TrainingCaseAssignmentStore {
    record Assignment(Long caseId, Long inviteId) {}

    Set<Long> caseIdsForInvite(Long inviteId);
    boolean isAssigned(Long inviteId, Long caseId);
    boolean hasAnyForCase(Long caseId);
    List<Long> inviteIdsForCase(Long caseId);
    List<Assignment> assignmentsForCases(Collection<Long> caseIds);
    void replace(Long caseId, Collection<Long> inviteIds, Long assignedBy);
    void assignPublishedLibraryCases(Long inviteId, Long assignedBy);
}
