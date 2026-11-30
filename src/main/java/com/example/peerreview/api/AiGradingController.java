package com.example.peerreview.api;

import com.example.peerreview.api.ApiModels.AiGradeSuggestionView;
import com.example.peerreview.service.AiGradingService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@PreAuthorize("hasRole('TEACHER')")
public class AiGradingController {

    private final AiGradingService service;

    public AiGradingController(AiGradingService service) {
        this.service = service;
    }

    @PostMapping("/assignments/{assignmentId}/ai-grading/{studentId}")
    public AiGradeSuggestionView generate(
            @PathVariable Long assignmentId,
            @PathVariable Long studentId
    ) {
        return service.generate(assignmentId, studentId);
    }

    @GetMapping("/assignments/{assignmentId}/ai-grading")
    public List<AiGradeSuggestionView> latest(@PathVariable Long assignmentId) {
        return service.latest(assignmentId);
    }

    @PostMapping("/ai-grading/{suggestionId}/accept")
    public AiGradeSuggestionView accept(@PathVariable Long suggestionId) {
        return service.accept(suggestionId);
    }
}
