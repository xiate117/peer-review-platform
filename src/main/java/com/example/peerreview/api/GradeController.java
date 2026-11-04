package com.example.peerreview.api;

import com.example.peerreview.api.ApiModels.GradeSaveRequest;
import com.example.peerreview.api.ApiModels.GradeView;
import com.example.peerreview.api.ApiModels.GradeWorkItem;
import com.example.peerreview.api.ApiModels.PeerFeedbackView;
import com.example.peerreview.service.GradeService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class GradeController {

    private final GradeService service;

    public GradeController(GradeService service) {
        this.service = service;
    }

    @GetMapping("/assignments/{assignmentId}/grade-workbench")
    @PreAuthorize("hasRole('TEACHER')")
    public List<GradeWorkItem> workbench(@PathVariable Long assignmentId) {
        return service.workbench(assignmentId);
    }

    @PostMapping("/assignments/{assignmentId}/grades")
    @PreAuthorize("hasRole('TEACHER')")
    public GradeWorkItem save(@PathVariable Long assignmentId, @Valid @RequestBody GradeSaveRequest request) {
        return service.save(assignmentId, request);
    }

    @PostMapping("/assignments/{assignmentId}/publish-grades")
    @PreAuthorize("hasRole('TEACHER')")
    public Map<String, Integer> publish(@PathVariable Long assignmentId) {
        return Map.of("published", service.publish(assignmentId));
    }

    @GetMapping("/grades/my")
    @PreAuthorize("hasRole('STUDENT')")
    public List<GradeView> mine() {
        return service.myGrades();
    }

    @GetMapping("/assignments/{assignmentId}/grades")
    public List<GradeView> published(@PathVariable Long assignmentId) {
        return service.publishedGrades(assignmentId);
    }

    @GetMapping("/grades/{assignmentId}/feedback")
    @PreAuthorize("hasRole('STUDENT')")
    public PeerFeedbackView feedback(@PathVariable Long assignmentId) {
        return service.peerFeedback(assignmentId, com.example.peerreview.security.CurrentUser.require().id());
    }
}
