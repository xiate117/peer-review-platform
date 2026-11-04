package com.example.peerreview.api;

import com.example.peerreview.api.ApiModels.UserView;
import com.example.peerreview.service.UserAdminService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/directory")
public class DirectoryController {

    private final UserAdminService service;

    public DirectoryController(UserAdminService service) {
        this.service = service;
    }

    @GetMapping("/teachers")
    @PreAuthorize("hasRole('ADMIN')")
    public List<UserView> teachers() {
        return service.listTeachers();
    }

    @GetMapping("/students")
    @PreAuthorize("hasAnyRole('ADMIN','TEACHER')")
    public List<UserView> students() {
        return service.listStudents();
    }
}
