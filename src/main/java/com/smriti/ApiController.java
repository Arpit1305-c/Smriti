package com.smriti;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ApiController {
    private final RagService rag;

    record Ask(String docId, String question) {}
    record Study(String docId, String type) {}

    public ApiController(RagService rag) {
        this.rag = rag;
    }

    @PostMapping("/documents")
    public Map<String, String> upload(@RequestParam("file") MultipartFile file) throws IOException {
        return Map.of("docId", rag.ingest(file.getBytes()));
    }

    @PostMapping("/ask")
    public RagService.Answer ask(@RequestBody Ask body) {
        return rag.ask(body.docId(), body.question());
    }

    @PostMapping("/study")
    public Map<String, String> study(@RequestBody Study body) {
        return Map.of("answer", rag.study(body.docId(), body.type()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> bad(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
    }
}
