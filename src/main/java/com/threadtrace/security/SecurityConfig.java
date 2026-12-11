package com.threadtrace.security;

import com.threadtrace.config.TtProperties;
import com.threadtrace.config.TtProperties.UserCfg;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

import java.util.List;

/**
 * Roles: FACTORY (writes events, evidence, imports), BRAND (own brand only), AUDITOR (everything, read-only),
 * ADMIN (same as FACTORY). The public passport pages and verification endpoints are open (FR8).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** Demo users come from configuration; replace with a real user store in production. */
    @Bean
    public UserDetailsService users(TtProperties props, PasswordEncoder encoder) {
        InMemoryUserDetailsManager manager = new InMemoryUserDetailsManager();
        for (UserCfg u : props.users()) {
            manager.createUser(new TtUser(u.username(), encoder.encode(u.password()),
                    List.of(new SimpleGrantedAuthority("ROLE_" + u.role().toUpperCase())), u.brand()));
        }
        return manager;
    }

    @Bean
    public SecurityFilterChain chain(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .httpBasic(Customizer.withDefaults())
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/p/**", "/api/public/**", "/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/**").hasAnyRole("FACTORY", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/parties/**", "/api/evidence/**", "/api/imports/**")
                        .hasAnyRole("FACTORY", "ADMIN", "AUDITOR")
                        .requestMatchers(HttpMethod.GET, "/api/audit/**").hasAnyRole("AUDITOR", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/integrity/**").hasAnyRole("FACTORY", "ADMIN", "AUDITOR")
                        .requestMatchers(HttpMethod.GET, "/api/passports/**").hasAnyRole("BRAND", "AUDITOR")
                        .requestMatchers(HttpMethod.GET, "/api/lots/**", "/api/trace/**", "/api/footprint/**")
                        .hasAnyRole("FACTORY", "ADMIN", "BRAND", "AUDITOR")
                        .anyRequest().denyAll());
        return http.build();
    }
}
