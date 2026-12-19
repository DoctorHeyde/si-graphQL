package swamp;

import graphql.GraphqlErrorException;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Service;
import swamp.model.Book;

import java.util.UUID;

@Service
public class BookService {
    private final LibraryRepository library;

    public BookService(LibraryRepository library) {
        this.library = library;
    }

    public Book addBook(String title, Integer publishingYear, String isbn, String authorId) {
        title = title.strip();
        if (title.isEmpty() || title.length() > 255) {
            throw invalid("Title must contain 1 to 255 characters");
        }
        if (isbn != null && (isbn.isBlank() || isbn.length() > 32)) {
            throw invalid("ISBN must contain 1 to 32 characters when supplied");
        }
        if (authorId != null && library.author(authorId) == null) {
            throw invalid("Unknown author ID");
        }
        Book book = new Book(UUID.randomUUID().toString(), title, publishingYear, isbn, authorId);
        library.insert(book);
        return book;
    }

    private GraphqlErrorException invalid(String message) {
        return GraphqlErrorException.newErrorException()
                .errorClassification(ErrorType.BAD_REQUEST).message(message).build();
    }
}
