package com.palais.identity;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtTokenService jwtTokenService;

    public JwtAuthFilter(JwtTokenService jwtTokenService) {
        this.jwtTokenService = jwtTokenService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7).trim();
            Optional<Map<String, Object>> claimsOpt = jwtTokenService.verifyAccessToken(token);
            if (claimsOpt.isPresent()) {
                Map<String, Object> claims = claimsOpt.get();
                Long userId = Long.parseLong(String.valueOf(claims.get("sub")));
                String username = String.valueOf(claims.get("usr"));
                String role = String.valueOf(claims.get("role"));
                String kitchenId = claims.get("kid") != null ? String.valueOf(claims.get("kid")) : null;

                AuthPrincipal principal = new AuthPrincipal(userId, username, role, kitchenId);
                var auth = new UsernamePasswordAuthenticationToken(
                        principal,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + role))
                );
                SecurityContextHolder.getContext().setAuthentication(auth);
            }
        }
        filterChain.doFilter(request, response);
    }

    public record AuthPrincipal(Long userId, String username, String role, String assignedKitchenId) {}
}
