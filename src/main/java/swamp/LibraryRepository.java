package swamp;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import swamp.model.Author;
import swamp.model.Book;

import java.util.List;

@Repository
public class LibraryRepository {
    private final JdbcClient db;

    public LibraryRepository(JdbcClient db) {
        this.db = db;
    }

    private static final RowMapper<Book> BOOK = (row, index) -> new Book(
            row.getString("id"), row.getString("title"),
            row.getObject("publishing_year", Integer.class),
            row.getString("isbn"), row.getString("author_id"));

    public List<Book> books(Page page) {
        return db.sql("SELECT * FROM books ORDER BY title, id LIMIT ? OFFSET ?")
                .params(page.limit(), page.offset()).query(BOOK).list();
    }

    public Book book(String id) {
        return db.sql("SELECT * FROM books WHERE id = ?")
                .param(id).query(BOOK).optional().orElse(null);
    }

    public List<Author> authors(Page page) {
        return db.sql("SELECT id, name, surname FROM authors ORDER BY name, id LIMIT ? OFFSET ?")
                .params(page.limit(), page.offset()).query(Author.class).list();
    }

    public Author author(String id) {
        return db.sql("SELECT id, name, surname FROM authors WHERE id = ?")
                .param(id).query(Author.class).optional().orElse(null);
    }

    public void insert(Book book) {
        db.sql("INSERT INTO books (id, title, publishing_year, isbn, author_id) VALUES (?, ?, ?, ?, ?)")
                .params(book.id(), book.title(), book.publishingYear(), book.isbn(), book.authorId())
                .update();
    }

    public boolean delete(String id) {
        return db.sql("DELETE FROM books WHERE id = ?").param(id).update() == 1;
    }
}
