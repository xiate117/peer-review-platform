package com.example.peerreview.service;

import com.example.peerreview.api.ApiModels.LoginResponse;
import com.example.peerreview.api.ApiModels.UserView;
import com.example.peerreview.domain.AuthToken;
import com.example.peerreview.domain.UserAccount;
import com.example.peerreview.exception.BusinessException;
import com.example.peerreview.repository.AuthTokenRepository;
import com.example.peerreview.repository.UserAccountRepository;
import com.example.peerreview.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class AuthService {

    private final UserAccountRepository userRepository;
    private final AuthTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final int tokenHours;

    public AuthService(
            UserAccountRepository userRepository,
            AuthTokenRepository tokenRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService,
            @Value("${app.token-hours:12}") int tokenHours
    ) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.tokenHours = tokenHours;
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public LoginResponse login(String username, String password) {
        UserAccount user = userRepository.findByLoginName(username.trim()).orElse(null);
        LocalDateTime now = LocalDateTime.now();
        if (user == null || !user.isActive()) {
            auditService.recordAs("LOGIN_FAIL", "USER", null, "FAILED",
                    user == null ? null : principal(user));
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "账号或密码不正确");
        }
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            auditService.recordAs("LOGIN_BLOCKED", "USER", user.getId(), "DENIED", principal(user));
            throw new BusinessException(HttpStatus.LOCKED, "账号已锁定，请 15 分钟后重试");
        }
        if (user.getLockedUntil() != null) {
            user.setLockedUntil(null);
            user.setFailedLoginAttempts(0);
        }
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            int attempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(attempts);
            if (attempts >= 5) {
                user.setLockedUntil(now.plusMinutes(15));
                user.setFailedLoginAttempts(0);
                userRepository.save(user);
                auditService.recordAs("ACCOUNT_LOCKED", "USER", user.getId(), "FAILED", principal(user));
                throw new BusinessException(HttpStatus.LOCKED, "连续登录失败 5 次，账号已锁定 15 分钟");
            }
            userRepository.save(user);
            auditService.recordAs("LOGIN_FAIL", "USER", user.getId(), "FAILED", principal(user));
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "账号或密码不正确");
        }

        AuthToken token = new AuthToken();
        token.setToken(UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", ""));
        token.setUser(user);
        token.setExpiresAt(now.plusHours(tokenHours));
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);
        tokenRepository.save(token);
        auditService.recordAs("LOGIN_SUCCESS", "USER", user.getId(), "SUCCESS", principal(user));
        return new LoginResponse(token.getToken(), view(user));
    }

    @Transactional
    public void logout(String authorization) {
        if (authorization != null && authorization.startsWith("Bearer ")) {
            String token = authorization.substring(7).trim();
            tokenRepository.deleteByToken(token);
        }
    }

    public UserView view(UserAccount user) {
        return new UserView(user.getId(), user.getLoginName(), user.getDisplayName(), user.getRole(), user.isActive());
    }

    public UserPrincipal principal(UserAccount user) {
        return new UserPrincipal(user.getId(), user.getLoginName(), user.getDisplayName(), user.getRole());
    }
}
