package swamp;

import graphql.GraphqlErrorException;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.ContextValue;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Controller;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Controller
public class BookController {
    public record Book(String id, String title) {}

    private final Map<String, Book> books = new ConcurrentHashMap<>();
    private final Sessions sessions;

    public BookController(Sessions sessions) {
        this.sessions = sessions;
        books.put("1", new Book("1", "The Odyssey"));
    }

    @QueryMapping
    public List<Book> books() {
        return List.copyOf(books.values());
    }

    @QueryMapping
    public Book book(@Argument String id) {
        return books.get(id);
    }

    @MutationMapping
    public Book addBook(@Argument String title, @ContextValue String authorization) {
        sessions.requireLogin(authorization);
        if (title.isBlank()) {
            throw GraphqlErrorException.newErrorException()
                    .errorClassification(ErrorType.BAD_REQUEST)
                    .message("Title cannot be blank").build();
        }
        Book book = new Book(UUID.randomUUID().toString(), title.strip());
        books.put(book.id(), book);
        return book;
    }

    @MutationMapping
    public boolean removeBook(@Argument String id, @ContextValue String authorization) {
        sessions.requireLogin(authorization);
        return books.remove(id) != null;
    }
}
