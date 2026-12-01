package com.evalengine.controller;

import com.evalengine.service.export.JsonlExportService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/** Serves downloadable JSON Lines datasets from reviewed evaluations. */
@RestController
@RequestMapping("/api/export")
public class ExportController {

    private static final MediaType NDJSON = new MediaType("application", "x-ndjson", StandardCharsets.UTF_8);

    private final JsonlExportService exports;

    /** Creates the controller with the dataset export service. */
    public ExportController(JsonlExportService exports) {
        this.exports = exports;
    }

    /** Downloads DPO records with chosen and rejected completions. */
    @GetMapping(value = "/dpo.jsonl", produces = "application/x-ndjson")
    public ResponseEntity<String> dpo() {
        return attachment("dpo-dataset.jsonl", exports.exportDpo());
    }

    /** Downloads SFT records with the chosen completion. */
    @GetMapping(value = "/sft.jsonl", produces = "application/x-ndjson")
    public ResponseEntity<String> sft() {
        return attachment("sft-dataset.jsonl", exports.exportSft());
    }

    private ResponseEntity<String> attachment(String filename, String contents) {
        return ResponseEntity.ok()
                .contentType(NDJSON)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .body(contents);
    }
}
