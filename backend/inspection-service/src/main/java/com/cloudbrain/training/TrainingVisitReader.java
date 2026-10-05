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
    public record Identifiers(String name, String phone, String username, String registrationNo) {}
    public record Consult(String chiefComplaint, String presentIllness, String pastHistory, String physicalExam, String initialDiagnosis) {}
    public record OrderRef(Long orderId, Long itemId, String itemName) {}
    public record LabRef(Long orderId, Long itemId, String itemName, String snapshotJson) {}
    public record DictItem(Long id, String name, String category) {}
    public record Visit(Integer age, String gender, String allergyHistory, Identifiers identifiers, Consult consult,
            List<OrderRef> examOrders, List<LabRef> labOrders, List<DictItem> examItems, List<DictItem> labItems,
            Long patientId, Long registrationId) {
        public Visit(Integer age, String gender, String allergyHistory, Identifiers identifiers, Consult consult,
                     List<OrderRef> examOrders, List<LabRef> labOrders, List<DictItem> examItems, List<DictItem> labItems) {
            this(age, gender, allergyHistory, identifiers, consult, examOrders, labOrders, examItems, labItems, null, null);
        }
    }

    private final JdbcTemplate jdbc;
    public TrainingVisitReader(JdbcTemplate jdbc) { this.jdbc=jdbc; }

    public Visit read(Long registrationId) {
        List<Object[]> reg=jdbc.query("select r.registration_no, p.name, p.phone, p.username, p.age, p.gender, p.allergy_history, p.past_history, p.id "
                + "from registration r join patient p on p.id=r.patient_id where r.id=?",
                (rs,i) -> new Object[]{rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),
                        rs.getObject(5)==null?null:rs.getInt(5),rs.getString(6),rs.getString(7),rs.getString(8),rs.getLong(9)},registrationId);
        if(reg.isEmpty()) throw new BusinessException("挂号记录不存在");
        Object[] r=reg.get(0);
        Identifiers ids=new Identifiers((String)r[1],(String)r[2],(String)r[3],(String)r[0]);
        // The doctor-confirmed medical record wins field by field; the consultation record fills the gaps.
        List<Consult> records=jdbc.query("select chief_complaint, present_illness, past_history, physical_exam, diagnosis from medical_record "
                + "where registration_id=? order by id desc limit 1",(rs,i) -> consult(rs),registrationId);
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
                + "and lr.snapshot_json is not null order by lr.id desc limit 1) from lab_order o left join lab_item i on i.id=o.lab_item_id "
                + "where o.registration_id=? and o.status<>'CANCELLED' order by o.id",
                (rs,i) -> new LabRef(rs.getLong(1),rs.getLong(2),rs.getString(3),rs.getString(4)),registrationId);
        List<DictItem> examItems=jdbc.query("select id, name, category from exam_item where enabled=1 order by category, id",
                (rs,i) -> new DictItem(rs.getLong(1),rs.getString(2),rs.getString(3)));
        List<DictItem> labItems=jdbc.query("select id, name, category from lab_item where enabled=1 order by category, id",
                (rs,i) -> new DictItem(rs.getLong(1),rs.getString(2),rs.getString(3)));
        return new Visit((Integer)r[4],(String)r[5],(String)r[6],ids,merged,exams,labs,examItems,labItems,
                ((Number)r[8]).longValue(), registrationId);
    }

    private static Consult consult(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Consult(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5));
    }
    private static String pick(Consult preferred,Consult fallback,java.util.function.Function<Consult,String> f) {
        return first(preferred==null?null:f.apply(preferred),fallback==null?null:f.apply(fallback));
    }
    private static String first(String a,String b) { return a!=null && !a.isBlank()?a.strip():b==null||b.isBlank()?null:b.strip(); }
}
