package com.example.peerreview.api;

import com.example.peerreview.api.ApiModels.*;
import com.example.peerreview.service.CourseService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "课程与分组")
@RestController
@RequestMapping("/api/courses")
public class CourseController {

    private final CourseService service;

    public CourseController(CourseService service) {
        this.service = service;
    }

    @GetMapping
    public List<CourseView> list() {
        return service.listMine();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public CourseView create(@Valid @RequestBody CourseRequest request) {
        return service.create(request);
    }

    @GetMapping("/{courseId}/members")
    public List<MemberView> members(@PathVariable Long courseId) {
        return service.members(courseId);
    }

    @PostMapping("/{courseId}/members")
    @PreAuthorize("hasRole('TEACHER')")
    public MemberView addMember(@PathVariable Long courseId, @Valid @RequestBody MemberRequest request) {
        return service.addMember(courseId, request);
    }
}
