package com.example.peerreview.repository;

import com.example.peerreview.domain.DomainEnums.Role;
import com.example.peerreview.domain.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {
    Optional<UserAccount> findByLoginName(String loginName);

    boolean existsByLoginName(String loginName);

    List<UserAccount> findAllByOrderByRoleAscDisplayNameAsc();

    List<UserAccount> findAllByRoleOrderByDisplayNameAsc(Role role);
}
