package com.palais.identity.phoneemail;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * Real Phone.Email redirect-contract adapter.
 * Calls POST https://eapi.phone.email/getuser with multipart form fields (access_token, client_id).
 * Runs outside database transactions with bounded timeouts, redirects disabled, and no auto-retry.
 */
@Component
public class PhoneEmailHttpAdapter {

    private static final Logger log = LoggerFactory.getLogger(PhoneEmailHttpAdapter.class);
    private static final URI GET_USER_ENDPOINT = URI.create("https://eapi.phone.email/getuser");
    private static final int MAX_RESPONSE_BYTES = 16_384;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    public VerifiedPhoneResult exchangeAccessToken(String accessToken, String clientId) {
        String boundary = "----CloudRasoiPE" + UUID.randomUUID().toString().replace("-", "");
        String body = buildMultipartBody(boundary, accessToken, clientId);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(GET_USER_ENDPOINT)
                .timeout(Duration.ofSeconds(8))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();

        try {
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() == 429) {
                return VerifiedPhoneResult.error("RATE_LIMITED");
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Phone.Email getuser returned non-2xx status={}", response.statusCode());
                return VerifiedPhoneResult.error("PROVIDER_REJECTED");
            }
            byte[] bytes = response.body();
            if (bytes == null || bytes.length == 0 || bytes.length > MAX_RESPONSE_BYTES) {
                return VerifiedPhoneResult.error("MALFORMED_RESPONSE");
            }

            JsonNode root = objectMapper.readTree(bytes);
            int status = root.path("status").asInt(-1);
            if (status != 200 && !"200".equals(root.path("status").asText(""))) {
                return VerifiedPhoneResult.error("PROVIDER_REJECTED");
            }

            String countryCode = root.path("country_code").asText("").trim();
            String phoneNo = root.path("phone_no").asText("").trim();
            Optional<String> normalized = normalizeIndianMobile(countryCode, phoneNo);
            if (normalized.isEmpty()) {
                return VerifiedPhoneResult.error("INVALID_INDIAN_MOBILE");
            }
            return VerifiedPhoneResult.success(normalized.get());
        } catch (java.net.http.HttpTimeoutException e) {
            log.warn("Phone.Email getuser timed out");
            return VerifiedPhoneResult.error("TIMEOUT");
        } catch (Exception e) {
            log.warn("Phone.Email getuser exchange failed: {}", e.getClass().getSimpleName());
            return VerifiedPhoneResult.error("PROVIDER_ERROR");
        }
    }

    /**
     * Strictly normalizes and accepts ONLY Indian +91 mobile numbers (10 digits starting 6-9) in E.164 format.
     */
    public static Optional<String> normalizeIndianMobile(String rawCountryCode, String rawPhoneNo) {
        if (rawCountryCode == null || rawPhoneNo == null) return Optional.empty();
        String ccDigits = rawCountryCode.replaceAll("[^0-9]", "");
        String numDigits = rawPhoneNo.replaceAll("[^0-9]", "");

        if (!ccDigits.isEmpty() && !"91".equals(ccDigits)) {
            return Optional.empty();
        }
        if (numDigits.length() == 12 && numDigits.startsWith("91") && ccDigits.isEmpty()) {
            numDigits = numDigits.substring(2);
        }
        if (!numDigits.matches("^[6-9]\\d{9}$")) {
            return Optional.empty();
        }
        return Optional.of("+91" + numDigits);
    }

    private String buildMultipartBody(String boundary, String accessToken, String clientId) {
        StringBuilder sb = new StringBuilder();
        sb.append("--").append(boundary).append("\r\n")
          .append("Content-Disposition: form-data; name=\"access_token\"\r\n\r\n")
          .append(accessToken).append("\r\n")
          .append("--").append(boundary).append("\r\n")
          .append("Content-Disposition: form-data; name=\"client_id\"\r\n\r\n")
          .append(clientId).append("\r\n")
          .append("--").append(boundary).append("--\r\n");
        return sb.toString();
    }

    public record VerifiedPhoneResult(boolean ok, String phoneE164, String errorCode) {
        public static VerifiedPhoneResult success(String phoneE164) {
            return new VerifiedPhoneResult(true, phoneE164, null);
        }
        public static VerifiedPhoneResult error(String code) {
            return new VerifiedPhoneResult(false, null, code);
        }
    }
}
