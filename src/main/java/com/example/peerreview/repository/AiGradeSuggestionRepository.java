package com.example.peerreview.repository;

import com.example.peerreview.domain.AiGradeSuggestion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AiGradeSuggestionRepository extends JpaRepository<AiGradeSuggestion, Long> {

    List<AiGradeSuggestion> findAllByAssignmentIdOrderByCreatedAtDesc(Long assignmentId);
}
