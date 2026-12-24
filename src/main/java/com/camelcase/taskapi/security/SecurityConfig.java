package com.camelcase.taskapi.security;

import java.util.Arrays;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;


@Configuration
public class SecurityConfig {

    private static final Logger logger = LoggerFactory.getLogger(SecurityConfig.class);

    // The one list of paths that need no token.
    static final String[] PUBLIC_PATHS = {
                    "/api/auth/login",
                    "/", "/*.html",
                    "/favicon.ico",
                    "/static/**",
                    "/public/**",
                    "/swagger-ui/**",
                    "/v3/api-docs/**",
                    "/graphiql",
                    "/graphql/schema" };

    // Built once from PUBLIC_PATHS. The authorization rules and the JWT filter both use this matcher.
    static final RequestMatcher PUBLIC_ENDPOINTS = new OrRequestMatcher(
            Arrays.stream(PUBLIC_PATHS)
                    .map(AntPathRequestMatcher::new)
                    .toArray(RequestMatcher[]::new));

    @Value("${security.admin.username}")
    private String adminUsername;

    // Empty unless ADMIN_PASSWORD is set. See adminPasswordOrGenerated().
    @Value("${security.admin.password:}")
    private String adminPassword;

    private final JwtUtil jwtUtil;

    public SecurityConfig(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter(UserDetailsService userDetailsService) {
        return new JwtAuthenticationFilter(jwtUtil, userDetailsService, PUBLIC_ENDPOINTS);
    }

    // Spring Boot registers every Filter bean with the servlet container. This filter is already
    // added to the security filter chain below, so without this it would run twice per request.
    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtAuthenticationFilterRegistration(JwtAuthenticationFilter filter) {
        FilterRegistrationBean<JwtAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }


    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthenticationFilter jwtAuthenticationFilter) throws Exception {
        http
            .csrf(csrf -> csrf.disable())  // Disable CSRF for API requests
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                .anyRequest().authenticated())  
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))  
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }


    @Bean
    public UserDetailsService userDetailsService() {
        // Hash the password once, at startup. The lambda below runs on every request and BCrypt is
        // slow by design.
        final String encodedPassword = passwordEncoder().encode(adminPasswordOrGenerated());
        return username -> {
            if (!adminUsername.equals(username)) {
                throw new UsernameNotFoundException("User not found");
            }
            // A new object each time: Spring Security erases the password on the object it is given.
            return User.withUsername(adminUsername)
                    .password(encodedPassword)
                    .roles("USER")
                    .build();
        };
    }

    // No password is stored in the repository. If ADMIN_PASSWORD is not set, make a random one for
    // this run and log it once, as Spring Boot does for its own default user. An empty password is
    // never accepted.
    private String adminPasswordOrGenerated() {
        if (adminPassword != null && !adminPassword.isBlank()) {
            return adminPassword;
        }
        String generated = UUID.randomUUID().toString();
        logger.warn("ADMIN_PASSWORD is not set. Generated password for user '{}' for this run: {} "
                + "(local demo use only. Set ADMIN_PASSWORD to choose your own.)", adminUsername, generated);
        return generated;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authenticationConfiguration) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }

}
