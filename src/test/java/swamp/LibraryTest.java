package swamp;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"DEMO_PASSWORD=test-only", "LIBRARIAN_PASSWORD=second-test",
                "spring.datasource.url=jdbc:h2:mem:librarytest;MODE=PostgreSQL",
                "spring.datasource.username=sa", "spring.datasource.password="})
class LibraryTest {
    @LocalServerPort int port;
    @Autowired JdbcClient db;
    @Autowired Sessions sessions;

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
    void pagesBothCollectionsAndRejectsBadBounds() {
        var result = execute("""
                { first: authors(limit: 1) { name }
                  second: authors(limit: 1, offset: 1) { name }
                  books(limit: 1, offset: 1) { id } }
                """, null);
        assertEquals(1, result.at("/data/first").size());
        assertEquals("Homer", result.at("/data/first/0/name").asString());
        assertEquals("Mary", result.at("/data/second/0/name").asString());
        assertTrue(result.at("/data/books").isArray());
        assertEquals(0, result.at("/data/books").size());
        for (String args : new String[]{"limit: 0", "limit: 51", "offset: -1"}) {
            var invalid = execute("{ books(" + args + ") { id } }", null);
            assertEquals("BAD_REQUEST", invalid.at("/errors/0/extensions/classification").asString());
        }
    }

    @Test
    void validatesBookInputAndPreservesOrdinaryText() {
        String token = sessions.login("librarian", "second-test");
        for (String args : new String[]{"title: \"<b>Markup</b>\"", "title: \" \"",
                "title: \"Test\", publishingYear: 0", "title: \"Test\", publishingYear: 9999",
                "title: \"Test\", isbn: \"unknown\""}) {
            var response = execute("mutation { addBook(" + args + ") { id } }", token);
            assertEquals("BAD_REQUEST", response.at("/errors/0/extensions/classification").asString());
        }
        var response = execute("""
                mutation { addBook(title: "Tom & Jerry's Book", isbn: "978-0-261-10221-7") { id title isbn } }
                """, token);
        assertEquals("Tom & Jerry's Book", response.at("/data/addBook/title").asString());
        assertEquals("9780261102217", response.at("/data/addBook/isbn").asString());
        db.sql("DELETE FROM books WHERE id = ?").param(response.at("/data/addBook/id").asString()).update();
        sessions.logout("Bearer " + token);
    }

    @Test
    void limitsDepthAndCostButAllowsSchemaExploration() {
        var schema = execute(graphql.introspection.IntrospectionQuery.INTROSPECTION_QUERY, null);
        assertFalse(schema.has("errors"), schema.toString());
        String nested = "ofType { ".repeat(21) + "name" + " }".repeat(21);
        var deep = execute("{ __type(name: \"Book\") { " + nested + " } }", null);
        assertTrue(deep.at("/errors/0/message").asString().contains("depth"), deep.toString());
        String selection = "books(limit: 50) { id title isbn publishingYear author { name } }";
        var costly = execute("{ a: " + selection + " b: " + selection + " }", null);
        assertTrue(costly.at("/errors/0/message").asString().contains("complexity"), costly.toString());
    }

    @Test
    void jsonResponsesHaveBrowserProtections() {
        var response = RestClient.create().post().uri("http://127.0.0.1:" + port + "/graphql")
                .body(Map.of("query", "{ books { title } }")).retrieve().toBodilessEntity();
        assertEquals("nosniff", response.getHeaders().getFirst("X-Content-Type-Options"));
        assertTrue(response.getHeaders().getFirst("Content-Security-Policy").contains("default-src 'none'"));
    }

    @Test
    void publicQueries() {
        var response = execute("{ books { title } book(id: \"missing\") { id } }", null);
        assertEquals("The Odyssey", response.at("/data/books/0/title").asString());
        assertTrue(response.at("/data/book").isNull());
    }

    @Test
    void resolvesAuthorForExistingBook() {
        var response = execute("{ book(id: \"1\") { author { id name surname } } }", null);
        assertFalse(response.has("errors"), response.toString());
        var author = response.at("/data/book/author");
        assertEquals("1", author.get("id").asString());
        assertEquals("Homer", author.get("name").asString());
        assertTrue(author.get("surname").isNull());
    }

    @Test
    void assignsAnExistingAuthorAndRejectsUnknownOnes() {
        var authors = execute("{ authors { id name } }", null);
        assertEquals(2, authors.at("/data/authors").size());
        String token = sessions.login("librarian", "second-test");
        var bad = execute("mutation { addBook(title: \"Test\", authorId: \"missing\") { id } }", token);
        assertEquals("BAD_REQUEST", bad.at("/errors/0/extensions/classification").asString());
        var result = execute("""
                mutation {
                  addBook(title: "Frankenstein", publishingYear: 1818, isbn: "0123456789", authorId: "2") {
                    id author { surname }
                  }
                }
                """, token);
        assertFalse(result.has("errors"), result.toString());
        assertEquals("Shelley", result.at("/data/addBook/author/surname").asString());
        String id = result.at("/data/addBook/id").asString();
        var saved = execute("{ book(id: \"" + id + "\") { publishingYear isbn author { name } } }", null);
        assertEquals("Mary", saved.at("/data/book/author/name").asString());
        assertEquals(1818, saved.at("/data/book/publishingYear").asInt());
        assertEquals("0123456789", saved.at("/data/book/isbn").asString());
        assertTrue(execute("mutation { removeBook(id: \"" + id + "\") }", token).at("/data/removeBook").asBoolean());
        sessions.logout("Bearer " + token);
    }

    @Test
    void expiredSessionsFailEvenBeforeCleanup() {
        String token = sessions.login("student", "test-only");
        var stored = db.sql("""
                SELECT token_hash FROM login_sessions JOIN accounts ON accounts.id = account_id
                WHERE username = 'student'
                """).query(String.class).single();
        assertTrue(stored.matches("[0-9a-f]{64}"));
        assertNotEquals(token, stored);
        db.sql("UPDATE login_sessions SET expires_at = CURRENT_TIMESTAMP WHERE token_hash = ?")
                .param(stored).update();
        assertUnauthorized(execute("mutation { removeBook(id: \"1\") }", token));
        sessions.deleteExpiredSessions();
        assertTrue(db.sql("SELECT account_id FROM login_sessions WHERE token_hash = ?")
                .param(stored).query(String.class).optional().isEmpty());
    }

    @Test
    void onlyAnActiveSessionCanChangeBooks() {
        String add = "mutation { addBook(title: \"Hamlet\") { id author { name } } }";
        assertUnauthorized(execute(add, null));
        assertUnauthorized(execute("mutation { removeBook(id: \"1\") }", null));
        assertUnauthorized(execute(add, "invalid"));
        assertUnauthorized(execute("mutation { login(username: \"student\", password: \"wrong\") }", null));

        var login = execute("mutation { login(username: \"student\", password: \"test-only\") }", null);
        String token = login.at("/data/login").asString();
        var created = execute(add, token);
        assertFalse(created.has("errors"), created.toString());
        assertTrue(created.at("/data/addBook/author").isNull());
        String id = created.at("/data/addBook/id").asString();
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
