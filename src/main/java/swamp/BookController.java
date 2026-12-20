package swamp;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.ContextValue;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;
import swamp.model.Author;
import swamp.model.Book;

import java.util.List;

@Controller
public class BookController {
    private final LibraryRepository library;
    private final BookService service;
    private final Sessions sessions;

    public BookController(LibraryRepository library, BookService service, Sessions sessions) {
        this.library = library;
        this.service = service;
        this.sessions = sessions;
    }

    @QueryMapping
    public List<Book> books(@Argument int limit, @Argument int offset) {
        return library.books(new Page(limit, offset));
    }

    @QueryMapping
    public Book book(@Argument String id) {
        return library.book(id);
    }

    @QueryMapping
    public List<Author> authors(@Argument int limit, @Argument int offset) {
        return library.authors(new Page(limit, offset));
    }

    @SchemaMapping(typeName = "Book", field = "author")
    public Author author(Book book) {
        return book.authorId() == null ? null : library.author(book.authorId());
    }

    @MutationMapping
    public Book addBook(@Argument String title,
                        @Argument Integer publishingYear,
                        @Argument String isbn,
                        @Argument String authorId,
                        @ContextValue String authorization) {
        sessions.requireLogin(authorization);
        return service.addBook(title, publishingYear, isbn, authorId);
    }

    @MutationMapping
    public boolean removeBook(@Argument String id, @ContextValue String authorization) {
        sessions.requireLogin(authorization);
        return library.delete(id);
    }
}
