package com.researchmind.api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.researchmind.api.model.AuthResponse;
import com.researchmind.api.model.UserProfile;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Service
public class AuthService {
    private final String issuer;
    private final String secret;
    private final long ttlSeconds;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public AuthService(
            @Value("${researchmind.jwt.issuer}") String issuer,
            @Value("${researchmind.jwt.secret}") String secret,
            @Value("${researchmind.jwt.ttl-minutes}") long ttlMinutes
    ) {
        this.issuer = issuer;
        this.secret = secret;
        this.ttlSeconds = ttlMinutes * 60;
    }

    public AuthResponse login(String email, String password) {
        if (email.isBlank() || password.isBlank()) {
            throw new IllegalArgumentException("Email and password are required");
        }

        UserProfile user = new UserProfile(
                "U-1001",
                displayName(email),
                email,
                "Researcher",
                "Find trustworthy research directions"
        );
        List<String> roles = List.of("ROLE_RESEARCHER");
        return new AuthResponse(createToken(user.email(), roles), user, roles);
    }

    public JwtPrincipal validate(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                return null;
            }

            String signedContent = parts[0] + "." + parts[1];
            String expected = base64Url(hmac(signedContent));
            if (!constantTimeEquals(expected, parts[2])) {
                return null;
            }

            Map<?, ?> payload = objectMapper.readValue(base64UrlDecode(parts[1]), Map.class);
            if (!issuer.equals(payload.get("iss"))) {
                return null;
            }

            Number exp = (Number) payload.get("exp");
            if (exp == null || exp.longValue() < Instant.now().getEpochSecond()) {
                return null;
            }

            Object rawRoles = payload.get("roles");
            List<String> roles = rawRoles instanceof List<?> values
                    ? values.stream().map(String::valueOf).toList()
                    : List.of("ROLE_RESEARCHER");
            return new JwtPrincipal((String) payload.get("sub"), roles);
        } catch (Exception ignored) {
            return null;
        }
    }

    private String createToken(String subject, List<String> roles) {
        try {
            String header = base64Url(objectMapper.writeValueAsBytes(Map.of("alg", "HS256", "typ", "JWT")));
            long now = Instant.now().getEpochSecond();
            String payload = base64Url(objectMapper.writeValueAsBytes(Map.of(
                    "iss", issuer,
                    "sub", subject,
                    "roles", roles,
                    "iat", now,
                    "exp", now + ttlSeconds
            )));
            String signedContent = header + "." + payload;
            return signedContent + "." + base64Url(hmac(signedContent));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to create token", exception);
        }
    }

    private byte[] hmac(String value) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
    }

    private String base64Url(byte[] value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    private byte[] base64UrlDecode(String value) {
        return Base64.getUrlDecoder().decode(value);
    }

    private boolean constantTimeEquals(String left, String right) {
        return MessageDigestHelper.equals(left.getBytes(StandardCharsets.UTF_8), right.getBytes(StandardCharsets.UTF_8));
    }

    private String displayName(String email) {
        String local = email.split("@")[0].replace(".", " ").replace("_", " ").trim();
        if (local.isBlank()) {
            return "ResearchMind User";
        }
        return Character.toUpperCase(local.charAt(0)) + local.substring(1);
    }

    public record JwtPrincipal(String subject, List<String> roles) {
    }
}
