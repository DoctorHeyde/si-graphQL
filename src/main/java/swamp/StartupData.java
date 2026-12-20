package swamp;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import swamp.model.Book;

import java.util.UUID;

@Component
public class StartupData implements ApplicationRunner {
    private final JdbcClient db;
    private final LibraryRepository library;
    private final BCryptPasswordEncoder passwords;
    private final String studentPassword;
    private final String librarianPassword;

    @Bean
    static BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    public StartupData(JdbcClient db, LibraryRepository library, BCryptPasswordEncoder passwords,
                       @Value("${DEMO_PASSWORD:}") String studentPassword,
                       @Value("${LIBRARIAN_PASSWORD:}") String librarianPassword) {
        this.db = db;
        this.library = library;
        this.passwords = passwords;
        this.studentPassword = studentPassword;
        this.librarianPassword = librarianPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        // Seed books only once, so deleting the last book survives a restart.
        if (library.authors(new Page(1, 0)).isEmpty()) {
            db.sql("INSERT INTO authors (id, name, surname) VALUES ('1', 'Homer', NULL), ('2', 'Mary', 'Shelley')")
                    .update();
            library.insert(new Book("1", "The Odyssey", 1994, null, "1"));
        }
        createIfMissing("student", studentPassword);
        createIfMissing("librarian", librarianPassword);
    }

    private void createIfMissing(String username, String password) {
        if (password.isBlank() || db.sql("SELECT id FROM accounts WHERE username = ?")
                .param(username).query(String.class).optional().isPresent()) {
            return;
        }
        db.sql("INSERT INTO accounts (id, username, password_hash) VALUES (?, ?, ?)")
                .params(UUID.randomUUID().toString(), username, passwords.encode(password)).update();
    }
}
