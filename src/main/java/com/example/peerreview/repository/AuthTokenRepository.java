package com.example.peerreview.repository;

import com.example.peerreview.domain.AuthToken;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Optional;

public interface AuthTokenRepository extends JpaRepository<AuthToken, Long> {
    @EntityGraph(attributePaths = "user")
    Optional<AuthToken> findByTokenAndExpiresAtAfter(String token, LocalDateTime now);

    void deleteByToken(String token);

    void deleteAllByUserId(Long userId);
}
