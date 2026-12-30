package com.evalengine.controller;

import com.evalengine.dto.DatasetDtos;
import com.evalengine.security.SecurityUtils;
import com.evalengine.service.export.JsonlExportService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

/** Serves streamed UTF-8 JSON Lines exports, previews, validation reports, and export history. */
@RestController
public class ExportController {

    private static final MediaType NDJSON = new MediaType("application", "x-ndjson", StandardCharsets.UTF_8);

    private final JsonlExportService exports;

    public ExportController(JsonlExportService exports) {
        this.exports = exports;
    }

    @GetMapping(value = "/api/export/dpo.jsonl", produces = "application/x-ndjson")
    public ResponseEntity<StreamingResponseBody> dpo(
            @RequestParam(defaultValue = "false") boolean excludeFailedPreferred,
            @RequestParam(defaultValue = "research") String tier,
            @RequestParam(required = false) String mode,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to
    ) {
        var filter = new DatasetDtos.ExportFilter("dpo", excludeFailedPreferred, false, mode, model, parseStart(from), parseEnd(to), normalizeTier(tier));
        return streamAttachment("dpo-dataset.jsonl", filter);
    }

    @GetMapping(value = "/api/export/sft.jsonl", produces = "application/x-ndjson")
    public ResponseEntity<StreamingResponseBody> sft(
            @RequestParam(defaultValue = "false") boolean excludeFailedPreferred,
            @RequestParam(defaultValue = "research") String tier,
            @RequestParam(required = false) String mode,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to
    ) {
        var filter = new DatasetDtos.ExportFilter("sft", excludeFailedPreferred, false, mode, model, parseStart(from), parseEnd(to), normalizeTier(tier));
        return streamAttachment("sft-dataset.jsonl", filter);
    }

    @GetMapping(value = "/api/export/metadata.jsonl", produces = "application/x-ndjson")
    public ResponseEntity<StreamingResponseBody> metadata(
            @RequestParam(defaultValue = "false") boolean excludeFailedPreferred,
            @RequestParam(defaultValue = "false") boolean includeTies,
            @RequestParam(defaultValue = "research") String tier,
            @RequestParam(required = false) String mode,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to
    ) {
        var filter = new DatasetDtos.ExportFilter("metadata", excludeFailedPreferred, includeTies, mode, model, parseStart(from), parseEnd(to), normalizeTier(tier));
        return streamAttachment("review-metadata.jsonl", filter);
    }

    @GetMapping("/api/v1/exports/preview")
    public DatasetDtos.DatasetPreviewResponse preview(
            @RequestParam(defaultValue = "dpo") String format,
            @RequestParam(defaultValue = "false") boolean excludeFailedPreferred,
            @RequestParam(defaultValue = "false") boolean includeTies,
            @RequestParam(defaultValue = "research") String tier,
            @RequestParam(required = false) String mode,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to
    ) {
        String safeFormat = switch (format.toLowerCase()) {
            case "sft" -> "sft";
            case "metadata" -> "metadata";
            default -> "dpo";
        };
        var filter = new DatasetDtos.ExportFilter(safeFormat, excludeFailedPreferred, includeTies, mode, model, parseStart(from), parseEnd(to), normalizeTier(tier));
        return exports.preview(filter, SecurityUtils.requireCurrentPrincipal());
    }

    private static String normalizeTier(String tier) {
        return "strict".equalsIgnoreCase(tier) ? "strict" : "research";
    }

    @GetMapping("/api/v1/exports/history")
    public List<DatasetDtos.ExportHistoryItem> history() {
        return exports.history(SecurityUtils.requireCurrentPrincipal());
    }

    private ResponseEntity<StreamingResponseBody> streamAttachment(String filename, DatasetDtos.ExportFilter filter) {
        var principal = SecurityUtils.requireCurrentPrincipal();
        StreamingResponseBody body = outputStream -> exports.streamExport(filter, principal, outputStream);
        return ResponseEntity.ok()
                .contentType(NDJSON)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .body(body);
    }

    private Instant parseStart(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return LocalDate.parse(raw.trim()).atStartOfDay(ZoneOffset.UTC).toInstant();
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid 'from' date. Expected ISO format YYYY-MM-DD.");
        }
    }

    private Instant parseEnd(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return LocalDate.parse(raw.trim()).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().minusMillis(1);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid 'to' date. Expected ISO format YYYY-MM-DD.");
        }
    }
}
