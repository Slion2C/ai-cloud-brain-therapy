package com.cloudbrain.ai.management;
import com.cloudbrain.common.Result;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/internal/ai/admin/knowledge-updates")
public class KnowledgeUpdateController {
    private final KnowledgeUpdateService service;
    public KnowledgeUpdateController(KnowledgeUpdateService service){this.service=service;}
    @GetMapping public Result<?> overview(){return Result.success(service.overview());}
    public record Create(KnowledgeUpdateService.SourceRequest source,long actor){}
    @PostMapping("/sources") public Result<?> create(@RequestBody Create r){service.create(r.source(),r.actor());return Result.success(Map.of("saved",true));}
    public record Enable(boolean enabled){}
    @PostMapping("/sources/{id}/status") public Result<?> enable(@PathVariable String id,@RequestBody Enable r){service.enable(id,r.enabled());return Result.success(Map.of("saved",true));}
    @PostMapping("/sources/{id}/check") public Result<?> check(@PathVariable String id){service.check(id);return Result.success(Map.of("checked",true));}
    @GetMapping("/candidates/{id}") public Result<?> detail(@PathVariable String id){return Result.success(service.detail(id));}
    public record Review(boolean approve,String note,long actor){}
    @PostMapping("/candidates/{id}/review") public Result<?> review(@PathVariable String id,@RequestBody Review r){service.review(id,r.approve(),r.note(),r.actor());return Result.success(Map.of("reviewed",true));}
}
