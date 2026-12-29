package com.camelcase.taskapi.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MvcResult;

import com.camelcase.taskapi.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Sends requests through the real security filter chain.
 * TaskControllerTest uses a standalone MockMvc with no filters, so it cannot see any of this.
 */
class SecurityFilterChainIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private FilterRegistrationBean<JwtAuthenticationFilter> jwtAuthenticationFilterRegistration;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void emptyTasksTable() {
        taskRepository.deleteAll();
        clearInvocations(taskService, jwtUtil, passwordEncoder);
    }

    // --- no token, or a token that is not valid ---

    @Test
    void requestWithoutTokenGets401() throws Exception {
        mockMvc.perform(get("/tasks"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("No authentication token provided."));

        verifyNoInteractions(taskService);
    }

    @Test
    void malformedTokenGets401AndControllerIsNotReached() throws Exception {
        mockMvc.perform(get("/tasks").header(AUTHORIZATION, bearer("not.a.jwt")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid authentication token."));

        verifyNoInteractions(taskService);
    }

    @Test
    void tokenSignedWithAnotherKeyGets401AndControllerIsNotReached() throws Exception {
        String otherSecret = UUID.randomUUID() + "-" + UUID.randomUUID();
        String forgedToken = new JwtUtil(otherSecret).generateToken(ADMIN_USERNAME);

        mockMvc.perform(get("/tasks").header(AUTHORIZATION, bearer(forgedToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid authentication token."));

        verifyNoInteractions(taskService);
    }

    @Test
    void expiredTokenGets401AndControllerIsNotReached() throws Exception {
        String expiredToken = Jwts.builder()
                .subject(ADMIN_USERNAME)
                .expiration(new Date(System.currentTimeMillis() - 60_000))
                .signWith(Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        mockMvc.perform(get("/tasks").header(AUTHORIZATION, bearer(expiredToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Your session has expired. Please log in again."));

        verifyNoInteractions(taskService);
    }

    @Test
    void tokenForUnknownUserGets401() throws Exception {
        String token = jwtUtil.generateToken("nobody");

        mockMvc.perform(get("/tasks").header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(taskService);
    }

    @Test
    void writeWithBadTokenDoesNotChangeData() throws Exception {
        mockMvc.perform(post("/tasks")
                        .header(AUTHORIZATION, bearer("not.a.jwt"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Should not be saved\",\"taskStatus\":\"pending\",\"dueDate\":\"2030-01-01\"}"))
                .andExpect(status().isUnauthorized());

        assertThat(taskRepository.count()).isZero();
    }

    // --- valid token ---

    @Test
    void validTokenReachesController() throws Exception {
        mockMvc.perform(get("/tasks").header(AUTHORIZATION, bearer(validToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tasks").isArray());

        verify(taskService).findAll(1, 10, null);
    }

    @Test
    void tokenIsCheckedOncePerRequest() throws Exception {
        String token = validToken();

        mockMvc.perform(get("/tasks").header(AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());

        // Twice would mean the servlet container also runs the filter, outside the security chain.
        verify(jwtUtil, times(1)).getUsername(token);
    }

    @Test
    void jwtFilterIsNotRegisteredWithTheServletContainer() {
        assertThat(jwtAuthenticationFilterRegistration.isEnabled()).isFalse();
    }

    @Test
    void passwordIsNotHashedOnEachRequest() throws Exception {
        String token = validToken();

        mockMvc.perform(get("/tasks").header(AUTHORIZATION, bearer(token))).andExpect(status().isOk());
        mockMvc.perform(get("/tasks").header(AUTHORIZATION, bearer(token))).andExpect(status().isOk());

        verify(passwordEncoder, never()).encode(any());
    }

    // --- access denied inside a controller call ---

    // Nothing in the app raises this today: there is no method security. The service spy stands in
    // for a rule that would, so the request goes through the real filter chain and exception advice.
    @Test
    void accessDeniedInsideTheControllerCallIs403() throws Exception {
        doThrow(new AccessDeniedException("internal rule name")).when(taskService).get("1");

        mockMvc.perform(get("/tasks/1").header(AUTHORIZATION, bearer(validToken())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Access denied"))
                .andExpect(jsonPath("$.details[0]").value("You do not have permission to access this resource."));
    }

    // --- one list of public paths ---

    @ParameterizedTest
    @ValueSource(strings = {
            "/", "/index.html",
            "/swagger.html", "/redoc.html", "/stoplight.html", "/rapidoc.html",
            "/swagger-ui/index.html", "/v3/api-docs", "/v3/api-docs/swagger-config",
            "/graphql/schema" })
    void publicPathNeedsNoToken(String path) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = { "/swagger-ui.html", "/graphiql" })
    void publicPathThatRedirectsNeedsNoToken(String path) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().is3xxRedirection());
    }

    @ParameterizedTest
    @ValueSource(strings = { "/tasks", "/tasks/1", "/graphql", "/redoc", "/tasks/1.html", "/api/auth/other" })
    void everythingElseNeedsAToken(String path) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
    }

    // --- login ---

    @Test
    void loginReturnsTokenThatWorksAndLoginWorksTwice() throws Exception {
        for (int attempt = 1; attempt <= 2; attempt++) {
            MvcResult login = mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginBody(ADMIN_USERNAME, ADMIN_PASSWORD)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.token_type").value("Bearer"))
                    .andReturn();

            String token = objectMapper.readTree(login.getResponse().getContentAsString())
                    .get("access_token").asText();

            mockMvc.perform(get("/tasks").header(AUTHORIZATION, bearer(token)))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void loginWithWrongPasswordGets401() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(ADMIN_USERNAME, "wrong-" + ADMIN_PASSWORD)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.access_token").doesNotExist());
    }

    @Test
    void loginWithUnknownUserGets401() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("nobody", ADMIN_PASSWORD)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.access_token").doesNotExist());
    }

    private String loginBody(String username, String password) throws Exception {
        return objectMapper.writeValueAsString(java.util.Map.of("username", username, "password", password));
    }
}
