package com.threadtrace.security;

import com.threadtrace.shared.Audience;
import com.threadtrace.shared.Caller;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.stream.Collectors;

/** Translates the Spring Security principal into the domain's {@link Caller}. */
@Component
public class CallerResolver {

    public Caller resolve(Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return Caller.anonymous();
        }
        Set<String> roles = auth.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
        boolean auditor = roles.contains("ROLE_AUDITOR");
        boolean brand = roles.contains("ROLE_BRAND");
        boolean factory = roles.contains("ROLE_FACTORY") || roles.contains("ROLE_ADMIN");
        String brandCode = auth.getPrincipal() instanceof TtUser ? ((TtUser) auth.getPrincipal()).brandCode() : null;
        Audience audience = auditor ? Audience.AUDITOR : brand ? Audience.BRAND : factory ? Audience.BRAND : Audience.PUBLIC;
        return new Caller(audience, brandCode, factory && !brand && !auditor, auth.getName());
    }
}
