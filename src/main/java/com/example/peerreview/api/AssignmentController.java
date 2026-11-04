package com.example.peerreview.api;

import com.example.peerreview.api.ApiModels.AssignmentRequest;
import com.example.peerreview.api.ApiModels.AssignmentView;
import com.example.peerreview.service.AssignmentService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "作业发布")
@RestController
@RequestMapping("/api")
public class AssignmentController {

    private final AssignmentService service;

    public AssignmentController(AssignmentService service) {
        this.service = service;
    }

    @GetMapping("/assignments")
    public List<AssignmentView> list() {
        return service.listAccessible();
    }

    @GetMapping("/courses/{courseId}/assignments")
    public List<AssignmentView> listByCourse(@PathVariable Long courseId) {
        return service.list(courseId);
    }

    @GetMapping("/assignments/{id}")
    public AssignmentView get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping("/courses/{courseId}/assignments")
    @PreAuthorize("hasRole('TEACHER')")
    public AssignmentView create(@PathVariable Long courseId, @Valid @RequestBody AssignmentRequest request) {
        return service.create(courseId, request);
    }

    @PutMapping("/assignments/{id}")
    @PreAuthorize("hasRole('TEACHER')")
    public AssignmentView update(@PathVariable Long id, @Valid @RequestBody AssignmentRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/assignments/{id}/publish")
    @PreAuthorize("hasRole('TEACHER')")
    public AssignmentView publish(@PathVariable Long id) {
        return service.publish(id);
    }
}
