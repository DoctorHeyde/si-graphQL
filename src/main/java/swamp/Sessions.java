package swamp;

import graphql.GraphqlErrorException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class Sessions {
    private final SecureRandom random = new SecureRandom();
    private final JdbcClient db;
    private final BCryptPasswordEncoder passwords;
    private record Account(String id, String passwordHash) {}

    public Sessions(JdbcClient db, BCryptPasswordEncoder passwords) {
        this.db = db;
        this.passwords = passwords;
    }

    public String login(String username, String password) {
        Account account = db.sql("SELECT id, password_hash FROM accounts WHERE username = ?")
                .param(username)
                .query((row, i) -> new Account(row.getString("id"), row.getString("password_hash")))
                .optional().orElseThrow(this::unauthorized);
        if (password.getBytes(StandardCharsets.UTF_8).length > 72 ||
                !passwords.matches(password, account.passwordHash())) {
            throw unauthorized();
        }

        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        db.sql("INSERT INTO login_sessions (token_hash, account_id, expires_at) VALUES (?, ?, ?)")
                .params(hash(token), account.id(), OffsetDateTime.now().plus(Duration.ofMinutes(30)))
                .update();
        return token;
    }

    public void requireLogin(String authorization) {
        db.sql("SELECT account_id FROM login_sessions WHERE token_hash = ? AND expires_at > CURRENT_TIMESTAMP")
                .param(tokenHash(authorization)).query(String.class).optional().orElseThrow(this::unauthorized);
    }

    public boolean logout(String authorization) {
        return db.sql("DELETE FROM login_sessions WHERE token_hash = ? AND expires_at > CURRENT_TIMESTAMP")
                .param(tokenHash(authorization)).update() == 1;
    }

    @Scheduled(fixedDelayString = "PT10M", initialDelayString = "PT10M")
    public void deleteExpiredSessions() {
        db.sql("DELETE FROM login_sessions WHERE expires_at <= CURRENT_TIMESTAMP").update();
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
