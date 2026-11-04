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

    @Transactional
    public LoginResponse login(String username, String password) {
        UserAccount user = userRepository.findByLoginName(username.trim()).orElse(null);
        if (user == null || !user.isActive() || !passwordEncoder.matches(password, user.getPasswordHash())) {
            auditService.recordAs("LOGIN_FAIL", "USER", null, "FAILED",
                    user == null ? null : principal(user));
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "账号或密码不正确");
        }

        AuthToken token = new AuthToken();
        token.setToken(UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", ""));
        token.setUser(user);
        token.setExpiresAt(LocalDateTime.now().plusHours(tokenHours));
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
