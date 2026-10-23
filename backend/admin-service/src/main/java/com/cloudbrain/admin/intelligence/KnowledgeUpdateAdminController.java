package com.cloudbrain.admin.intelligence;
import com.cloudbrain.admin.service.CurrentAdminService;
import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.client.AdminIntelligenceClient;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/intelligence/knowledge-updates")
public class KnowledgeUpdateAdminController {
    private final CurrentAdminService auth;private final AdminIntelligenceClient ai;
    public KnowledgeUpdateAdminController(CurrentAdminService auth,AdminIntelligenceClient ai){this.auth=auth;this.ai=ai;}
    @GetMapping public Result<?> overview(@RequestHeader("Authorization")String token){auth.requireAdmin(token);return Result.success(ai.knowledge(""));}
    @PostMapping("/sources") public Result<?> create(@RequestHeader("Authorization")String token,@RequestBody Map<String,Object> source){var actor=auth.requireAdmin(token);return Result.success(ai.knowledge("/sources",Map.of("source",source,"actor",actor.adminAccountId())));}
    public record Enable(boolean enabled){}
    @PostMapping("/sources/{id}/status") public Result<?> enable(@RequestHeader("Authorization")String token,@PathVariable String id,@RequestBody Enable request){auth.requireAdmin(token);return Result.success(ai.knowledge("/sources/"+id+"/status",Map.of("enabled",request.enabled())));}
    @PostMapping("/sources/{id}/check") public Result<?> check(@RequestHeader("Authorization")String token,@PathVariable String id){auth.requireAdmin(token);return Result.success(ai.knowledge("/sources/"+id+"/check",Map.of()));}
    @GetMapping("/candidates/{id}") public Result<?> detail(@RequestHeader("Authorization")String token,@PathVariable String id){auth.requireAdmin(token);return Result.success(ai.knowledge("/candidates/"+id));}
    public record Review(boolean approve,String note){}
    @PostMapping("/candidates/{id}/review") public Result<?> review(@RequestHeader("Authorization")String token,@PathVariable String id,@RequestBody Review request){var actor=auth.requireAdmin(token);return Result.success(ai.knowledge("/candidates/"+id+"/review",Map.of("approve",request.approve(),"note",request.note()==null?"":request.note(),"actor",actor.adminAccountId())));}
}
