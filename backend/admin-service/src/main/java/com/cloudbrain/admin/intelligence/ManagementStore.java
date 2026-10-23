package com.cloudbrain.admin.intelligence;

import com.cloudbrain.common.BusinessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;

@Repository
public class ManagementStore {
    private final JdbcTemplate db;
    public ManagementStore(JdbcTemplate db) { this.db = db; }
    public record Insight(String id, String scene, String title, String evidence, String actionPath,
                          String decision, LocalDateTime createdAt, String taskId) {}
    public record Task(String id, String insightId, String title, String evidence, String actionPath,
                       Long ownerId, String ownerName, LocalDate dueDate, String status, String resultNote,
                       long version, LocalDateTime createdAt, LocalDateTime updatedAt) {}
    public record Scene(String scene, boolean enabled, String instruction, long revision) {}
    public List<Insight> insights() {
        // The queue is a decision aid, not an event log: keep the newest finding per business topic.
        var latestByTopic = new LinkedHashMap<String, Insight>();
        for (var insight : queryInsights(" ORDER BY i.created_at DESC LIMIT 500")) {
            latestByTopic.putIfAbsent(insight.scene()+"|"+insight.title(), insight);
        }
        return new ArrayList<>(latestByTopic.values());
    }
    public List<Insight> insights(Set<String> ids) {
        if(ids.isEmpty()) return List.of();
        return queryInsights(" WHERE i.id IN ("+String.join(",",Collections.nCopies(ids.size(),"?"))+") ORDER BY i.created_at DESC",ids.toArray());
    }
    private List<Insight> queryInsights(String filter,Object... args) {
        return db.query("SELECT i.*,t.id task_id FROM admin_insight i LEFT JOIN admin_management_task t ON t.insight_id=i.id"+filter,
                (r,n)->new Insight(r.getString("id"),r.getString("scene"),r.getString("title"),r.getString("evidence"),r.getString("action_path"),r.getString("decision"),r.getTimestamp("created_at").toLocalDateTime(),r.getString("task_id")),args);
    }
    public List<Task> tasks() {
        return queryTasks("SELECT * FROM admin_management_task ORDER BY created_at DESC LIMIT 500");
    }
    private List<Task> queryTasks(String sql, Object... args) {
        return db.query(sql, (r,n)->new Task(
                r.getString("id"),r.getString("insight_id"),r.getString("title"),r.getString("evidence"),r.getString("action_path"),
                r.getLong("owner_id"),r.getString("owner_name"),r.getDate("due_date").toLocalDate(),r.getString("status"),r.getString("result_note"),
                r.getLong("version"),r.getTimestamp("created_at").toLocalDateTime(),r.getTimestamp("updated_at").toLocalDateTime()),args);
    }
    public void record(String id, String scene, String title, String evidence, String path) {
        // A task always retains its original evidence. Refresh only undecided findings.
        db.update("INSERT INTO admin_insight(id,scene,title,evidence,action_path,decision,created_at,updated_at) VALUES(?,?,?,?,?,'PENDING',?,?) ON DUPLICATE KEY UPDATE id=id",
                id,scene,title,evidence,path,LocalDateTime.now(),LocalDateTime.now());
        db.update("UPDATE admin_insight SET title=?,evidence=?,updated_at=? WHERE id=? AND decision='PENDING'",title,evidence,LocalDateTime.now(),id);
    }
    @Transactional
    public Task createTask(String insightId, Long ownerId, String ownerName, LocalDate due, long actor) {
        if (due == null || due.isBefore(LocalDate.now())) throw new BusinessException("截止日期不能早于今天");
        var found = db.queryForList("SELECT * FROM admin_insight WHERE id=? FOR UPDATE",insightId);
        if (found.isEmpty()) throw new BusinessException(404,"建议不存在，请重新分析");
        var existing = queryTasks("SELECT * FROM admin_management_task WHERE insight_id=?",insightId).stream().findFirst();
        if (existing.isPresent()) return existing.get();
        var insight = found.get(0);
        if ("REJECTED".equals(insight.get("decision"))) throw new BusinessException("建议已驳回");
        String id = UUID.randomUUID().toString(); var now = LocalDateTime.now();
        db.update("INSERT INTO admin_management_task(id,insight_id,title,evidence,action_path,owner_id,owner_name,due_date,status,result_note,version,created_by,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,'PENDING','',0,?,?,?)",
                id,insightId,insight.get("title"),insight.get("evidence"),insight.get("action_path"),ownerId,ownerName,due,actor,now,now);
        db.update("UPDATE admin_insight SET decision='ACCEPTED',updated_at=? WHERE id=?",now,insightId);
        db.update("INSERT INTO admin_task_event(task_id,actor_id,state,note,created_at) VALUES(?,?,'PENDING','创建任务',?)",id,actor,now);
        return queryTasks("SELECT * FROM admin_management_task WHERE id=?",id).stream().findFirst().orElseThrow();
    }
    @Transactional
    public void reject(String id) {
        int rows=db.update("UPDATE admin_insight SET decision='REJECTED',updated_at=? WHERE id=? AND decision='PENDING'",LocalDateTime.now(),id);
        if(rows!=1) throw new BusinessException(409,"建议已处理或不存在，请刷新");
    }
    public static boolean canTransition(String from,String to) {
        return switch(from) {
            case "PENDING" -> Set.of("IN_PROGRESS","CANCELLED").contains(to);
            case "IN_PROGRESS" -> Set.of("REVIEW","CANCELLED").contains(to);
            case "REVIEW" -> Set.of("COMPLETED","IN_PROGRESS").contains(to);
            default -> false;
        };
    }
    @Transactional
    public void transition(String id,long version,String target,String note,long actor) {
        var task=queryTasks("SELECT * FROM admin_management_task WHERE id=?",id).stream().findFirst().orElseThrow(()->new BusinessException(404,"任务不存在"));
        if(target==null || !canTransition(task.status(),target)) throw new BusinessException("任务状态变更无效");
        if(note==null) note="";
        if(note.length()>2000 || (Set.of("REVIEW","COMPLETED","CANCELLED").contains(target)&&note.isBlank())) throw new BusinessException("请填写处理结果（不超过2000字）");
        var now=LocalDateTime.now();
        if(db.update("UPDATE admin_management_task SET status=?,result_note=?,version=version+1,updated_at=? WHERE id=? AND version=?",target,note,now,id,version)!=1)
            throw new BusinessException(409,"任务已被其他管理员修改，请刷新");
        db.update("INSERT INTO admin_task_event(task_id,actor_id,state,note,created_at) VALUES(?,?,?,?,?)",id,actor,target,note,now);
    }
    public List<Map<String,Object>> events(String id) {
        return db.queryForList("SELECT actor_id actorId,state,note,created_at createdAt FROM admin_task_event WHERE task_id=? ORDER BY id",id);
    }
    public Scene scene(String scene) {
        return db.query("SELECT * FROM admin_ai_scene WHERE scene=?",(r,n)->new Scene(r.getString("scene"),r.getBoolean("enabled"),r.getString("instruction"),r.getLong("revision")),scene)
                .stream().findFirst().orElse(new Scene(scene,false,"",0));
    }
    @Transactional
    public Scene saveScene(Scene config,long actor) {
        if(config.instruction()==null || config.instruction().length()>2000) throw new BusinessException("场景说明最多2000字");
        db.update("INSERT INTO admin_ai_scene(scene,enabled,instruction,revision,updated_by,updated_at) VALUES(?,FALSE,'',0,?,?) ON DUPLICATE KEY UPDATE scene=scene",config.scene(),actor,LocalDateTime.now());
        if(db.update("UPDATE admin_ai_scene SET enabled=?,instruction=?,revision=revision+1,updated_by=?,updated_at=? WHERE scene=? AND revision=?",config.enabled(),config.instruction(),actor,LocalDateTime.now(),config.scene(),config.revision())!=1)
            throw new BusinessException(409,"配置已变化，请刷新后重试");
        return scene(config.scene());
    }
}
