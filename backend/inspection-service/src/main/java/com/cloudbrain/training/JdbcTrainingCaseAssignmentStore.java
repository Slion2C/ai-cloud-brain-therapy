package com.cloudbrain.training;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** JDBC implementation kept separate so the training service remains easy to unit test. */
@Component
public class JdbcTrainingCaseAssignmentStore implements TrainingCaseAssignmentStore {
    private final JdbcTemplate jdbc;

    public JdbcTrainingCaseAssignmentStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Set<Long> caseIdsForInvite(Long inviteId) {
        if (inviteId == null) return Set.of();
        return new LinkedHashSet<>(jdbc.queryForList(
                "select case_id from training_invite_case where invite_id = ?", Long.class, inviteId));
    }

    @Override
    public boolean isAssigned(Long inviteId, Long caseId) {
        if (inviteId == null || caseId == null) return false;
        Integer count = jdbc.queryForObject(
                "select count(*) from training_invite_case where invite_id = ? and case_id = ?",
                Integer.class, inviteId, caseId);
        return count != null && count > 0;
    }

    @Override
    public boolean hasAnyForCase(Long caseId) {
        Integer count = jdbc.queryForObject(
                "select count(*) from training_invite_case where case_id = ?", Integer.class, caseId);
        return count != null && count > 0;
    }

    @Override
    public List<Long> inviteIdsForCase(Long caseId) {
        return jdbc.queryForList(
                "select invite_id from training_invite_case where case_id = ? order by invite_id", Long.class, caseId);
    }

    @Override
    public List<Assignment> assignmentsForCases(Collection<Long> caseIds) {
        List<Long> ids = caseIds == null ? List.of() : caseIds.stream().filter(x -> x != null).distinct().toList();
        if (ids.isEmpty()) return List.of();
        String placeholders = ids.stream().map(x -> "?").collect(Collectors.joining(","));
        List<Object> args = new ArrayList<>(ids);
        return jdbc.query("select case_id, invite_id from training_invite_case where case_id in (" + placeholders + ") order by case_id, invite_id",
                args.toArray(), (rs, rowNum) -> new Assignment(rs.getLong("case_id"), rs.getLong("invite_id")));
    }

    @Override
    public void replace(Long caseId, Collection<Long> inviteIds, Long assignedBy) {
        jdbc.update("delete from training_invite_case where case_id = ?", caseId);
        if (inviteIds == null) return;
        List<Long> ids = inviteIds.stream().filter(x -> x != null).distinct().toList();
        if (ids.isEmpty()) return;
        jdbc.batchUpdate("insert into training_invite_case (invite_id, case_id, assigned_by, assigned_at) values (?, ?, ?, CURRENT_TIMESTAMP(6))",
                ids, ids.size(), (ps, inviteId) -> {
                    ps.setLong(1, inviteId);
                    ps.setLong(2, caseId);
                    ps.setLong(3, assignedBy);
                });
    }

    @Override
    public void assignPublishedLibraryCases(Long inviteId, Long assignedBy) {
        jdbc.update("""
                insert ignore into training_invite_case (invite_id, case_id, assigned_by, assigned_at)
                select ?, id, ?, CURRENT_TIMESTAMP(6)
                from training_case where origin = 'LIBRARY' and status = 'PUBLISHED'
                """, inviteId, assignedBy);
    }
}
