package com.example.peerreview.repository;

import com.example.peerreview.domain.BusinessEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BusinessEventRepository extends JpaRepository<BusinessEvent, Long> {
}
