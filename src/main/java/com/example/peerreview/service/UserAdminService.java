package com.example.peerreview.service;

import com.example.peerreview.api.ApiModels.CreateUserRequest;
import com.example.peerreview.api.ApiModels.UserView;
import com.example.peerreview.domain.UserAccount;
import com.example.peerreview.exception.BusinessException;
import com.example.peerreview.repository.UserAccountRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UserAdminService {

    private final UserAccountRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;
    private final AuditService auditService;

    public UserAdminService(
            UserAccountRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuthService authService,
            AuditService auditService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authService = authService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<UserView> list() {
        return userRepository.findAllByOrderByRoleAscDisplayNameAsc().stream().map(authService::view).toList();
    }

    @Transactional(readOnly = true)
    public List<UserView> listTeachers() {
        return userRepository.findAllByRoleOrderByDisplayNameAsc(com.example.peerreview.domain.DomainEnums.Role.TEACHER)
                .stream().map(authService::view).toList();
    }

    @Transactional(readOnly = true)
    public List<UserView> listStudents() {
        return userRepository.findAllByRoleOrderByDisplayNameAsc(com.example.peerreview.domain.DomainEnums.Role.STUDENT)
                .stream().map(authService::view).toList();
    }

    @Transactional
    public UserView create(CreateUserRequest request) {
        if (userRepository.existsByLoginName(request.username().trim())) {
            throw BusinessException.conflict("账号已存在");
        }
        UserAccount user = new UserAccount();
        user.setLoginName(request.username().trim());
        user.setDisplayName(request.displayName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(request.role());
        user.setActive(true);
        userRepository.save(user);
        auditService.record("USER_CREATED", "USER", user.getId(), "SUCCESS");
        return authService.view(user);
    }

    @Transactional
    public UserView setActive(Long id, boolean active) {
        UserAccount user = userRepository.findById(id).orElseThrow(() -> BusinessException.notFound("账号不存在"));
        if (user.getRole() == com.example.peerreview.domain.DomainEnums.Role.ADMIN && !active) {
            throw BusinessException.badRequest("不能停用管理员账号");
        }
        user.setActive(active);
        userRepository.save(user);
        auditService.record(active ? "USER_ENABLED" : "USER_DISABLED", "USER", id, "SUCCESS");
        return authService.view(user);
    }
}
