package com.example.peerreview.api;

import com.example.peerreview.api.ApiModels.LoginRequest;
import com.example.peerreview.api.ApiModels.LoginResponse;
import com.example.peerreview.api.ApiModels.UserView;
import com.example.peerreview.security.CurrentUser;
import com.example.peerreview.security.UserPrincipal;
import com.example.peerreview.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@Tag(name = "认证")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @Operation(summary = "账号密码登录")
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request.username(), request.password());
    }

    @Operation(summary = "当前登录用户")
    @GetMapping("/me")
    public UserView me() {
        UserPrincipal user = CurrentUser.require();
        return new UserView(user.id(), user.loginName(), user.displayName(), user.role(), true);
    }

    @Operation(summary = "退出并注销当前 Token")
    @PostMapping("/logout")
    public void logout(HttpServletRequest request) {
        authService.logout(request.getHeader("Authorization"));
    }
}
