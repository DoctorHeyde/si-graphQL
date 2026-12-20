package swamp;

import graphql.GraphqlErrorException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class RateLimitTest {
    // Keep tests independent of the actual minute boundary.
    private final Clock clock = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC);

    @Test
    void loginLimitCountsAttemptsByIp() {
        // Stand in for password verification so this test only exercises the limit.
        Sessions sessions = new Sessions(null, null) {
            @Override
            public String login(String username, String password) {
                return "test-token";
            }
        };
        var auth = new AuthController(sessions, clock);
        for (int i = 0; i < 5; i++) {
            assertEquals("test-token", auth.login("student", "password", "127.0.0.1"));
        }
        var error = assertThrows(GraphqlErrorException.class,
                () -> auth.login("librarian", "password", "127.0.0.1"));
        assertEquals("RATE_LIMITED", error.getErrorType().toString());
        assertEquals("test-token", auth.login("student", "password", "127.0.0.2"));
    }

    @Test
    void requestLimitReturns429() throws Exception {
        var filter = new ApiFilter(clock);
        for (int i = 1; i <= 61; i++) {
            var request = new MockHttpServletRequest("POST", "/graphql");
            request.setServletPath("/graphql");
            var response = new MockHttpServletResponse();
            filter.doFilter(request, response, new MockFilterChain());
            assertEquals(i <= 60 ? 200 : 429, response.getStatus());
        }
    }
}
