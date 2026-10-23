package com.cloudbrain.bodymarker.controller;
import com.cloudbrain.bodymarker.service.BodyAnatomyCatalog;
import com.cloudbrain.common.Result;
import org.springframework.web.bind.annotation.*;
import java.util.List;
@RestController
@RequestMapping("/api/body-anatomy")
public class BodyAnatomyController {
    private final BodyAnatomyCatalog catalog;
    public BodyAnatomyController(BodyAnatomyCatalog catalog){this.catalog=catalog;}
    @GetMapping("/catalog") public Result<List<BodyAnatomyCatalog.Part>> list(){return Result.success(catalog.list());}
}
