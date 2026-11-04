package com.example.peerreview.api;

import com.example.peerreview.api.ApiModels.ReviewSubmitRequest;
import com.example.peerreview.api.ApiModels.ReviewTaskView;
import com.example.peerreview.service.ReviewService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ReviewController {

    private final ReviewService service;

    public ReviewController(ReviewService service) {
        this.service = service;
    }

    @PostMapping("/assignments/{assignmentId}/review-tasks")
    @PreAuthorize("hasRole('TEACHER')")
    public Map<String, Integer> generate(@PathVariable Long assignmentId) {
        return Map.of("generated", service.generateTasks(assignmentId));
    }

    @GetMapping("/review-tasks/my")
    @PreAuthorize("hasRole('STUDENT')")
    public List<ReviewTaskView> mine() {
        return service.myTasks();
    }

    @PutMapping("/review-tasks/{id}/draft")
    @PreAuthorize("hasRole('STUDENT')")
    public ReviewTaskView saveDraft(@PathVariable Long id, @Valid @RequestBody ReviewSubmitRequest request) {
        return service.saveDraft(id, request);
    }

    @PostMapping("/review-tasks/{id}/submit")
    @PreAuthorize("hasRole('STUDENT')")
    public ReviewTaskView submit(@PathVariable Long id, @Valid @RequestBody ReviewSubmitRequest request) {
        return service.submit(id, request);
    }

    @GetMapping("/review-tasks/{id}/file")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<Resource> download(@PathVariable Long id) {
        Resource resource = service.downloadTaskFile(id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("anonymous-submission", StandardCharsets.UTF_8)
                                .build().toString())
                .body(resource);
    }
}
