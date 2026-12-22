package com.palais.identity.phoneemail;

import com.palais.entity.User;
import com.palais.identity.JwtTokenService;
import com.palais.platform.RefreshSession;
import com.palais.platform.RefreshSessionRepository;
import com.palais.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/auth/phone-email")
public class PhoneEmailAuthController {

    private static final Logger log = LoggerFactory.getLogger(PhoneEmailAuthController.class);
    private static final String ATTEMPT_COOKIE = "cr_pe_attempt";
    private static final String REFRESH_COOKIE = "cr_refresh";
    private static final int MAX_TOKEN_LENGTH = 2048;

    private final SecureRandom secureRandom = new SecureRandom();
    private final PhoneEmailProperties props;
    private final PhoneEmailHttpAdapter adapter;
    private final PhoneEmailAttemptRepository attemptRepo;
    private final VerifiedPhoneIdentityRepository identityRepo;
    private final UserRepository userRepo;
    private final RefreshSessionRepository refreshRepo;
    private final JwtTokenService jwtTokenService;
    private final PasswordEncoder passwordEncoder;
    private final boolean secureCookie;
    private final long refreshTtlSeconds;

    public PhoneEmailAuthController(
            PhoneEmailProperties props,
            PhoneEmailHttpAdapter adapter,
            PhoneEmailAttemptRepository attemptRepo,
            VerifiedPhoneIdentityRepository identityRepo,
            UserRepository userRepo,
            RefreshSessionRepository refreshRepo,
            JwtTokenService jwtTokenService,
            PasswordEncoder passwordEncoder,
            @Value("${cloud-rasoi.cookie.secure:false}") boolean secureCookie,
            @Value("${cloud-rasoi.jwt.refresh-ttl-seconds:604800}") long refreshTtlSeconds) {
        this.props = props;
        this.adapter = adapter;
        this.attemptRepo = attemptRepo;
        this.identityRepo = identityRepo;
        this.userRepo = userRepo;
        this.refreshRepo = refreshRepo;
        this.jwtTokenService = jwtTokenService;
        this.passwordEncoder = passwordEncoder;
        this.secureCookie = secureCookie;
        this.refreshTtlSeconds = refreshTtlSeconds;
    }

