package com.cloudbrain.training;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import java.util.*;

/** View of doctor and student accounts; the only write is a student's own display ID. Accounts are owned by auth-service, so no entity mapping here. */
@Component
public class TrainingStudents {
    /** displayName is the student-chosen ID shown on the leaderboard; it starts out equal to the login username. */
    public record Student(Long id, String username, String displayName, Long inviteId, boolean enabled) {
        public Student(Long id,String username,Long inviteId,boolean enabled) { this(id,username,username,inviteId,enabled); }
    }
    public record Counts(long total, long enabled) {}
    private final JdbcTemplate jdbc;
    public TrainingStudents(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public Map<Long,Student> all() {
        Map<Long,Student> map=new HashMap<>();
        jdbc.query("select id, username, name, training_invite_id, enabled from doctor_account where role_id='student'", rs -> {
            long invite=rs.getLong(4);
            Long inviteId=rs.wasNull()?null:invite;
            map.put(rs.getLong(1),new Student(rs.getLong(1),rs.getString(2),rs.getString(3),inviteId,rs.getBoolean(5)));
        });
        return map;
    }
    public Counts counts() {
        return jdbc.queryForObject("select count(*), coalesce(sum(case when enabled then 1 else 0 end),0) from doctor_account where role_id='student'",
                (rs,i) -> new Counts(rs.getLong(1),rs.getLong(2)));
    }
    /** Whether another student already shows this ID or logs in with it (case-insensitive), so nobody can pose as someone else. */
    public boolean displayNameTaken(String displayName,Long exceptId) {
        Long n=jdbc.queryForObject("select count(*) from doctor_account where role_id='student' and id<>? and (lower(name)=lower(?) or lower(username)=lower(?))",
                Long.class,exceptId,displayName,displayName);
        return n!=null && n>0;
    }
    public void updateDisplayName(Long id,String displayName) {
        jdbc.update("update doctor_account set name=? where id=? and role_id='student'",displayName,id);
    }
    /** Author and privacy-confirmer names for the admin case list. */
    public Map<Long,String> doctorNames() {
        Map<Long,String> map=new HashMap<>();
        jdbc.query("select id, name from doctor_account where role_id<>'student'", rs -> { map.put(rs.getLong(1),rs.getString(2)); });
        return map;
    }
}
