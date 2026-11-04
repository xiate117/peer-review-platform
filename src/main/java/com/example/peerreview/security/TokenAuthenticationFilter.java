package com.example.peerreview.security;

import com.example.peerreview.domain.AuthToken;
import com.example.peerreview.repository.AuthTokenRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

@Component
public class TokenAuthenticationFilter extends OncePerRequestFilter {

    private final AuthTokenRepository tokenRepository;

    public TokenAuthenticationFilter(AuthTokenRepository tokenRepository) {
        this.tokenRepository = tokenRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            tokenRepository.findByTokenAndExpiresAtAfter(token, LocalDateTime.now())
                    .filter(item -> item.getUser().isActive())
                    .ifPresent(item -> authenticate(item));
        }
        filterChain.doFilter(request, response);
    }

    private void authenticate(AuthToken token) {
        var user = token.getUser();
        UserPrincipal principal = new UserPrincipal(user.getId(), user.getLoginName(), user.getDisplayName(), user.getRole());
        var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));
        var authentication = new UsernamePasswordAuthenticationToken(principal, token.getToken(), authorities);
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }
}