    /**
     * Exposes ONLY a safe capability flag to the UI (no clientId or secrets when disabled).
     */
    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of("enabled", props.isConfiguredAndUsable());
    }

    @PostMapping("/start")
    @Transactional
    public ResponseEntity<Map<String, Object>> start(
            @RequestBody(required = false) StartRequest req,
            HttpServletResponse response) {
        if (!props.isConfiguredAndUsable()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("code", "PROVIDER_UNAVAILABLE", "message", "Phone sign-in is temporarily unavailable. Please use another sign-in option."));
        }

        String dest = (req != null && "CHECKOUT".equalsIgnoreCase(req.destination())) ? "CHECKOUT" : "LOGIN";
        String attemptId = "pea_" + generateHexToken(16);
        String browserBinding = generateHexToken(24);
        String stateToken = generateHexToken(24);
        Instant expiresAt = Instant.now().plusSeconds(props.getAttemptTtlSeconds());

        attemptRepo.save(PhoneEmailAttempt.builder()
                .attemptId(attemptId)
                .browserHash(jwtTokenService.hashOpaqueToken(browserBinding))
                .stateHash(jwtTokenService.hashOpaqueToken(stateToken))
                .destination(dest)
                .status("PENDING")
                .expiresAt(expiresAt)
                .build());

        ResponseCookie attemptCookie = ResponseCookie.from(ATTEMPT_COOKIE, attemptId + "." + browserBinding)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/api/auth/phone-email")
                .maxAge(props.getAttemptTtlSeconds())
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, attemptCookie.toString());

        URI authUri = UriComponentsBuilder.fromHttpUrl("https://www.phone.email/auth/log-in")
                .queryParam("client_id", props.getClientId())
                .queryParam("redirect_url", props.getCallbackUrl())
                .encode()
                .build()
                .toUri();

        return ResponseEntity.ok(Map.of(
                "authorizationUrl", authUri.toString(),
                "destination", dest,
                "expiresInSeconds", props.getAttemptTtlSeconds()
        ));
    }

    /**
     * Direct backend callback from Phone.Email.
     * Always sets no-store & no-referrer, redacts query params, and returns 303 to a clean internal URL.
     */
    @GetMapping("/callback")
    public ResponseEntity<Void> callback(
            @RequestParam(value = "access_token", required = false) List<String> accessTokens,
            HttpServletRequest request,
            HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Referrer-Policy", "no-referrer");

        if (!props.isConfiguredAndUsable()) {
            clearAttemptCookie(response);
            return redirectDone("unavailable");
        }

        // Reject missing, repeated, or oversized token parameter
        if (accessTokens == null || accessTokens.size() != 1) {
            clearAttemptCookie(response);
            return redirectDone("cancelled");
        }
        String accessToken = accessTokens.get(0);
        if (accessToken == null || accessToken.isBlank() || accessToken.length() > MAX_TOKEN_LENGTH) {
            clearAttemptCookie(response);
            return redirectDone("invalid");
        }

        // Parse browser-bound attempt cookie
        String cookieVal = extractCookie(request, ATTEMPT_COOKIE);
        if (cookieVal == null || !cookieVal.contains(".")) {
            clearAttemptCookie(response);
            return redirectDone("invalid");
        }
        String[] parts = cookieVal.split("\\.", 2);
        String attemptId = parts[0];
        String browserBinding = parts[1];

        // 1. Atomic single-use claim before external network call
        Optional<PhoneEmailAttempt> claimedOpt = claimPendingAttempt(attemptId, browserBinding);
        if (claimedOpt.isEmpty()) {
            clearAttemptCookie(response);
            return redirectDone("invalid");
        }
        PhoneEmailAttempt attempt = claimedOpt.get();

        // 2. Reject replayed credential digest
        String tokenDigest = jwtTokenService.hashOpaqueToken(accessToken);
        if (attemptRepo.existsByTokenDigest(tokenDigest)) {
            markFailed(attemptId);
            clearAttemptCookie(response);
            return redirectDone("invalid");
        }

        // 3. Exchange token OUTSIDE database transaction
        PhoneEmailHttpAdapter.VerifiedPhoneResult verified = adapter.exchangeAccessToken(accessToken, props.getClientId());
        if (!verified.ok()) {
            markFailed(attemptId);
            clearAttemptCookie(response);
            String mapped = "RATE_LIMITED".equals(verified.errorCode()) ? "rate_limited"
                    : ("TIMEOUT".equals(verified.errorCode()) || "PROVIDER_ERROR".equals(verified.errorCode())) ? "unavailable"
                    : "invalid";
            return redirectDone(mapped);
        }

        // 4. Consume proof & resolve customer identity inside a short transaction
        String outcome = consumeAndResolveLogin(attemptId, tokenDigest, verified.phoneE164(), attempt.getDestination(), response);
        clearAttemptCookie(response);
        return redirectDone(outcome);
    }

    @Transactional
    protected Optional<PhoneEmailAttempt> claimPendingAttempt(String attemptId, String browserBinding) {
        Optional<PhoneEmailAttempt> opt = attemptRepo.findById(attemptId);
        if (opt.isEmpty()) return Optional.empty();
        PhoneEmailAttempt a = opt.get();
        if (!"PENDING".equals(a.getStatus())) return Optional.empty();
        if (Instant.now().isAfter(a.getExpiresAt())) {
            a.setStatus("FAILED");
            attemptRepo.save(a);
            return Optional.empty();
        }
        String expectedHash = jwtTokenService.hashOpaqueToken(browserBinding);
        if (!expectedHash.equals(a.getBrowserHash())) return Optional.empty();
        a.setStatus("CLAIMED");
        return Optional.of(attemptRepo.save(a));
    }

    @Transactional
    protected void markFailed(String attemptId) {
        attemptRepo.findById(attemptId).ifPresent(a -> {
            a.setStatus("FAILED");
            attemptRepo.save(a);
        });
    }

    @Transactional
    protected String consumeAndResolveLogin(String attemptId, String tokenDigest, String phoneE164, String dest, HttpServletResponse response) {
        PhoneEmailAttempt attempt = attemptRepo.findById(attemptId).orElse(null);
        if (attempt == null || !"CLAIMED".equals(attempt.getStatus())) {
            return "invalid";
        }
        if (attemptRepo.existsByTokenDigest(tokenDigest)) {
            attempt.setStatus("FAILED");
            attemptRepo.save(attempt);
            return "invalid";
        }

        String localDigits = phoneE164.startsWith("+91") ? phoneE164.substring(3) : phoneE164;

        // Rule 1: Existing verified phone identity
        Optional<VerifiedPhoneIdentity> existingVerified = identityRepo.findByPhoneE164(phoneE164);
        User user;
        if (existingVerified.isPresent()) {
            user = userRepo.findById(existingVerified.get().getUserId()).orElse(null);
            if (user == null || !"CUSTOMER".equals(user.getRole())) {
                attempt.setStatus("FAILED");
                attemptRepo.save(attempt);
                return "review_required";
            }
        } else {
            // Rule 2: Block auto-linking unverified legacy / privileged collisions
            boolean collision = userRepo.findAll().stream()
                    .anyMatch(u -> localDigits.equals(u.getPhone()) || phoneE164.equals(u.getPhone()));
            if (collision) {
                attempt.setStatus("FAILED");
                attemptRepo.save(attempt);
                return "review_required";
            }

            // Rule 3: Create one least-privileged CUSTOMER account
            String uname = "user_" + localDigits.substring(localDigits.length() - 4);
            while (userRepo.existsByUsername(uname)) {
                uname = "user_" + (1000 + secureRandom.nextInt(9000));
            }
            user = userRepo.save(User.builder()
                    .publicId("u_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12))
                    .username(uname)
                    .password(passwordEncoder.encode(UUID.randomUUID().toString() + "!PE"))
                    .phone(localDigits)
                    .role("CUSTOMER")
                    .resetRequired(false)
                    .build());

            identityRepo.save(VerifiedPhoneIdentity.builder()
                    .userId(user.getId())
                    .phoneE164(phoneE164)
                    .provider("PHONE_EMAIL")
                    .verifiedAt(Instant.now())
                    .build());
        }

        attempt.setStatus("VERIFIED");
        attempt.setTokenDigest(tokenDigest);
        attempt.setUserId(user.getId());
        attemptRepo.save(attempt);

        // Issue HttpOnly refresh cookie matching existing auth session lifecycle
        String rawRefresh = jwtTokenService.generateOpaqueToken();
        refreshRepo.save(RefreshSession.builder()
                .userId(user.getId())
                .tokenHash(jwtTokenService.hashOpaqueToken(rawRefresh))
                .familyId(UUID.randomUUID().toString())
                .expiresAt(Instant.now().plusSeconds(refreshTtlSeconds))
                .revoked(false)
                .build());

        ResponseCookie refreshCookie = ResponseCookie.from(REFRESH_COOKIE, rawRefresh)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(refreshTtlSeconds)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie.toString());

        log.info("Phone.Email customer verification succeeded [dest={}]", dest);
        return "success";
    }

    private ResponseEntity<Void> redirectDone(String result) {
        String cleanUrl = props.getFrontendSuccessUrl() + "?result=" + result;
        return ResponseEntity.status(HttpStatus.SEE_OTHER)
                .header(HttpHeaders.LOCATION, cleanUrl)
                .header("Cache-Control", "no-store")
                .header("Referrer-Policy", "no-referrer")
                .build();
    }

    private void clearAttemptCookie(HttpServletResponse response) {
        ResponseCookie clear = ResponseCookie.from(ATTEMPT_COOKIE, "")
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/api/auth/phone-email")
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, clear.toString());
    }

    private String extractCookie(HttpServletRequest req, String name) {
        if (req.getCookies() == null) return null;
        for (Cookie c : req.getCookies()) {
            if (name.equals(c.getName())) return c.getValue();
        }
        return null;
    }

    private String generateHexToken(int bytes) {
        byte[] buf = new byte[bytes];
        secureRandom.nextBytes(buf);
        return HexFormat.of().formatHex(buf);
    }

    public record StartRequest(String destination) {}
}
