package com.example.peerreview.api;

import com.example.peerreview.api.ApiModels.CreateUserRequest;
import com.example.peerreview.api.ApiModels.UserView;
import com.example.peerreview.service.UserAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "账号管理")
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class UserAdminController {

    private final UserAdminService service;

    public UserAdminController(UserAdminService service) {
        this.service = service;
    }

    @GetMapping("/users")
    public List<UserView> users() {
        return service.list();
    }

    @GetMapping("/teachers")
    public List<UserView> teachers() {
        return service.listTeachers();
    }

    @GetMapping("/students")
    public List<UserView> students() {
        return service.listStudents();
    }

    @Operation(summary = "创建管理员、教师或学生账号")
    @PostMapping("/users")
    public UserView create(@Valid @RequestBody CreateUserRequest request) {
        return service.create(request);
    }

    @PutMapping("/users/{id}/status")
    public UserView status(@PathVariable Long id, @RequestParam boolean active) {
        return service.setActive(id, active);
    }
}
