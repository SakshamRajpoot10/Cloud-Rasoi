package com.palais.identity;

import com.palais.entity.User;
import com.palais.platform.RefreshSession;
import com.palais.platform.RefreshSessionRepository;
import com.palais.repository.UserRepository;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/v1/auth")
public class OtpAuthV1Controller {

    private static final Logger log = LoggerFactory.getLogger(OtpAuthV1Controller.class);
    private static final String REFRESH_COOKIE = "cr_refresh";
    private static final int OTP_TTL_SECONDS = 300;
    private static final int MAX_ATTEMPTS = 5;

    private final SecureRandom secureRandom = new SecureRandom();
    private final OtpChallengeRepository otpRepository;
    private final UserRepository userRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final boolean devPreviewEnabled;
    private final boolean secureCookie;
    private final long refreshTtlSeconds;

    public OtpAuthV1Controller(
            OtpChallengeRepository otpRepository,
            UserRepository userRepository,
            RefreshSessionRepository refreshSessionRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            @Value("${cloud-rasoi.otp.dev-preview:false}") boolean devPreviewEnabled,
            @Value("${cloud-rasoi.cookie.secure:false}") boolean secureCookie,
            @Value("${cloud-rasoi.jwt.refresh-ttl-seconds:604800}") long refreshTtlSeconds) {
        this.otpRepository = otpRepository;
        this.userRepository = userRepository;
        this.refreshSessionRepository = refreshSessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.devPreviewEnabled = devPreviewEnabled;
        this.secureCookie = secureCookie;
        this.refreshTtlSeconds = refreshTtlSeconds;
    }

    @PostMapping("/otp/request")
    @Transactional
    public ResponseEntity<Map<String, Object>> requestOtp(
            @RequestBody OtpRequest req,
            @AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal) {
        String channel = req.channel() != null ? req.channel().trim().toUpperCase() : "PHONE";
        String purpose = req.purpose() != null ? req.purpose().trim().toUpperCase() : "LOGIN";
        if (!Set.of("PHONE", "EMAIL").contains(channel)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Channel must be PHONE or EMAIL.");
        }
        if (!Set.of("LOGIN", "LINK_PHONE", "RECOVERY").contains(purpose)) {
            purpose = "LOGIN";
        }
        if ("LINK_PHONE".equals(purpose)) {
            if (principal == null) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Please sign in with your email first before linking a phone number.");
            }
            channel = "PHONE";
        }

        String normalized = normalizeTarget(channel, req.target());
        String code = String.format("%06d", secureRandom.nextInt(1_000_000));
        String challengeId = "otp_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        Instant expiresAt = Instant.now().plusSeconds(OTP_TTL_SECONDS);

        otpRepository.save(OtpChallenge.builder()
                .challengeId(challengeId)
                .channel(channel)
                .target(normalized)
                .purpose(purpose)
                .codeHash(passwordEncoder.encode(code))
                .userId(principal != null ? principal.userId() : null)
                .attempts(0)
                .consumed(false)
                .expiresAt(expiresAt)
                .build());

