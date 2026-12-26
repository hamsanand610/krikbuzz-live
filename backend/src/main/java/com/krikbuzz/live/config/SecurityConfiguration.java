package com.krikbuzz.live.config;

import com.krikbuzz.live.auth.Accounts;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {
    private static void error(HttpServletResponse response, int status) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write(status == 401 ? "{\"error\":\"unauthorized\"}" : "{\"error\":\"forbidden\"}");
    }

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, ObjectProvider<Accounts> accounts) throws Exception {
        var bearer = new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                            FilterChain chain) throws IOException, ServletException {
                String header = request.getHeader("Authorization");
                if (header != null) {
                    var identity = header.length() <= 2048 && header.regionMatches(true, 0, "Bearer ", 0, 7)
                            ? accounts.getObject().verify(header.substring(7)) : null;
                    if (identity == null) {
                        error(response, 401);
                        return;
                    }
                    var role = new SimpleGrantedAuthority("ROLE_" + identity.user().role());
                    SecurityContextHolder.getContext().setAuthentication(
                            UsernamePasswordAuthenticationToken.authenticated(identity, null, List.of(role)));
                }
                chain.doFilter(request, response);
            }
        };
        return http
                .addFilterBefore(bearer, UsernamePasswordAuthenticationFilter.class)
                .csrf(csrf -> csrf.ignoringRequestMatchers("/api/auth/**", "/api/matches/{id}/simulate",
                        "/api/matches/{id}/predictions", "/api/matches/{id}/chat", "/api/matches/{id}/ask",
                        "/api/push/**"))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/ws", "/api/health", "/api/matches",
                                "/api/matches/{id}/balls", "/api/matches/{id}/leaderboard",
                                "/api/matches/{id}/chat", "/api/matches/{id}/commentary",
                                "/api/matches/{id}/commentary/status",
                                "/api/matches/{id}/summaries",
                                "/api/matches/{id}/summaries/{innings}",
                                "/api/push/vapid-key").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/signup", "/api/auth/login",
                                "/api/matches/{id}/ask",
                                "/api/push/subscribe", "/api/push/unsubscribe").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/logout",
                                "/api/matches/{id}/predictions", "/api/matches/{id}/chat")
                        .hasAnyRole("FAN", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/matches/{id}/predictions/mine")
                        .hasAnyRole("FAN", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/matches/{id}/simulate").hasRole("ADMIN")
                        .anyRequest().denyAll())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(errors -> errors
                        .accessDeniedHandler((request, response, denied) -> error(response, 403))
                        .authenticationEntryPoint((request, response, denied) -> error(response, 403)))
                .logout(logout -> logout.disable())
                .build();
    }
}
