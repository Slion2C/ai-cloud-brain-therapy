package com.cloudbrain.admin.intelligence;

import com.cloudbrain.admin.service.AdminFacadeService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class ManagementIntelligenceService {
    public static final List<String> SCENES=List.of("OVERVIEW","SCHEDULES","DRUGS","PRESCRIPTIONS","VISITS");
    private static final long MATERIAL_INCOMPLETE_VISITS = 5;
    private final AdminFacadeService data;
    private final ManagementStore store;
    private final AdminIntelligenceClient ai;
    private final ObjectMapper json;
    public ManagementIntelligenceService(AdminFacadeService data,ManagementStore store,AdminIntelligenceClient ai,ObjectMapper json) {
        this.data=data;this.store=store;this.ai=ai;this.json=json;
    }
    public record Scope(String scene, LocalDate startDate, LocalDate endDate, Long departmentId) {}
    public record Report(String scene,LocalDate startDate,LocalDate endDate,Long departmentId,LocalDateTime generatedAt,
                         Map<String,Object> facts,List<String> limitations,List<ManagementStore.Insight> insights) {}
    public record ForecastPoint(LocalDate date,long value) {}
    public record Forecast(String status,String message,List<ForecastPoint> points) {}
    public static void validate(Scope scope) {
        if(scope==null || scope.scene()==null || !SCENES.contains(scope.scene())) throw new BusinessException("未知分析场景");
        if(scope.startDate()==null || scope.endDate()==null || scope.startDate().isAfter(scope.endDate()) ||
                ChronoUnit.DAYS.between(scope.startDate(),scope.endDate())>366) throw new BusinessException("请选择不超过367天的有效日期范围");
        if(scope.departmentId()!=null && scope.departmentId()<=0) throw new BusinessException("科室无效");
    }
    public Report report(Scope scope) {
        validate(scope);
        var start=scope.startDate();var end=scope.endDate();var dept=scope.departmentId();
        Map<String,Object> facts=new LinkedHashMap<>();var limits=new ArrayList<String>();var ids=new HashSet<String>();
        switch(scope.scene()) {
            case "OVERVIEW" -> {
                var overview=data.statisticsOverview(start,end,dept,null);facts.put("overview",overview);
                var pharmacy=data.pharmacyStatistics(start,end,null,null);facts.put("pharmacy",pharmacy);
                facts.put("trend",data.visitTrend(start,end,dept,null,"DAY"));
                long incompleteVisits = Math.max(0, overview.visitCount() - overview.completedVisitCount());
                if(incompleteVisits >= MATERIAL_INCOMPLETE_VISITS) finding(scope,ids,"uncompleted","核查未完成就诊情况",
                        "统计范围内挂号"+overview.visitCount()+"人次，已完成"+overview.completedVisitCount()+"人次，未完成"+incompleteVisits+"人次。未完成不等于候诊或积压。","/statistics/visits");
                if(overview.highRiskCount()>0) finding(scope,ids,"risk","复核高风险处方", "已有审方统计中高风险处方"+overview.highRiskCount()+"张，需专业人员复核。","/statistics/prescriptions");
                if(pharmacy.inventoryWarningCount()>0) finding(scope,ids,"stock","核查低库存药品", "全院库存预警"+pharmacy.inventoryWarningCount()+"项，近效期"+pharmacy.nearExpireBatchCount()+"批。","/drugs");
                limits.add("药房库存为全院当前快照；门诊统计按就诊日期，处方按开立日期。未完成记录不代表全部在候诊。");
            }
            case "DRUGS" -> {
                var drugs=data.drugs();facts.put("pharmacy",data.pharmacyStatistics(start,end,null,null));
                var warnings=drugs.stream().filter(drug->Boolean.TRUE.equals(drug.enabled()) && drug.stockQuantity()!=null && drug.warningThreshold()!=null && drug.stockQuantity()<=drug.warningThreshold())
                        .sorted(Comparator.comparing(d->d.stockQuantity())).toList();
                facts.put("drugCount",drugs.size());facts.put("warningDrugCount",warnings.size());facts.put("warningDrugSample",warnings.stream().limit(30).toList());
                if(!warnings.isEmpty()) {
                    String sample = warnings.stream().limit(5)
                            .map(drug -> drug.drugName()+"（"+drug.stockQuantity()+"/"+drug.warningThreshold()+"）")
                            .reduce((a,b)->a+"、"+b).orElse("");
                    finding(scope,ids,"stock-risk","核查药品库存风险",
                            "当前有"+warnings.size()+"项启用药品达到库存预警阈值。重点项："+sample+"。缺少同单位净消耗与采购周期，不能据此自动计算补货量。","/drugs");
                }
                limits.add("药品库存为全院当前快照。尚缺采购提前期、同单位净消耗及安全库存，暂不计算可支持天数或补货数量。");
                limits.add("库存只按业务主题汇总为一条待确认建议；具体药品明细和补货动作在药品页面处理。");
            }
            case "PRESCRIPTIONS" -> {
                var stats=data.prescriptionStatistics(start,end,dept,null);facts.put("prescriptions",stats);
                facts.put("riskChart",data.prescriptionRiskChart(start,end,dept,null));
                if(stats.highRiskCount()>0) finding(scope,ids,"risk","复核高风险处方", "所选范围处方"+stats.prescriptionCount()+"张，其中高风险"+stats.highRiskCount()+"张。风险以原审方结果为准。","/statistics/prescriptions");
                limits.add("风险统计不代表最终医学判断；没有原审方明细时不归因具体药物或患者。");
            }
            case "SCHEDULES" -> {
                var departments=data.departments();
                String deptName=dept==null?null:departments.stream().filter(d->d.departmentId().equals(dept)).map(d->d.name()).findFirst().orElseThrow(()->new BusinessException("科室不存在"));
                var schedules=data.schedules(null,start,end).stream().filter(s->deptName==null || deptName.equals(s.departmentName())).toList();
                facts.put("scheduleCount",schedules.size());
                facts.put("enabledScheduleCount",schedules.stream().filter(s->Boolean.TRUE.equals(s.enabled())).count());
                long quota=schedules.stream().filter(s->Boolean.TRUE.equals(s.enabled())).mapToLong(s->s.totalQuota()==null?0:s.totalQuota()).sum();
                long left=schedules.stream().filter(s->Boolean.TRUE.equals(s.enabled())).mapToLong(s->s.leftQuota()==null?0:s.leftQuota()).sum();
                facts.put("capacity",quota);facts.put("booked",Math.max(0,quota-left));
                if(quota>0 && left==0) finding(scope,ids,"capacity","核查排班号源覆盖", "所选范围启用排班总号源"+quota+"，剩余0。核查医生可用时间后再调整。","/schedules");
                limits.add("仅分析现有排班和号源。医生可用时间与工时约束尚不完整，不能自动生成或发布可靠排班；请在原排班表审核调整。");
            }
            case "VISITS" -> {
                facts.put("trend",data.visitTrend(start,end,dept,null,"DAY"));
                var anchor=end.isBefore(LocalDate.now())?end:LocalDate.now().minusDays(1);
                var history=data.visitTrend(anchor.minusDays(55),anchor,dept,null,"DAY");
                facts.put("forecast",forecast(history,anchor));
                limits.add("预测为最近八周同星期均值，仅作需求参考，不推断因果；未来七天从历史截止日之后起算。");
            }
        }
        return new Report(scope.scene(),start,end,dept,LocalDateTime.now(),facts,limits,
                store.insights(ids));
    }
    private void finding(Scope scope,Set<String> ids,String key,String title,String evidence,String path) {
        String raw=scope.scene()+":"+scope.startDate()+":"+scope.endDate()+":"+scope.departmentId()+":"+key;
        String id=UUID.nameUUIDFromBytes(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();ids.add(id);
        store.record(id,scope.scene(),title,scope.startDate()+" 至 "+scope.endDate()+"；"+evidence,path);
    }
    public static Forecast forecast(RegistrationInternalClient.VisitTrendStatistics history,LocalDate end) {
        var series=history.series().stream().filter(s->s.name().contains("挂号")).findFirst();
        Map<LocalDate,Long> values=new HashMap<>();
        if(series.isPresent()) for(int i=0;i<history.labels().size() && i<series.get().data().size();i++)
            values.put(LocalDate.parse(history.labels().get(i)),series.get().data().get(i));
        for(int i=0;i<56;i++) if(!values.containsKey(end.minusDays(i)) || values.get(end.minusDays(i))==null)
            return new Forecast("INSUFFICIENT_DATA","需要连续八周完整日统计；缺失日期不能当作零业务量。",List.of());
        var points=new ArrayList<ForecastPoint>();
        for(int day=1;day<=7;day++) { var date=end.plusDays(day);double sum=0;
            for(int week=1;week<=8;week++) sum+=values.get(date.minusWeeks(week));
            points.add(new ForecastPoint(date,Math.round(sum/8)));
        }
        return new Forecast("AVAILABLE","最近八周同星期均值（未经因果推断）",points);
    }
    public AdminIntelligenceClient.Answer explain(Scope scope,String question) {
        validate(scope);
        if(question==null || question.isBlank() || question.length()>2000) throw new BusinessException("请输入2000字以内的问题");
        var config=store.scene(scope.scene());
        if(!config.enabled()) return new AdminIntelligenceClient.Answer("此场景尚未启用 AI，请在 AI 应用配置中启用。",false,null,"DISABLED");
        var report=report(scope);
        try {
            // Pass aggregate evidence only; schedules/drug names are operational data, not patient records.
            String evidence=json.writeValueAsString(Map.of("facts",report.facts(),"limitations",report.limitations(),"startDate",scope.startDate(),"endDate",scope.endDate()));
            return ai.explain(new AdminIntelligenceClient.Request(scope.scene(),evidence,question,config.instruction()));
        } catch(Exception error) { return new AdminIntelligenceClient.Answer("AI 服务暂不可用，基础统计和业务操作仍可使用。",false,null,"UNAVAILABLE"); }
    }
    public Map<String,Object> monitoring(LocalDate start,LocalDate end,String scene) {
        var logs=data.aiLogs().stream().filter(l->l.createdAt()!=null && !l.createdAt().toLocalDate().isBefore(start) && !l.createdAt().toLocalDate().isAfter(end))
                .filter(l->scene==null || scene.isBlank() || scene.equals(l.scene())).toList();
        var real=logs.stream().filter(l->!Boolean.TRUE.equals(l.mockUsed())).toList();
        var duration=real.stream().map(AiInternalClient.AiCallLogSummary::elapsedMs).filter(Objects::nonNull).sorted().toList();
        long success=real.stream().filter(l->l.errorMessage()==null || l.errorMessage().isBlank()).count();
        var result=new LinkedHashMap<String,Object>();result.put("total",logs.size());result.put("realCount",real.size());result.put("mockCount",logs.size()-real.size());
        result.put("successRate",real.isEmpty()?null:100.0*success/real.size());result.put("p95Millis",duration.isEmpty()?null:duration.get((int)Math.ceil(duration.size()*.95)-1));
        result.put("averageMillis",duration.stream().mapToLong(Long::longValue).average().isPresent()?duration.stream().mapToLong(Long::longValue).average().getAsDouble():null);
        result.put("cost",null);result.put("logs",logs);result.put("note","按返回日志记录统计，真实与模拟分开；底层模型与业务场景可能分别记录。费用尚未采集。");return result;
    }
}
