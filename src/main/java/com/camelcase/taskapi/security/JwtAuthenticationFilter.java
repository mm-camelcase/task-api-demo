package com.camelcase.taskapi.security;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.util.matcher.RequestMatcher;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


// Note: this implements jakarta.servlet.Filter and not OncePerRequestFilter. Spring GraphQL on
// Spring MVC writes its response on an ASYNC dispatch, and OncePerRequestFilter skips ASYNC
// dispatches by default. The session is stateless, so the token must be checked again there.
// https://github.com/spring-projects/spring-graphql/issues/594
//
// The filter runs only inside the Spring Security filter chain. SecurityConfig stops the servlet
// container from registering it a second time.

public class JwtAuthenticationFilter implements jakarta.servlet.Filter {

    private static final Logger logger = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    private final JwtUtil jwtUtil;
    private final UserDetailsService userDetailsService;
    private final RequestMatcher publicEndpoints;

    /**
     * @param publicEndpoints the requests that need no token. SecurityConfig passes the same matcher
     *                        it gives to the authorization rules, so there is one list.
     */
    public JwtAuthenticationFilter(JwtUtil jwtUtil, UserDetailsService userDetailsService, RequestMatcher publicEndpoints) {
        this.jwtUtil = jwtUtil;
        this.userDetailsService = userDetailsService;
        this.publicEndpoints = publicEndpoints;
    }

    @Override
    public void doFilter(ServletRequest servletRequest, ServletResponse servletResponse, FilterChain filterChain) throws IOException, ServletException {
        doFilterInternal((HttpServletRequest) servletRequest, (HttpServletResponse) servletResponse, filterChain);
    }


    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {

        if (publicEndpoints.matches(request)) {
            chain.doFilter(request, response);
            return;
        }

        final String authHeader = request.getHeader("Authorization");

        //  Handle missing token
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            handleError(response, HttpServletResponse.SC_UNAUTHORIZED, "No authentication token provided.");
            return;
        }

        String token = authHeader.substring(7);
        try {
            String username = jwtUtil.getUsername(token);
            UserDetails userDetails = userDetailsService.loadUserByUsername(username);

            SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities()));
        } catch (ExpiredJwtException e) {
            handleError(response, HttpServletResponse.SC_UNAUTHORIZED, "Your session has expired. Please log in again.");
            return;
        } catch (JwtException | IllegalArgumentException | UsernameNotFoundException e) {
            // Malformed, unsigned or wrongly signed token, or a token for a user that does not exist.
            handleError(response, HttpServletResponse.SC_UNAUTHORIZED, "Invalid authentication token.");
            return;
        } catch (Exception e) {
            handleError(response, HttpServletResponse.SC_FORBIDDEN, "Access denied.");
            return;
        }

        // Only a request with a valid token gets this far.
        chain.doFilter(request, response);
    }

    private void handleError(HttpServletResponse response, int status, String message) throws IOException {
        logger.warn("Authentication error: {}", message);
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write(String.format("{\"error\": \"Unauthorized\", \"message\": \"%s\"}", message));
    }
    
}
