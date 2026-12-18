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

@Controller
public class AuthController {
    private final Sessions sessions;

    public AuthController(Sessions sessions) {
        this.sessions = sessions;
    }

    // Make the HTTP header available to resolvers without adding it to the SDL.
    @Bean
    WebGraphQlInterceptor authorizationHeader() {
        return (request, chain) -> {
            String header = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
            request.configureExecutionInput((input, builder) -> builder
                    .graphQLContext(context -> context.put("authorization", header == null ? "" : header))
                    .build());
            return chain.next(request);
        };
    }

    @MutationMapping
    public String login(@Argument String username, @Argument String password) {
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
