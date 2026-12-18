package com.example.agentic.web;

import com.example.agentic.engine.AuditLog;
import com.example.agentic.engine.Orchestrator;
import com.example.agentic.engine.Run;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST API used by the web page (and by curl): start a run, answer, approve, watch. */
@RestController
@RequestMapping("/api/runs")
public class RunController {

    public record StartRequest(String text, String mode, List<String> faults) {}
    public record AnswerRequest(String question, String option, String by) {}
    public record DecisionRequest(boolean approve, String by) {}
    public record ResumeRequest(String by) {}

    private final Orchestrator orchestrator;

    public RunController(Orchestrator orchestrator) {
        this.orchestrator = orchestrator;
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> start(@RequestBody StartRequest req) {
        Run run = orchestrator.start(req.text(), req.mode(), req.faults());
        return ResponseEntity.status(HttpStatus.CREATED).body(orchestrator.view(run));
    }

    @GetMapping("/{id}")
    public Map<String, Object> get(@PathVariable String id) {
        return orchestrator.view(orchestrator.get(id));
    }

    @PostMapping("/{id}/answers")
    public Map<String, Object> answer(@PathVariable String id, @RequestBody AnswerRequest req) {
        return orchestrator.view(orchestrator.answer(id, req.question(), req.option(), req.by()));
    }

    @PostMapping("/{id}/approvals/{node}")
    public Map<String, Object> decide(@PathVariable String id, @PathVariable String node, @RequestBody DecisionRequest req) {
        return orchestrator.view(orchestrator.decide(id, node, req.approve(), req.by()));
    }

    @PostMapping("/{id}/stop")
    public Map<String, Object> stop(@PathVariable String id, @RequestBody ResumeRequest req) {
        return orchestrator.view(orchestrator.stop(id, req.by()));
    }

    @PostMapping("/{id}/resume")
    public Map<String, Object> resume(@PathVariable String id, @RequestBody ResumeRequest req) {
        return orchestrator.view(orchestrator.resume(id, req.by()));
    }

    @GetMapping("/{id}/audit")
    public Map<String, Object> audit(@PathVariable String id) throws IOException {
        Run run = orchestrator.get(id);
        return Map.of("verified", AuditLog.verify(run.dir().resolve("audit.jsonl")), "entries", run.audit().entries());
    }

    @GetMapping(value = "/{id}/report", produces = "text/markdown")
    public ResponseEntity<String> report(@PathVariable String id) throws IOException {
        var file = orchestrator.get(id).dir().resolve("report.md");
        if (!Files.exists(file)) return ResponseEntity.status(HttpStatus.CONFLICT).contentType(MediaType.TEXT_PLAIN).body("The run has not finished yet.");
        return ResponseEntity.ok(Files.readString(file));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> bad(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> missing(NoSuchElementException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
    }
}
