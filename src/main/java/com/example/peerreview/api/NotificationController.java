package com.example.peerreview.api;

import com.example.peerreview.api.ApiModels.NotificationView;
import com.example.peerreview.security.CurrentUser;
import com.example.peerreview.service.NotificationService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    public List<NotificationView> list() {
        return service.list(CurrentUser.require().id());
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unread() {
        return Map.of("count", service.unreadCount(CurrentUser.require().id()));
    }

    @PostMapping("/{id}/read")
    public void read(@PathVariable Long id) {
        service.markRead(id, CurrentUser.require().id());
    }
}
