package com.cloudbrain.examai;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import com.cloudbrain.common.examai.ExamAiContracts.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Map;

@RestController
@RequestMapping("/internal/ai/exam")
public class ExamAiInternalController {
    private static final Logger log = LoggerFactory.getLogger(ExamAiInternalController.class);
    private final ExamAiService service;
    private final ObjectMapper mapper;
    public ExamAiInternalController(ExamAiService service, ObjectMapper mapper) { this.service = service; this.mapper = mapper; }
    @PostMapping("/analyze") public Result<AnalysisResult> analyze(@RequestBody AnalysisRequest request) { return Result.success(service.analyze(request)); }

    /**
     * NDJSON: zero or more {"type":"progress","receivedTokens":n} lines, then exactly one "result" or "error" line.
     * Partial model text is never sent; "result" carries only fully validated findings.
     */
    @PostMapping(path = "/analyze/stream", produces = "application/x-ndjson")
    public StreamingResponseBody analyzeStream(@RequestBody AnalysisRequest request) {
        return out -> {
            Object last;
            try {
                last = Map.of("type", "result", "data", service.analyze(request, tokens -> write(out, Map.of("type", "progress", "receivedTokens", tokens))));
            } catch (BusinessException e) {
                last = Map.of("type", "error", "code", e.getCode(), "message", com.cloudbrain.common.security.SensitiveDataRedactor.redact(e.getMessage()));
            } catch (RuntimeException e) {
                log.error("Exam analysis stream failed: type={}, message={}",
                        e.getClass().getName(), com.cloudbrain.common.security.SensitiveDataRedactor.redact(e.getMessage()));
                last = Map.of("type", "error", "code", 500, "message", "资料识别失败，请稍后重试；可继续手工填写");
            }
            write(out, last);
        };
    }
    @PostMapping("/report") public Result<ReportResult> report(@RequestBody ReportRequest request) { return Result.success(service.report(request)); }

    private void write(OutputStream out, Object line) {
        try {
            out.write(mapper.writeValueAsBytes(line));
            out.write('\n');
            out.flush();
        } catch (IOException e) {
            // Caller disconnected. The bounded model call finishes on its own; nothing else reads this stream.
            log.debug("Exam analysis stream caller disconnected");
        }
    }
}
