package com.threadtrace.security;

import com.threadtrace.config.TtProperties;
import com.threadtrace.config.TtProperties.UserCfg;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

    /**
     * Demo users come from configuration; replace with a real user store in production.
     * Not InMemoryUserDetailsManager: it stores plain {@code User} copies and would drop the brand scope of
     * {@link TtUser}. A fresh instance is returned on every lookup because authentication erases credentials.
     */
    @Bean
    public UserDetailsService users(TtProperties props, PasswordEncoder encoder) {
        Map<String, UserCfg> byName = new HashMap<>();
        Map<String, String> hashes = new HashMap<>();
        for (UserCfg u : props.users()) {
            byName.put(u.username(), u);
            hashes.put(u.username(), encoder.encode(u.password()));
        }
        return username -> {
            UserCfg u = byName.get(username);
            if (u == null) {
                throw new UsernameNotFoundException(username);
            }
            return new TtUser(u.username(), hashes.get(username),
                    List.of(new SimpleGrantedAuthority("ROLE_" + u.role().toUpperCase())), u.brand());
        };
    }

    /**
     * The partner dashboard in the browser: a sign-in form and a session, with CSRF protection. Factory, brand and
     * auditor see different pages; the per-brand scoping is enforced again by the application services.
     */
    @Bean
    @Order(1)
    public SecurityFilterChain dashboardChain(HttpSecurity http) throws Exception {
        http.securityMatcher("/app/**", "/login", "/logout")
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/login").permitAll()
                        .requestMatchers("/app/findings/**").hasAnyRole("AUDITOR", "ADMIN")
                        .requestMatchers("/app/alerts/**").hasAnyRole("FACTORY", "ADMIN", "AUDITOR")
                        .requestMatchers("/app/passports/**").hasAnyRole("BRAND", "AUDITOR")
                        .anyRequest().authenticated())
                .formLogin(f -> f.loginPage("/login").defaultSuccessUrl("/app", true).permitAll())
                .logout(l -> l.logoutUrl("/logout").logoutSuccessUrl("/login?logout").permitAll())
                .exceptionHandling(e -> e.accessDeniedPage("/app/denied"));
        return http.build();
    }

    /** The API (HTTP Basic, for factory systems and scripts) and the public website. */
    @Bean
    @Order(2)
    public SecurityFilterChain chain(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .httpBasic(Customizer.withDefaults())
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.GET, "/", "/brands/**", "/about", "/css/**", "/js/**", "/favicon.svg",
                                "/error").permitAll()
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
