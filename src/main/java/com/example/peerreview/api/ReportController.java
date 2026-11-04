package com.example.peerreview.api;

import com.example.peerreview.api.ApiModels.AuditView;
import com.example.peerreview.api.ApiModels.DashboardView;
import com.example.peerreview.service.ReportService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api")
public class ReportController {

    private final ReportService service;

    public ReportController(ReportService service) {
        this.service = service;
    }

    @GetMapping("/assignments/{assignmentId}/dashboard")
    @PreAuthorize("hasRole('TEACHER')")
    public DashboardView dashboard(@PathVariable Long assignmentId) {
        return service.dashboard(assignmentId);
    }

    @GetMapping("/assignments/{assignmentId}/export.csv")
    @PreAuthorize("hasRole('TEACHER')")
    public ResponseEntity<byte[]> export(@PathVariable Long assignmentId) {
        byte[] data = service.exportCsv(assignmentId).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("grades-" + assignmentId + ".csv", StandardCharsets.UTF_8)
                                .build().toString())
                .body(data);
    }

    @GetMapping("/audit")
    @PreAuthorize("hasRole('ADMIN')")
    public List<AuditView> audit() {
        return service.recentAudit();
    }
}