        if (devPreviewEnabled) {
            log.info("[LOCAL OTP PREVIEW] {} {} ({}) => {}", channel, maskTarget(channel, normalized), purpose, code);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("challengeId", challengeId);
        body.put("channel", channel);
        body.put("purpose", purpose);
        body.put("maskedTarget", maskTarget(channel, normalized));
        body.put("expiresInSeconds", OTP_TTL_SECONDS);
        body.put("deliveryMode", devPreviewEnabled ? "LOCAL_PREVIEW" : "LIVE_GATEWAY");
        body.put("message", devPreviewEnabled
                ? "OTP generated in local preview mode (configure SMS/Email provider for real delivery)."
                : "A 6-digit OTP has been sent to " + maskTarget(channel, normalized) + ".");
        if (devPreviewEnabled) {
            body.put("demoOtp", code);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    @PostMapping("/forgot-password")
    @Transactional
    public ResponseEntity<Map<String, Object>> forgotPassword(
            @RequestBody Map<String, String> body,
            @AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal) {
        String identifier = body.getOrDefault("identifier", body.getOrDefault("email", body.getOrDefault("phone", ""))).trim();
        if (identifier.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please enter your email ID or phone number.");
        }
        String channel = identifier.contains("@") ? "EMAIL" : "PHONE";
        return requestOtp(new OtpRequest(channel, identifier, "RECOVERY"), principal);
    }

    @PostMapping("/otp/verify")
    @Transactional
    public ResponseEntity<Map<String, Object>> verifyOtp(
            @RequestBody OtpVerifyRequest req,
            @AuthenticationPrincipal JwtAuthFilter.AuthPrincipal principal,
            HttpServletResponse response) {
        if (req.challengeId() == null || req.code() == null || !req.code().trim().matches("^\\d{6}$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please enter the valid 6-digit OTP.");
        }

        OtpChallenge challenge = otpRepository.findById(req.challengeId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "OTP challenge not found or expired."));

        if (challenge.isConsumed()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This OTP has already been used. Please request a new one.");
        }
        if (Instant.now().isAfter(challenge.getExpiresAt())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This OTP has expired. Please request a new one.");
        }
        if (challenge.getAttempts() >= MAX_ATTEMPTS) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many incorrect attempts. Please request a new OTP.");
        }

        challenge.setAttempts(challenge.getAttempts() + 1);
        if (!passwordEncoder.matches(req.code().trim(), challenge.getCodeHash())) {
            otpRepository.save(challenge);
            int remaining = Math.max(0, MAX_ATTEMPTS - challenge.getAttempts());
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid OTP. " + remaining + " attempt(s) remaining.");
        }

        challenge.setConsumed(true);
        otpRepository.save(challenge);

        // LINK_PHONE attaches and interconnects phone number to the logged-in email user
        if ("LINK_PHONE".equals(challenge.getPurpose())) {
            if (principal == null) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Session expired. Please sign in again.");
            }
            User current = userRepository.findById(principal.userId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found."));

            String phoneToLink = challenge.getTarget();
            Optional<User> existingPhoneUser = userRepository.findAll().stream()
                    .filter(u -> phoneToLink.equals(normalizePhoneQuiet(u.getPhone())))
                    .findFirst();
            if (existingPhoneUser.isPresent() && !existingPhoneUser.get().getId().equals(current.getId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "This phone number is already linked to another Cloud Rasoi account.");
            }
            current.setPhone(phoneToLink);
            User saved = userRepository.save(current);
            Map<String, Object> dto = new LinkedHashMap<>();
            dto.put("linked", true);
            dto.put("needsPhoneLink", false);
            dto.put("user", AuthV1Controller.toSafeUserDto(saved));
            dto.put("message", "Phone number verified and linked to your account!");
            return ResponseEntity.ok(dto);
        }

        // LOGIN or RECOVERY (passwordless — phone and email interconnected on same User record)
        User user;
        if ("PHONE".equals(challenge.getChannel())) {
            String phone = challenge.getTarget();
            user = userRepository.findAll().stream()
                    .filter(u -> phone.equals(normalizePhoneQuiet(u.getPhone())))
                    .findFirst()
                    .orElseGet(() -> createPasswordlessUser(null, phone, req.name()));
        } else {
            String email = challenge.getTarget();
            user = userRepository.findByEmailIgnoreCase(email)
                    .orElseGet(() -> createPasswordlessUser(email, null, req.name()));
        }

        String rawRefresh = jwtTokenService.generateOpaqueToken();
        refreshSessionRepository.save(RefreshSession.builder()
                .userId(user.getId())
                .tokenHash(jwtTokenService.hashOpaqueToken(rawRefresh))
                .familyId(UUID.randomUUID().toString())
                .expiresAt(Instant.now().plusSeconds(refreshTtlSeconds))
                .revoked(false)
                .build());

        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE, rawRefresh)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(refreshTtlSeconds)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());

        boolean needsPhoneLink = "EMAIL".equals(challenge.getChannel())
                && (user.getPhone() == null || user.getPhone().isBlank());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("accessToken", jwtTokenService.createAccessToken(user));
        out.put("expiresIn", jwtTokenService.getAccessTtlSeconds());
        out.put("user", AuthV1Controller.toSafeUserDto(user));
        out.put("needsPhoneLink", needsPhoneLink);
        out.put("verifiedChannel", challenge.getChannel());
        out.put("message", needsPhoneLink
                ? "Email verified! Please attach and verify your phone number to complete setup."
                : "Signed in securely via OTP!");
        return ResponseEntity.ok(out);
    }

    private User createPasswordlessUser(String email, String phone, String nameHint) {
        String base = (nameHint != null && !nameHint.isBlank())
                ? nameHint.trim().toLowerCase().replaceAll("[^a-z0-9]", "_")
                : (email != null ? email.substring(0, email.indexOf('@')).replaceAll("[^a-z0-9]", "_") : "user_" + phone.substring(Math.max(0, phone.length() - 4)));
        if (base.length() < 3) base = "cr_" + base;
        String username = base;
        while (userRepository.existsByUsername(username)) {
            username = base + "_" + (100 + secureRandom.nextInt(900));
        }
        return userRepository.save(User.builder()
                .publicId("u_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12))
                .username(username)
                .password(passwordEncoder.encode(UUID.randomUUID().toString() + "!OTP"))
                .email(email)
                .phone(phone)
                .role("CUSTOMER")
                .resetRequired(false)
                .build());
    }

    private String normalizeTarget(String channel, String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, channel.equals("PHONE") ? "Phone number is required." : "Email ID is required.");
        }
        if ("PHONE".equals(channel)) {
            String digits = raw.replaceAll("[^0-9]", "");
            if (digits.length() == 12 && digits.startsWith("91")) digits = digits.substring(2);
            if (!digits.matches("^[6-9]\\d{9}$")) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please enter a valid 10-digit Indian mobile number.");
            }
            return digits;
        }
        String email = raw.trim().toLowerCase();
        if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please enter a valid email address.");
        }
        return email;
    }

    private String normalizePhoneQuiet(String raw) {
        if (raw == null) return null;
        String d = raw.replaceAll("[^0-9]", "");
        if (d.length() == 12 && d.startsWith("91")) d = d.substring(2);
        return d;
    }

    private String maskTarget(String channel, String target) {
        if ("PHONE".equals(channel)) {
            return "+91 ••••••" + target.substring(target.length() - 4);
        }
        int at = target.indexOf('@');
        if (at <= 2) return target;
        return target.substring(0, 2) + "***" + target.substring(at);
    }

    public record OtpRequest(String channel, String target, String purpose) {}
    public record OtpVerifyRequest(String challengeId, String code, String name) {}
}
