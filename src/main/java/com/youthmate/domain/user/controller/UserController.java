package com.youthmate.domain.user.controller;

import com.youthmate.domain.user.dto.MeResponse;
import com.youthmate.domain.user.entity.UserAuthIdentity;
import com.youthmate.domain.user.enums.AuthProvider;
import com.youthmate.domain.user.repository.UserAuthIdentityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserAuthIdentityRepository identityRepository;

    @GetMapping("/me")
    @Transactional(readOnly = true)
    public MeResponse me(@AuthenticationPrincipal Jwt jwt) {
        Long userId = Long.valueOf(jwt.getSubject());
        String email = identityRepository.findByUserIdAndProvider(userId, AuthProvider.LOCAL)
                .map(UserAuthIdentity::getLoginEmailNormalized)
                .orElse(null);
        return new MeResponse(userId, email);
    }
}
