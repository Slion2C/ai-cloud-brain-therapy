package com.cloudbrain.admin.intelligence;

import com.cloudbrain.admin.service.*;
import com.cloudbrain.common.*;
import com.cloudbrain.common.internal.client.AdminIntelligenceClient;
import org.springframework.web.bind.annotation.*;
import java.time.*;
import java.util.*;

@RestController
@RequestMapping("/api/admin/intelligence")
public class ManagementIntelligenceController {
    private final CurrentAdminService auth;
    private final AdminFacadeService data;
    private final ManagementStore store;
    private final ManagementIntelligenceService service;
    public ManagementIntelligenceController(CurrentAdminService auth,AdminFacadeService data,ManagementStore store,ManagementIntelligenceService service) {
        this.auth=auth;this.data=data;this.store=store;this.service=service;
    }
    @PostMapping("/report")
    public Result<ManagementIntelligenceService.Report> report(@RequestHeader("Authorization") String token,@RequestBody ManagementIntelligenceService.Scope scope) {
        auth.requireAdmin(token);return Result.success(service.report(scope));
    }
    public record ExplainRequest(ManagementIntelligenceService.Scope scope,String question) {}
    @PostMapping("/explain")
    public Result<AdminIntelligenceClient.Answer> explain(@RequestHeader("Authorization") String token,@RequestBody ExplainRequest request) {
        auth.requireAdmin(token);return Result.success(service.explain(request.scope(),request.question()));
    }
    @GetMapping("/insights")
    public Result<?> insights(@RequestHeader("Authorization") String token) { auth.requireAdmin(token);return Result.success(store.insights()); }
    @PostMapping("/insights/{id}/reject")
    public Result<?> reject(@RequestHeader("Authorization") String token,@PathVariable String id) { auth.requireAdmin(token);store.reject(id);return Result.success(Map.of("rejected",true)); }
    @GetMapping("/tasks")
    public Result<?> tasks(@RequestHeader("Authorization") String token) { auth.requireAdmin(token);return Result.success(store.tasks()); }
    public record TaskOwner(Long adminAccountId, String name, String username, boolean enabled) {}
    @GetMapping("/task-owners")
    public Result<List<TaskOwner>> taskOwners(@RequestHeader("Authorization") String token) {
        auth.requireAdmin(token);
        return Result.success(data.adminAccounts().stream()
                .filter(account -> Boolean.TRUE.equals(account.enabled()))
                .map(account -> new TaskOwner(account.adminAccountId(), account.name(), account.username(), true))
                .toList());
    }
    public record CreateTask(String insightId,Long ownerId,LocalDate dueDate) {}
    @PostMapping("/tasks")
    public Result<?> create(@RequestHeader("Authorization") String token,@RequestBody CreateTask request) {
        var actor=auth.requireAdmin(token);
        var owner=data.adminAccounts().stream().filter(a->a.adminAccountId().equals(request.ownerId())&&Boolean.TRUE.equals(a.enabled())).findFirst().orElseThrow(()->new BusinessException("请选择有效管理员"));
        return Result.success(store.createTask(request.insightId(),owner.adminAccountId(),owner.name(),request.dueDate(),actor.adminAccountId()));
    }
    public record Transition(long version,String status,String note) {}
    @PostMapping("/tasks/{id}/transition")
    public Result<?> transition(@RequestHeader("Authorization") String token,@PathVariable String id,@RequestBody Transition request) {
        var actor=auth.requireAdmin(token);store.transition(id,request.version(),request.status(),request.note(),actor.adminAccountId());return Result.success(Map.of("updated",true));
    }
    @GetMapping("/tasks/{id}/events")
    public Result<?> events(@RequestHeader("Authorization") String token,@PathVariable String id) {auth.requireAdmin(token);return Result.success(store.events(id));}
    @GetMapping("/scenes")
    public Result<?> scenes(@RequestHeader("Authorization") String token) {auth.requireAdmin(token);return Result.success(ManagementIntelligenceService.SCENES.stream().map(store::scene).toList());}
    @PostMapping("/scenes")
    public Result<?> scene(@RequestHeader("Authorization") String token,@RequestBody ManagementStore.Scene config) {
        var actor=auth.requireAdmin(token);
        if(config.scene()==null || !ManagementIntelligenceService.SCENES.contains(config.scene())) throw new BusinessException("未知场景");
        return Result.success(store.saveScene(config,actor.adminAccountId()));
    }
    @GetMapping("/monitoring")
    public Result<?> monitoring(@RequestHeader("Authorization") String token,@RequestParam LocalDate startDate,@RequestParam LocalDate endDate,@RequestParam(required=false) String scene) {
        auth.requireAdmin(token);ManagementIntelligenceService.validate(new ManagementIntelligenceService.Scope("OVERVIEW",startDate,endDate,null));
        return Result.success(service.monitoring(startDate,endDate,scene));
    }
    @GetMapping("/outcomes")
    public Result<?> outcomes(@RequestHeader("Authorization") String token) {
        auth.requireAdmin(token);var insights=store.insights();var tasks=store.tasks();
        long accepted=insights.stream().filter(i->"ACCEPTED".equals(i.decision())).count();long rejected=insights.stream().filter(i->"REJECTED".equals(i.decision())).count();
        long completed=tasks.stream().filter(t->"COMPLETED".equals(t.status())).count();
        var result=new LinkedHashMap<String,Object>();result.put("suggestions",insights.size());result.put("accepted",accepted);result.put("rejected",rejected);
        result.put("adoptionRate",accepted+rejected==0?null:100.0*accepted/(accepted+rejected));result.put("tasks",tasks.size());result.put("completed",completed);
        result.put("completionRate",tasks.isEmpty()?null:100.0*completed/tasks.size());result.put("note","统计最近500条建议与任务；采纳率=已采纳/已决定，完成率=已完成/任务总数。无工时基线与费用数据。");return Result.success(result);
    }
}
