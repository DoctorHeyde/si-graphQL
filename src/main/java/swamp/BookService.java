package swamp;

import graphql.GraphqlErrorException;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Service;
import swamp.model.Book;

import java.time.Year;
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
        if (title.contains("<") || title.contains(">") || title.chars().anyMatch(Character::isISOControl)) {
            throw invalid("Use a single plain-text title without angle brackets or control characters");
        }
        if (publishingYear != null && (publishingYear < 1 || publishingYear > Year.now().getValue())) {
            throw invalid("Publishing year must be between 1 and the current year");
        }
        if (isbn != null) {
            if (isbn.length() > 32) {
                throw invalid("ISBN is too long");
            }
            isbn = isbn.replace("-", "").replace(" ", "");
            if (!isbn.matches("[0-9]{9}[0-9X]|97[89][0-9]{10}")) {
                throw invalid("Expected an ISBN-10 or ISBN-13");
            }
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
