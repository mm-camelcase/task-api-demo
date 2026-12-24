package com.camelcase.taskapi;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.camelcase.taskapi.repository.TaskRepository;
import com.camelcase.taskapi.security.JwtUtil;
import com.camelcase.taskapi.service.TaskService;

/**
 * Base class for tests that start the whole application and send requests through the real
 * Spring Security filter chain with MockMvc. Nothing is mocked. The spies record calls, and one
 * test uses a spy to force an unexpected error.
 *
 * The subclasses share one application context, so they share one in-memory database.
 * Each test class clears the tasks table before each test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

    protected static final String ADMIN_USERNAME = "admin";

    // Random values for each test run. No credential is stored in the repository.
    protected static final String ADMIN_PASSWORD = UUID.randomUUID().toString();
    protected static final String JWT_SECRET = UUID.randomUUID() + "-" + UUID.randomUUID();

    @DynamicPropertySource
    static void securityProperties(DynamicPropertyRegistry registry) {
        registry.add("jwt.secret", () -> JWT_SECRET);
        registry.add("security.admin.username", () -> ADMIN_USERNAME);
        registry.add("security.admin.password", () -> ADMIN_PASSWORD);
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected TaskRepository taskRepository;

    @SpyBean
    protected TaskService taskService;

    @SpyBean
    protected JwtUtil jwtUtil;

    @SpyBean
    protected PasswordEncoder passwordEncoder;

    /** A valid token for the demo user, as the login endpoint would issue it. */
    protected String validToken() {
        return jwtUtil.generateToken(ADMIN_USERNAME);
    }

    protected static String bearer(String token) {
        return "Bearer " + token;
    }
}
