package swamp;

import graphql.GraphqlErrorException;
import org.springframework.graphql.execution.ErrorType;

public record Page(int limit, int offset) {
    public static final int MAX_LIMIT = 50;

    public Page {
        if (limit < 1 || limit > MAX_LIMIT || offset < 0) {
            throw GraphqlErrorException.newErrorException()
                    .errorClassification(ErrorType.BAD_REQUEST)
                    .message("Limit must be 1 to " + MAX_LIMIT + " and offset cannot be negative")
                    .build();
        }
    }
}
