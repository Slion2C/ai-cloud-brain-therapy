package com.cloudbrain.training;

import com.cloudbrain.common.BusinessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import java.util.*;

/**
 * Read-only view of one outpatient visit for building a staged case. Patient, visit and consultation tables belong
 * to other services, so this reads the shared database directly and never writes. Identifiers (name, phone,
 * username, visit number) are returned only so the privacy guard can hash them; they are never stored in plain text.
 */
@Component
public class TrainingVisitReader {
    public record SourceVisit(Long registrationId, String patientName, Integer age, String gender,
            java.time.LocalDate visitDate, String departmentName, String status,
            boolean triageReady, boolean consultationReady, int examCount, int confirmedExamCount,
            int labCount, int completedLabCount, List<String> missingStages) {
        public boolean ready() { return missingStages == null || missingStages.isEmpty(); }
    }
    public record Identifiers(String name, String phone, String username, String registrationNo) {}
    public record Consult(String chiefComplaint, String presentIllness, String pastHistory, String physicalExam, String initialDiagnosis) {}
    public record OrderRef(Long orderId, Long itemId, String itemName) {}
    public record LabRef(Long orderId, Long itemId, String itemName, String snapshotJson) {}
    public record DictItem(Long id, String name, String category) {}
    public record Visit(Integer age, String gender, String allergyHistory, Identifiers identifiers, Consult consult,
            List<OrderRef> examOrders, List<LabRef> labOrders, List<DictItem> examItems, List<DictItem> labItems,
            Long patientId, Long registrationId, String triageSummary) {
        public Visit(Integer age, String gender, String allergyHistory, Identifiers identifiers, Consult consult,
                     List<OrderRef> examOrders, List<LabRef> labOrders, List<DictItem> examItems, List<DictItem> labItems) {
            this(age, gender, allergyHistory, identifiers, consult, examOrders, labOrders, examItems, labItems, null, null, null);
        }
    }

    private final JdbcTemplate jdbc;
    public TrainingVisitReader(JdbcTemplate jdbc) { this.jdbc=jdbc; }

    /** Authorization check used before starting or retrying a capture.  The paged
     * source list is for display and must not be used as the security boundary. */
    public boolean ownsCompletedVisit(Long linkedDoctorId, Long registrationId) {
        if (linkedDoctorId == null || registrationId == null) return false;
        Integer count = jdbc.queryForObject(
                "select count(*) from registration where id=? and doctor_id=? and status='COMPLETED'",
                Integer.class, registrationId, linkedDoctorId);
        return count != null && count > 0;
    }
    /** Serializes capture creation and retry across service instances on the
     * registration row. Called only inside the capture write transaction. */
    public boolean lockCompletedVisit(Long linkedDoctorId, Long registrationId) {
        return !jdbc.query("select id from registration where id=? and doctor_id=? and status='COMPLETED' for update",
                (rs, i) -> rs.getLong(1), registrationId, linkedDoctorId).isEmpty();
    }

