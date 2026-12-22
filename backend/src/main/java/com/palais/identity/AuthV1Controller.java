package com.palais.identity;

import com.palais.entity.User;
import com.palais.platform.RefreshSession;
import com.palais.platform.RefreshSessionRepository;
import com.palais.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthV1Controller {

    private static final String REFRESH_COOKIE = "cr_refresh";

    private final UserRepository userRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final boolean secureCookie;
    private final long refreshTtlSeconds;

    public AuthV1Controller(
            UserRepository userRepository,
            RefreshSessionRepository refreshSessionRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            @Value("${cloud-rasoi.cookie.secure:false}") boolean secureCookie,
            @Value("${cloud-rasoi.jwt.refresh-ttl-seconds:604800}") long refreshTtlSeconds) {
        this.userRepository = userRepository;
        this.refreshSessionRepository = refreshSessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.secureCookie = secureCookie;
        this.refreshTtlSeconds = refreshTtlSeconds;
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf() {
        return Map.of("csrfToken", UUID.randomUUID().toString(), "headerName", "X-XSRF-TOKEN");
    }

    @PostMapping("/register")
    @Transactional
    public ResponseEntity<Map<String, Object>> register(@RequestBody RegisterRequest req, HttpServletResponse response) {
        if (req.username() == null || req.username().trim().length() < 3) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Username must be at least 3 characters.");
        }
        if (req.password() == null || req.password().length() < 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be at least 8 characters.");
        }
        String username = req.username().trim().toLowerCase();
        if (userRepository.existsByUsername(username)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this username already exists.");
        }
        String email = req.email() != null && !req.email().isBlank() ? req.email().trim().toLowerCase() : null;
        if (email != null && userRepository.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists.");
        }

        // Never grant elevated role from registration body
        User user = User.builder()
                .publicId("u_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12))
                .username(username)
                .password(passwordEncoder.encode(req.password()))
                .email(email)
                .phone(req.phone())
                .address(req.address())
                .role("CUSTOMER")
                .resetRequired(false)
                .build();
        User saved = userRepository.save(user);

        return issueSessionResponse(saved, HttpStatus.CREATED, response);
    }

    @PostMapping("/login")
    @Transactional
    public ResponseEntity<Map<String, Object>> login(@RequestBody LoginRequest req, HttpServletResponse response) {
        if (req.username() == null || req.username().isBlank() || req.password() == null || req.password().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Username and password are required.");
        }
        String lookup = req.username().trim().toLowerCase();
        User user = userRepository.findByUsername(lookup)
                .or(() -> userRepository.findByEmailIgnoreCase(lookup))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password."));

        if (!passwordEncoder.matches(req.password(), user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password.");
        }

        return issueSessionResponse(user, HttpStatus.OK, response);
    }

    @PostMapping("/refresh")
    @Transactional
    public ResponseEntity<Map<String, Object>> refresh(HttpServletRequest request, HttpServletResponse response) {
        String raw = extractCookie(request, REFRESH_COOKIE);
        if (raw == null || raw.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "No active session.");
        }
        String hash = jwtTokenService.hashOpaqueToken(raw);
        RefreshSession session = refreshSessionRepository.findByTokenHash(hash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid session."));

        if (session.isRevoked() || Instant.now().isAfter(session.getExpiresAt())) {
            // Reuse detection: revoke whole family
            List<RefreshSession> family = refreshSessionRepository.findByFamilyId(session.getFamilyId());
            family.forEach(s -> s.setRevoked(true));
            refreshSessionRepository.saveAll(family);
            clearRefreshCookie(response);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Session expired. Please sign in again.");
        }

        session.setRevoked(true);
        refreshSessionRepository.save(session);

        User user = userRepository.findById(session.getUserId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account unavailable."));

        String newRaw = jwtTokenService.generateOpaqueToken();
        RefreshSession next = RefreshSession.builder()
                .userId(user.getId())
                .tokenHash(jwtTokenService.hashOpaqueToken(newRaw))
                .familyId(session.getFamilyId())
                .expiresAt(Instant.now().plusSeconds(refreshTtlSeconds))
                .revoked(false)
                .build();
        refreshSessionRepository.save(next);
        setRefreshCookie(response, newRaw);

        return ResponseEntity.ok(Map.of(
                "accessToken", jwtTokenService.createAccessToken(user),
                "expiresIn", jwtTokenService.getAccessTtlSeconds(),
                "user", toSafeUserDto(user)
        ));
    }

    @PostMapping("/logout")
    @Transactional
    public ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        String raw = extractCookie(request, REFRESH_COOKIE);
        if (raw != null && !raw.isBlank()) {
            refreshSessionRepository.findByTokenHash(jwtTokenService.hashOpaqueToken(raw)).ifPresent(session -> {
                List<RefreshSession> family = refreshSessionRepository.findByFamilyId(session.getFamilyId());
                family.forEach(s -> s.setRevoked(true));
                refreshSessionRepository.saveAll(family);
            });
        }
        clearRefreshCookie(response);
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<Map<String, Object>> issueSessionResponse(User user, HttpStatus status, HttpServletResponse response) {
        String raw = jwtTokenService.generateOpaqueToken();
        RefreshSession session = RefreshSession.builder()
                .userId(user.getId())
                .tokenHash(jwtTokenService.hashOpaqueToken(raw))
                .familyId(UUID.randomUUID().toString())
                .expiresAt(Instant.now().plusSeconds(refreshTtlSeconds))
                .revoked(false)
                .build();
        refreshSessionRepository.save(session);
        setRefreshCookie(response, raw);

        return ResponseEntity.status(status).body(Map.of(
                "accessToken", jwtTokenService.createAccessToken(user),
                "expiresIn", jwtTokenService.getAccessTtlSeconds(),
                "user", toSafeUserDto(user)
        ));
    }

    private void setRefreshCookie(HttpServletResponse response, String token) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE, token)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(refreshTtlSeconds)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private void clearRefreshCookie(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE, "")
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private String extractCookie(HttpServletRequest request, String name) {
        if (request.getCookies() == null) return null;
        for (Cookie c : request.getCookies()) {
            if (name.equals(c.getName())) return c.getValue();
        }
        return null;
    }

    public static Map<String, Object> toSafeUserDto(User u) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", u.getId());
        dto.put("publicId", u.getPublicId());
        dto.put("username", u.getUsername());
        dto.put("email", u.getEmail());
        dto.put("phone", u.getPhone());
        dto.put("address", u.getAddress());
        dto.put("role", u.getRole());
        dto.put("assignedKitchenId", u.getAssignedKitchenId());
        dto.put("assignedZone", u.getAssignedZone());
        return dto;
    }

    public record RegisterRequest(String username, String password, String email, String phone, String address) {}
    public record LoginRequest(String username, String password) {}
}
