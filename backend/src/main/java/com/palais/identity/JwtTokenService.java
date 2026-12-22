package com.palais.identity;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.palais.entity.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

@Service
public class JwtTokenService {

    private final byte[] secretBytes;
    private final String issuer;
    private final String audience;
    private final long accessTtlSeconds;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Base64.Encoder b64Url = Base64.getUrlEncoder().withoutPadding();
    private final Base64.Decoder b64UrlDec = Base64.getUrlDecoder();

    public JwtTokenService(
            @Value("${cloud-rasoi.jwt.secret:}") String configuredSecret,
            @Value("${cloud-rasoi.jwt.issuer:cloud-rasoi-local}") String issuer,
            @Value("${cloud-rasoi.jwt.audience:cloud-rasoi-web}") String audience,
            @Value("${cloud-rasoi.jwt.access-ttl-seconds:900}") long accessTtlSeconds) {
        if (configuredSecret != null && configuredSecret.length() >= 32) {
            this.secretBytes = configuredSecret.getBytes(StandardCharsets.UTF_8);
        } else {
            byte[] random = new byte[32];
            new SecureRandom().nextBytes(random);
            this.secretBytes = random;
        }
        this.issuer = issuer;
        this.audience = audience;
        this.accessTtlSeconds = accessTtlSeconds;
    }

    public String createAccessToken(User user) {
        long now = Instant.now().getEpochSecond();
        Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("iss", issuer);
        payload.put("aud", audience);
        payload.put("sub", String.valueOf(user.getId()));
        payload.put("pid", user.getPublicId());
        payload.put("usr", user.getUsername());
        payload.put("role", user.getRole());
        if (user.getAssignedKitchenId() != null) {
            payload.put("kid", user.getAssignedKitchenId());
        }
        payload.put("iat", now);
        payload.put("exp", now + accessTtlSeconds);
        try {
            String h = b64Url.encodeToString(objectMapper.writeValueAsBytes(header));
            String p = b64Url.encodeToString(objectMapper.writeValueAsBytes(payload));
            String signingInput = h + "." + p;
            String sig = b64Url.encodeToString(hmacSha256(signingInput));
            return signingInput + "." + sig;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to sign access token", e);
        }
    }

    public Optional<Map<String, Object>> verifyAccessToken(String token) {
        try {
            if (token == null || token.isBlank()) return Optional.empty();
            String[] parts = token.split("\\.");
            if (parts.length != 3) return Optional.empty();
            String signingInput = parts[0] + "." + parts[1];
            byte[] expected = hmacSha256(signingInput);
            byte[] actual = b64UrlDec.decode(parts[2]);
            if (!MessageDigest.isEqual(expected, actual)) return Optional.empty();

            Map<String, Object> header = objectMapper.readValue(b64UrlDec.decode(parts[0]), new TypeReference<>() {});
            if (!"HS256".equals(header.get("alg"))) return Optional.empty();

            Map<String, Object> claims = objectMapper.readValue(b64UrlDec.decode(parts[1]), new TypeReference<>() {});
            if (!issuer.equals(claims.get("iss"))) return Optional.empty();
            if (!audience.equals(claims.get("aud"))) return Optional.empty();
            long exp = ((Number) claims.get("exp")).longValue();
            if (Instant.now().getEpochSecond() >= exp) return Optional.empty();
            return Optional.of(claims);
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    public long getAccessTtlSeconds() {
        return accessTtlSeconds;
    }

    public String hashOpaqueToken(String rawToken) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return b64Url.encodeToString(digest);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public String generateOpaqueToken() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return b64Url.encodeToString(bytes);
    }

    private byte[] hmacSha256(String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secretBytes, "HmacSHA256"));
        return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }
}
