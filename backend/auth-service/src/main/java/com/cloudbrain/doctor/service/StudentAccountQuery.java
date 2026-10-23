package com.cloudbrain.doctor.service;

import com.cloudbrain.auth.dto.InternalStudentAccountSummary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.util.List;

/**
 * Lists training students with their invite and progress. The training tables live in the shared schema and are
 * owned by inspection-service, so they are read here with plain SQL instead of JPA entities.
 */
@Service
public class StudentAccountQuery {

    public static final String STUDENT_ROLE = "student";

    private static final String SQL = """
            select a.id, a.username, a.enabled, a.created_at, a.training_invite_id, i.label,
                   (select count(*) from training_attempt t where t.student_id = a.id) as started,
                   (select count(*) from training_attempt t where t.student_id = a.id and t.status = 'SUBMITTED') as submitted
            from doctor_account a
            left join training_invite i on i.id = a.training_invite_id
            where a.role_id = ?
            order by a.id
            """;

    private final JdbcTemplate jdbc;

    public StudentAccountQuery(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<InternalStudentAccountSummary> list() {
        return jdbc.query(SQL, (rs, i) -> {
            Timestamp created = rs.getTimestamp("created_at");
            long invite = rs.getLong("training_invite_id");
            Long inviteId = rs.wasNull() ? null : invite;
            return new InternalStudentAccountSummary(
                    rs.getLong("id"),
                    rs.getString("username"),
                    rs.getBoolean("enabled"),
                    created == null ? null : created.toLocalDateTime(),
                    inviteId,
                    rs.getString("label"),
                    rs.getInt("started"),
                    rs.getInt("submitted"));
        }, STUDENT_ROLE);
    }
}
