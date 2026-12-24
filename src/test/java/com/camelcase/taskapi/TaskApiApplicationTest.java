package com.camelcase.taskapi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.camelcase.taskapi.security.JwtUtil;

/**
 * Starts the application the way a fresh clone does: no JWT_SECRET and no ADMIN_PASSWORD.
 */
@SpringBootTest
public class TaskApiApplicationTest {

    @Autowired
    private UserDetailsService userDetailsService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtil jwtUtil;

    @Test
    public void contextLoads() {
        // This test will fail if the application context cannot be loaded
    }

    @Test
    public void startsWithoutConfiguredSecrets() {
        String token = jwtUtil.generateToken("admin");

        assertThat(jwtUtil.getUsername(token)).isEqualTo("admin");
    }

    @Test
    public void emptyPasswordIsNeverAccepted() {
        UserDetails admin = userDetailsService.loadUserByUsername("admin");

        assertThat(admin.getPassword()).isNotBlank();
        assertThat(passwordEncoder.matches("", admin.getPassword())).isFalse();
    }
}
