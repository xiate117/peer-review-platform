package com.example.peerreview.security;

import com.example.peerreview.domain.DomainEnums.Role;

public record UserPrincipal(Long id, String loginName, String displayName, Role role) {
}
