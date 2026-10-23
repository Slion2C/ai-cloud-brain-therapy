package com.cloudbrain.config;

import com.cloudbrain.auth.service.JwtTokenService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final List<String> PUBLIC_PREFIXES = List.of(
            "/internal",
            "/api/auth/captcha",
            "/v3/api-docs",
            "/swagger-ui",
            "/doc.html",
            "/webjars",
            "/favicon.ico",
            "/ws"
    );

    private static final List<String> PUBLIC_PATHS = List.of(
            "/api/patient/login",
            "/api/patient/register",
            "/api/doctor/login",
            "/api/doctor/list",
            "/api/department/list",
            "/api/admin/login"
    );

    private final JwtTokenService jwtTokenService;

    public JwtAuthenticationFilter(JwtTokenService jwtTokenService) {
        this.jwtTokenService = jwtTokenService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (isPublicRequest(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = extractBearerToken(request.getHeader("Authorization"));
        if (token == null) {
            writeUnauthorized(response, "未登录或 Token 缺失");
            return;
        }

        try {
            Claims claims = jwtTokenService.parseAnyToken(token);
            request.setAttribute("tokenSubject", claims.getSubject());
            request.setAttribute("tokenRole", claims.get("role"));
            request.setAttribute("tokenRoleId", claims.get("roleId"));
            request.setAttribute("tokenUsername", claims.get("username"));
            SecurityContextHolder.getContext().setAuthentication(buildAuthentication(claims));
            filterChain.doFilter(request, response);
        } catch (Exception exception) {
            SecurityContextHolder.clearContext();
            writeUnauthorized(response, "Token 无效或已过期");
        }
    }

    private UsernamePasswordAuthenticationToken buildAuthentication(Claims claims) {
        String role = String.valueOf(claims.get("role"));
        String username = String.valueOf(claims.get("username"));
        String subject = claims.getSubject();
        String principal = username == null || "null".equals(username) ? subject : username;
        return new UsernamePasswordAuthenticationToken(
                principal,
                null,
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + role))
        );
    }

    private boolean isPublicRequest(HttpServletRequest request) {
        DispatcherType dispatcherType = request.getDispatcherType();
        if (dispatcherType == DispatcherType.ERROR || dispatcherType == DispatcherType.ASYNC) {
            return true;
        }
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = request.getRequestURI();
        if ("/error".equals(path)) {
            return true;
        }
        return PUBLIC_PATHS.contains(path) || PUBLIC_PREFIXES.stream().anyMatch(path::startsWith);
    }

    private String extractBearerToken(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return null;
        }
        String token = authorization.substring(7).trim();
        return token.isEmpty() ? null : token;
    }

    private void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"code\":401,\"message\":\"" + message + "\",\"data\":null}");
    }
}
