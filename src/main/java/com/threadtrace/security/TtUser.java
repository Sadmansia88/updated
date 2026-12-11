package com.threadtrace.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.Collection;

/** A login with an optional brand scope: a BRAND user can only ever see lots and passports of that brand. */
public class TtUser extends User {
    private final String brandCode;

    public TtUser(String username, String password, Collection<? extends GrantedAuthority> authorities,
                  String brandCode) {
        super(username, password, authorities);
        this.brandCode = brandCode;
    }

    public String brandCode() {
        return brandCode;
    }
}
