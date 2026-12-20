package swamp;

import graphql.analysis.MaxQueryComplexityInstrumentation;
import graphql.analysis.MaxQueryDepthInstrumentation;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class QueryLimits {
    @Bean
    MaxQueryDepthInstrumentation depthLimit() {
        // Leave room for GraphiQL's schema exploration query.
        return new MaxQueryDepthInstrumentation(20);
    }

    @Bean
    MaxQueryComplexityInstrumentation complexityLimit() {
        return new MaxQueryComplexityInstrumentation(500, (field, childCost) -> {
            // Count a list's selected fields once per requested row.
            if (field.getArguments().get("limit") instanceof Integer limit) {
                int rows = Math.clamp(limit, 1, Page.MAX_LIMIT);
                return 1 + rows * childCost;
            }
            return 1 + childCost;
        });
    }
}
