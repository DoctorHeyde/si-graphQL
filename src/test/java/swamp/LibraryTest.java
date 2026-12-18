package swamp;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "DEMO_PASSWORD=test-only")
class LibraryTest {
    @LocalServerPort int port;

    private JsonNode execute(String query, String token) {
        var request = RestClient.create().post().uri("http://127.0.0.1:" + port + "/graphql");
        if (token != null) {
            request.headers(headers -> headers.setBearerAuth(token));
        }
        return request.body(Map.of("query", query)).retrieve().body(JsonNode.class);
    }

    private void assertUnauthorized(JsonNode result) {
        assertEquals("UNAUTHORIZED", result.at("/errors/0/extensions/classification").asString(), result.toString());
    }

    @Test
    void publicQueries() {
        var response = execute("{ books { title } book(id: \"missing\") { id } }", null);
        assertEquals("The Odyssey", response.at("/data/books/0/title").asString());
        assertTrue(response.at("/data/book").isNull());
    }

    @Test
    void onlyAnActiveSessionCanChangeBooks() {
        String add = "mutation { addBook(title: \"Hamlet\") { id } }";
        assertUnauthorized(execute(add, null));
        assertUnauthorized(execute("mutation { removeBook(id: \"1\") }", null));
        assertUnauthorized(execute(add, "invalid"));
        assertUnauthorized(execute("mutation { login(username: \"student\", password: \"wrong\") }", null));

        var login = execute("mutation { login(username: \"student\", password: \"test-only\") }", null);
        String token = login.at("/data/login").asString();
        String id = execute(add, token).at("/data/addBook/id").asString();
        String lookup = "{ book(id: \"" + id + "\") { title } }";
        assertEquals("Hamlet", execute(lookup, null).at("/data/book/title").asString());
        String remove = "mutation { removeBook(id: \"" + id + "\") }";
        assertTrue(execute(remove, token).at("/data/removeBook").asBoolean());
        assertTrue(execute(lookup, null).at("/data/book").isNull());

        assertTrue(execute("mutation { logout }", token).at("/data/logout").asBoolean());
        assertUnauthorized(execute(add, token));
        assertUnauthorized(execute(remove, token));
    }
}
