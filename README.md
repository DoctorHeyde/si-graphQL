# SWAMP library GraphQL API

This Java 21 project runs on the loopback interface. It uses a local H2 file in `data/` by default. Books, accounts and unexpired sessions survive restarts. The optional PostgreSQL setup below uses its own database, separate from the previous group assignment.

## Run locally

Open PowerShell in this repository. Use a throwaway password in place of the example.

```powershell
$env:JAVA_HOME = "$HOME\.jdks\ms-21.0.11"
$env:DEMO_PASSWORD = "library-demo"
.\mvnw.cmd spring-boot:run
```

Open [GraphiQL](http://127.0.0.1:8080/graphiql). The HTTP endpoint is POST /graphql.

On startup, DEMO_PASSWORD creates the student account if missing. Optionally set LIBRARIAN_PASSWORD to create librarian. These are independent accounts with the same permissions. Missing or blank passwords skip creation. Once an account exists, changing the environment variable does not reset its password. You can omit it on subsequent starts. Use passwords up to 72 UTF-8 bytes for BCrypt. There is no public registration or password reset endpoint.

## Try a complete request

Run each operation separately. The public authors query gives you IDs you can use when adding a book.

```graphql
query Browse {
  authors { id name surname }
  books { id title author { name surname } }
}
```

```graphql
mutation Login {
  login(username: "student", password: "library-demo")
}
```

Copy data.login into the GraphiQL Headers panel, replacing TOKEN.

```json
{ "Authorization": "Bearer TOKEN" }
```

```graphql
mutation Add {
  addBook(title: "Frankenstein", publishingYear: 1818, authorId: "2") {
    id title publishingYear author { name surname }
  }
}
```

Expect Mary Shelley. Omit authorId to create a book without an author. An unknown ID should produce BAD_REQUEST. Rerun Browse to retrieve the saved data. You can stop and restart the app before the next query.

```graphql
query Find {
  book(id: "PASTE_ID_HERE") { title isbn author { name } }
}
```

```graphql
mutation Remove {
  removeBook(id: "PASTE_ID_HERE")
}
```

```graphql
mutation Logout {
  logout
}
```

Keep the old header and retry Add. Check errors[0].extensions.classification for UNAUTHORIZED. A GraphQL response can contain errors even when the HTTP status is 200.

## Request limits and input checks

These are teaching defaults for a single local server.

| Check | Rule | Where to look |
|---|---|---|
| Requests | 60 per IP per clock minute on /graphql, then HTTP 429 | ApiFilter, MinuteLimiter |
| Login | 5 attempts per IP per clock minute, including successful attempts, then a RATE_LIMITED GraphQL error | AuthController |
| Depth | Up to 20 levels, leaving space for GraphiQL schema queries | QueryLimits |
| Complexity | Up to 500 points per operation. A regular field costs 1 plus its children. A list costs 1 plus its requested row count times the child cost. | QueryLimits |
| Pagination | Both lists default to 20 rows. Limit must be 1–50 and offset must be nonnegative. SQL orders rows before paging. | Page, LibraryRepository |

The counters reset at the next minute boundary or server restart. Clients sharing an IP share the budget. A deployment with multiple servers would need a shared limiter. Each login is counted in the resolver even if a single request contains multiple login fields.

Try both pages in one query. The names before each colon are aliases that let GraphQL return two results for the same field.

```graphql
query Pages {
  first: authors(limit: 1, offset: 0) { name }
  second: authors(limit: 1, offset: 1) { name }
}
```

Changing the limit to 51 gives BAD_REQUEST. For books, try `books(limit: 10, offset: 10) { title }` to skip the first ten rows. An empty page is valid.

BookService accepts plain-text titles of 1–255 characters after trimming. It rejects angle brackets and embedded control characters, so titles containing literal < or > are excluded. Publication year is optional and must be from 1 through the current year. ISBN is optional. We remove spaces and hyphens and check the shape of ISBN-10 or ISBN-13, without verifying the check digit.

For cross-site scripting (XSS), the API rejects markup in new titles and sends browser restrictions on JSON responses. It does not rewrite existing data. The frontend must still render all returned strings as text. For an ordinary HTML element, use `titleElement.textContent = book.title`. Avoid inserting the string with `innerHTML`. The API's Content Security Policy applies to its response only. GraphiQL and other web pages have their own rendering responsibilities.

## Rebuild it as an exercise

Use a separate practice copy and keep the tests as your checklist. Run `.\mvnw.cmd test` along the way. Tests use isolated H2 databases.

1. In [the SDL](src/main/resources/graphql/schema.graphqls), compare the optional authorId argument with the nested author field. Predict the result if the ID is omitted, valid or unknown.
2. Read [schema.sql](src/main/resources/schema.sql). Draw the relationships from books to authors and from login_sessions to accounts. Explain why only the first foreign key allows null. [StartupData](src/main/java/swamp/StartupData.java) seeds the library once and creates accounts from environment variables.
3. Rebuild [LibraryRepository](src/main/java/swamp/LibraryRepository.java) one query at a time. Bind values to ? placeholders. The book row mapper uses getObject for the year so SQL null stays null instead of becoming 0.
4. Trace [BookController](src/main/java/swamp/BookController.java) into [BookService](src/main/java/swamp/BookService.java). Check authentication first, validate the inputs, then insert. The database foreign key also prevents a reference to a nonexistent author. Simple reads and deletes go straight to the repository.
5. Write the Book.author resolver again. It receives the parent Book. Look up an author only when the book has an ID for one. The list query currently performs one additional lookup per linked book when author is selected. Explore @BatchMapping later.
6. In [Sessions](src/main/java/swamp/Sessions.java), follow one login. BCrypt verifies the password. SecureRandom generates 32 bytes. The client receives the encoded token once. The database stores its SHA-256 digest, account ID and expiry. Each protected request hashes the submitted token and checks expiry. Logout deletes just that session. Cleanup runs every ten minutes. Expiry is enforced even before cleanup.
7. Read [LibraryTest](src/test/java/swamp/LibraryTest.java) for HTTP examples and [RestartTest](src/test/java/swamp/RestartTest.java) for a shutdown and restart with the same temporary file.

## Optional PostgreSQL

Use a fresh PowerShell session with Docker running. Choose a local database password and set DEMO_PASSWORD for the new database as above. The volume is independent of the H2 file. Switching databases does not migrate data.

```powershell
$env:GRAPHQL_DB_PASSWORD = "choose-a-local-db-password"
docker compose up -d --wait
$env:SPRING_DATASOURCE_URL = "jdbc:postgresql://127.0.0.1:5434/swamp_graphql"
$env:SPRING_DATASOURCE_USERNAME = "swamp"
$env:SPRING_DATASOURCE_PASSWORD = $env:GRAPHQL_DB_PASSWORD
.\mvnw.cmd spring-boot:run
```

Stop the app with Ctrl+C and run `docker compose down` to stop PostgreSQL while keeping its volume. Open a fresh shell without the datasource overrides to return to H2. The schema setup creates missing tables only. Use migrations before changing existing table definitions.

This is a local teaching project. The example uses HTTP on loopback. Keep the database files and credentials private and use HTTPS before exposing the API over a network.