    /** Completed outpatient visits assigned to the linked clinic doctor. No source ids are exposed to students. */
    public List<SourceVisit> sourceVisits(Long linkedDoctorId, String keyword, java.time.LocalDate from,
                                          java.time.LocalDate to, int page, int size) {
        return sourceVisits(linkedDoctorId,keyword,from,to,page,size,null,"ALL");
    }
    public List<SourceVisit> sourceVisits(Long linkedDoctorId,String keyword,java.time.LocalDate from,java.time.LocalDate to,int page,int size,String completion) {
        return sourceVisits(linkedDoctorId,keyword,from,to,page,size,null,completion);
    }
    public Optional<SourceVisit> sourceVisit(Long linkedDoctorId, Long registrationId) {
        return sourceVisits(linkedDoctorId,null,null,null,0,1,registrationId,"ALL").stream().findFirst();
    }
    private List<SourceVisit> sourceVisits(Long linkedDoctorId, String keyword, java.time.LocalDate from,
                                          java.time.LocalDate to, int page, int size, Long registrationId,String completion) {
        if (linkedDoctorId == null) return List.of();
        int safePage = Math.max(0, page), safeSize = Math.min(100, Math.max(1, size));
        StringBuilder sql = new StringBuilder("""
                select r.id,p.name,p.age,p.gender,r.visit_date,coalesce(d.name,''),r.status,
                  case when exists(select 1 from triage_result t where t.id=r.triage_result_id and t.patient_id=r.patient_id) then 1 else 0 end,
                  case when exists(select 1 from consultation_record cr where cr.registration_id=r.id)
                             or exists(select 1 from medical_record mr where mr.registration_id=r.id and mr.doctor_confirmed=1) then 1 else 0 end,
                  (select count(*) from exam_order eo where eo.registration_id=r.id and eo.status<>'CANCELLED'),
                  (select count(*) from exam_order eo where eo.registration_id=r.id and eo.status<>'CANCELLED'
                    and exists(select 1 from exam_ai_task et where et.order_id=eo.id and et.kind='ANALYSIS'
                      and et.status='SUCCEEDED' and et.confirmed_json is not null and et.confirmed_version>0)),
                  (select count(*) from lab_order lo where lo.registration_id=r.id and lo.status<>'CANCELLED'),
                  (select count(*) from lab_order lo where lo.registration_id=r.id and lo.status='COMPLETED'
                    and exists(select 1 from lab_result lr where lr.lab_order_id=lo.id and lr.snapshot_json is not null))
                from registration r join patient p on p.id=r.patient_id
                  left join department d on d.id=r.department_id
                where r.doctor_id=? and r.status='COMPLETED'
                """);
        List<Object> args = new ArrayList<>(); args.add(linkedDoctorId);
        if(registrationId!=null) { sql.append(" and r.id=?"); args.add(registrationId); }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" and (p.name like ? or r.registration_no like ? or d.name like ?)");
            String q = "%" + keyword.strip() + "%"; args.add(q); args.add(q); args.add(q);
        }
        if (from != null) { sql.append(" and r.visit_date>=?"); args.add(from); }
        if (to != null) { sql.append(" and r.visit_date<=?"); args.add(to); }
        // Filter before LIMIT so pages stay full when filtering complete/incomplete flows.
        String complete="""
          exists(select 1 from triage_result t where t.id=r.triage_result_id and t.patient_id=r.patient_id)
          and (exists(select 1 from consultation_record cr where cr.registration_id=r.id)
               or exists(select 1 from medical_record mr where mr.registration_id=r.id and mr.doctor_confirmed=1))
          and exists(select 1 from exam_order eo join exam_ai_task et on et.order_id=eo.id
               where eo.registration_id=r.id and eo.status<>'CANCELLED' and et.kind='ANALYSIS'
               and et.status='SUCCEEDED' and et.confirmed_json is not null and et.confirmed_version>0)
          and exists(select 1 from lab_order lo join lab_result lr on lr.lab_order_id=lo.id
               where lo.registration_id=r.id and lo.status='COMPLETED' and lr.snapshot_json is not null)
          """;
        if("READY".equals(completion)) sql.append(" and (").append(complete).append(")");
        if("MISSING".equals(completion)) sql.append(" and not (").append(complete).append(")");
        sql.append(" order by r.visit_date desc,r.id desc limit ? offset ?"); args.add(safeSize); args.add(safePage * safeSize);
        return jdbc.query(sql.toString(), (rs,i) -> {
            boolean triage = rs.getBoolean(8), consult = rs.getBoolean(9);
            int exams = rs.getInt(10), confirmedExams = rs.getInt(11), labs = rs.getInt(12), completedLabs = rs.getInt(13);
            List<String> missing = new ArrayList<>();
            if (!triage) missing.add("AI分诊");
            if (!consult) missing.add("医生问诊");
            if (confirmedExams == 0) {
                missing.add(exams == 0 ? "影像检查" : "已确认影像");
            }
            if (completedLabs == 0) {
                missing.add(labs == 0 ? "检验结果" : "已完成检验");
            }
            return new SourceVisit(rs.getLong(1),rs.getString(2),rs.getObject(3)==null?null:rs.getInt(3),rs.getString(4),
                    rs.getObject(5, java.time.LocalDate.class),rs.getString(6),rs.getString(7),triage,consult,exams,confirmedExams,labs,completedLabs,List.copyOf(missing));
        }, args.toArray());
    }

    public Visit read(Long registrationId) {
        List<Object[]> reg=jdbc.query("select r.registration_no, p.name, p.phone, p.username, p.age, p.gender, p.allergy_history, p.past_history, p.id, "
                + "case when t.id is null then null else concat_ws('；', concat('推荐科室：',coalesce(t.recommended_department,'')), concat('风险等级：',coalesce(t.risk_level,'')), coalesce(t.reason,'')) end "
                + "from registration r join patient p on p.id=r.patient_id left join triage_result t on t.id=r.triage_result_id and t.patient_id=r.patient_id "
                + "where r.id=?",
                (rs,i) -> new Object[]{rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),
                        rs.getObject(5)==null?null:rs.getInt(5),rs.getString(6),rs.getString(7),rs.getString(8),
                        rs.getLong(9),rs.getString(10)},registrationId);
        if(reg.isEmpty()) throw new BusinessException("挂号记录不存在");
        Object[] r=reg.get(0);
        Identifiers ids=new Identifiers((String)r[1],(String)r[2],(String)r[3],(String)r[0]);
        // The doctor-confirmed medical record wins field by field; the consultation record fills the gaps.
        List<Consult> records=jdbc.query("select chief_complaint, present_illness, past_history, physical_exam, diagnosis from medical_record "
                + "where registration_id=? and doctor_confirmed=1 order by id desc limit 1",(rs,i) -> consult(rs),registrationId);
        List<Consult> consults=jdbc.query("select chief_complaint, present_illness, past_history, physical_exam, initial_diagnosis from consultation_record "
                + "where registration_id=? order by id desc limit 1",(rs,i) -> consult(rs),registrationId);
        if(records.isEmpty() && consults.isEmpty()) throw new BusinessException("该次挂号没有问诊记录或病历，不能生成分阶段案例");
        Consult m=records.isEmpty()?null:records.get(0), c=consults.isEmpty()?null:consults.get(0);
        Consult merged=new Consult(pick(m,c,Consult::chiefComplaint),pick(m,c,Consult::presentIllness),
                first(pick(m,c,Consult::pastHistory),(String)r[7]),pick(m,c,Consult::physicalExam),pick(m,c,Consult::initialDiagnosis));
        List<OrderRef> exams=jdbc.query("select o.id, o.exam_item_id, i.name from exam_order o left join exam_item i on i.id=o.exam_item_id "
                + "where o.registration_id=? and o.status<>'CANCELLED' order by o.id",
                (rs,i) -> new OrderRef(rs.getLong(1),rs.getLong(2),rs.getString(3)),registrationId);
        List<LabRef> labs=jdbc.query("select o.id, o.lab_item_id, i.name, (select lr.snapshot_json from lab_result lr where lr.lab_order_id=o.id "
                + "and lr.snapshot_json is not null and o.status='COMPLETED' order by lr.id desc limit 1) from lab_order o left join lab_item i on i.id=o.lab_item_id "
                + "where o.registration_id=? and o.status<>'CANCELLED' order by o.id",
                (rs,i) -> new LabRef(rs.getLong(1),rs.getLong(2),rs.getString(3),rs.getString(4)),registrationId);
        List<DictItem> examItems=jdbc.query("select id, name, category from exam_item where enabled=1 order by category, id",
                (rs,i) -> new DictItem(rs.getLong(1),rs.getString(2),rs.getString(3)));
        List<DictItem> labItems=jdbc.query("select id, name, category from lab_item where enabled=1 order by category, id",
                (rs,i) -> new DictItem(rs.getLong(1),rs.getString(2),rs.getString(3)));
        return new Visit((Integer)r[4],(String)r[5],(String)r[6],ids,merged,exams,labs,examItems,labItems,
                ((Number)r[8]).longValue(), registrationId, (String)r[9]);
    }

    private static Consult consult(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Consult(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5));
    }
    private static String pick(Consult preferred,Consult fallback,java.util.function.Function<Consult,String> f) {
        return first(preferred==null?null:f.apply(preferred),fallback==null?null:f.apply(fallback));
    }
    private static String first(String a,String b) { return a!=null && !a.isBlank()?a.strip():b==null||b.isBlank()?null:b.strip(); }
}
