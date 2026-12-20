package swamp;

import graphql.GraphQLError;
import graphql.GraphqlErrorException;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.ContextValue;
import org.springframework.graphql.data.method.annotation.GraphQlExceptionHandler;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.server.WebGraphQlInterceptor;
import org.springframework.http.HttpHeaders;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;

import java.time.Clock;

@Controller
public class AuthController {
    private final Sessions sessions;
    private final MinuteLimiter logins;

    public AuthController(Sessions sessions, Clock clock) {
        this.sessions = sessions;
        this.logins = new MinuteLimiter(5, clock);
    }

    // Make the HTTP header available to resolvers without adding it to the SDL.
    @Bean
    WebGraphQlInterceptor authorizationHeader() {
        return (request, chain) -> {
            String header = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
            var address = request.getRemoteAddress();
            String ip = address == null ? "unknown" : address.getHostString();
            request.configureExecutionInput((input, builder) -> builder
                    .graphQLContext(context -> context.put("authorization", header == null ? "" : header)
                            .put("clientIp", ip))
                    .build());
            return chain.next(request);
        };
    }

    @MutationMapping
    public String login(@Argument String username, @Argument String password, @ContextValue String clientIp) {
        // Count each login, including multiple login fields in one GraphQL request.
        if (!logins.allow(clientIp)) {
            throw GraphqlErrorException.newErrorException()
                    .errorClassification(graphql.ErrorClassification.errorClassification("RATE_LIMITED"))
                    .message("Too many login attempts. Try again next minute.").build();
        }
        return sessions.login(username, password);
    }

    @MutationMapping
    public boolean logout(@ContextValue String authorization) {
        return sessions.logout(authorization);
    }
}

@ControllerAdvice
class ApiErrors {
    @GraphQlExceptionHandler
    GraphQLError handle(GraphqlErrorException error, graphql.schema.DataFetchingEnvironment env) {
        return GraphQLError.newError().message(error.getMessage()).errorType(error.getErrorType())
                .path(env.getExecutionStepInfo().getPath()).build();
    }
}
