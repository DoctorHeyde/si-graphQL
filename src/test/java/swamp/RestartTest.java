package swamp;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class RestartTest {
    private ConfigurableApplicationContext start(Path directory, String password) {
        return SpringApplication.run(Application.class, "--server.port=0",
                "--spring.datasource.url=jdbc:h2:file:" + directory.resolve("library") + ";MODE=PostgreSQL",
                "--spring.datasource.username=sa", "--spring.datasource.password=",
                "--DEMO_PASSWORD=" + password, "--LIBRARIAN_PASSWORD=");
    }

    @Test
    void booksAccountsAndSessionsSurviveRestart(@TempDir Path directory) {
        String id;
        String header;
        try (var first = start(directory, "restart-test")) {
            header = "Bearer " + first.getBean(Sessions.class).login("student", "restart-test");
            var controller = first.getBean(BookController.class);
            id = controller.addBook("Iliad", null, null, "1", header).id();
            assertTrue(controller.removeBook("1", header));
        }

        try (var second = start(directory, "")) {
            var controller = second.getBean(BookController.class);
            assertNull(controller.book("1"));
            assertEquals("Iliad", controller.book(id).title());
            assertEquals("Homer", controller.author(controller.book(id)).name());
            assertTrue(controller.removeBook(id, header));
            assertTrue(second.getBean(Sessions.class).logout(header));
            assertNotNull(second.getBean(Sessions.class).login("student", "restart-test"));
        }
    }
}
