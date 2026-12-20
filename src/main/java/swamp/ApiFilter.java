package swamp;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;

@Component
public class ApiFilter extends OncePerRequestFilter {
    private final MinuteLimiter requests;

    public ApiFilter(Clock clock) {
        requests = new MinuteLimiter(60, clock);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        response.setHeader("X-Content-Type-Options", "nosniff");
        // GraphiQL is a separate HTML page that needs scripts. Only restrict the JSON API.
        if ("/graphql".equals(request.getServletPath())) {
            response.setHeader("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'");
            response.setHeader("Cache-Control", "no-store");
            if (!requests.allow(request.getRemoteAddr())) {
                response.setStatus(429);
                response.setHeader("Retry-After", "60");
                response.setContentType("application/json");
                response.getWriter().write("""
                        {"errors":[{"message":"Too many requests. Try again next minute."}]}
                        """);
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
