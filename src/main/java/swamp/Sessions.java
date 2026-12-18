package swamp;

import graphql.GraphqlErrorException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class Sessions {
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Instant> expiresAt = new ConcurrentHashMap<>();
    private final String demoPassword;

    public Sessions(@Value("${DEMO_PASSWORD:}") String demoPassword) {
        this.demoPassword = demoPassword;
    }

    public String login(String username, String password) {
        if (demoPassword.isBlank() || !"student".equals(username) || !demoPassword.equals(password)) {
            throw unauthorized();
        }

        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = Instant.now();
        expiresAt.values().removeIf(expiry -> !expiry.isAfter(now));
        expiresAt.put(hash(token), now.plus(Duration.ofMinutes(30)));
        return token;
    }

    public void requireLogin(String authorization) {
        Instant expiry = expiresAt.get(tokenHash(authorization));
        if (expiry == null || !expiry.isAfter(Instant.now())) {
            throw unauthorized();
        }
    }

    public boolean logout(String authorization) {
        Instant expiry = expiresAt.remove(tokenHash(authorization));
        return expiry != null && expiry.isAfter(Instant.now());
    }

    private String tokenHash(String authorization) {
        if (!authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            throw unauthorized();
        }
        return hash(authorization.substring(7).strip());
    }

    private String hash(String token) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(sha256.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private GraphqlErrorException unauthorized() {
        return GraphqlErrorException.newErrorException()
                .errorClassification(ErrorType.UNAUTHORIZED)
                .message("Invalid credentials or session").build();
    }
}
