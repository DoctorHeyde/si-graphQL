# SWAMP library GraphQL API

This Java 21 and Spring Boot example runs independently of the other group APIs. Books and sessions live in memory and reset on restart. The server binds to the local machine.

## Run locally

Open PowerShell in this repository. Set JAVA_HOME to your JDK 21 directory if needed. Use a throwaway password for this local exercise.

```powershell
$env:DEMO_PASSWORD = "library-demo"
.\mvnw.cmd spring-boot:run
```

Open [GraphiQL](http://127.0.0.1:8080/graphiql). The HTTP endpoint is POST /graphql. Run one operation at a time. If DEMO_PASSWORD is unset or blank, login is disabled.

## Try the API

1. Ask for two fields in one request. Remove title from the first selection and compare the result. A missing book returns null because book has no trailing ! in the schema.

```graphql
query Browse {
  books { id title }
  book(id: "1") { title }
}
```

2. Try adding a book before logging in. Look for UNAUTHORIZED in errors[0].extensions.classification even if the HTTP status is 200.

```graphql
mutation Add {
  addBook(title: "Hamlet") { id title }
}
```

3. Log in with the password you set above.

```graphql
mutation Login {
  login(username: "student", password: "library-demo")
}
```

4. Copy the value of data.login into the GraphiQL Headers panel, replacing TOKEN.

```json
{ "Authorization": "Bearer TOKEN" }
```

5. Run Add again. Copy the new id into the following operation and check Browse afterwards.

```graphql
mutation Remove {
  removeBook(id: "PASTE_ID_HERE")
}
```

6. Log out, leave the header unchanged, and retry Add. Why does it fail even though the client still has the token?

```graphql
mutation Logout {
  logout
}
```

## Follow one request through the code

- [schema.graphqls](src/main/resources/graphql/schema.graphqls) defines the contract in GraphQL Schema Definition Language. In [Book!]!, both the list and its elements are non-null. An empty list is valid.
- [AuthController](src/main/java/swamp/AuthController.java) copies the HTTP authorization header into the GraphQL request context. The same endpoint handles public and protected operations.
- [BookController](src/main/java/swamp/BookController.java) maps each root field to a Java method. Both write methods call requireLogin before changing the map.
- [Sessions](src/main/java/swamp/Sessions.java) creates a random 32-byte token and returns it once. The server stores its SHA-256 digest and a 30-minute expiry. On each protected call it hashes the submitted token and looks up the digest. Logout deletes that entry.
- [LibraryTest](src/test/java/swamp/LibraryTest.java) sends HTTP requests to a temporary server. Run `.\mvnw.cmd test` with no running server required.

## Exercises

1. Add an optional publishingYear to Book. Change the SDL and Java record, then update both constructor calls. Try querying a book whose year is unknown. Which Java type can represent null?
2. Add Author and make it possible to query `{ books { title author { name } } }`. Start with a nested Java record. If you store only author IDs later, try a @SchemaMapping method that receives the parent Book.
3. Agree on the database contract with your group before replacing the map. The previous library database used integer IDs and required an author and publishing company for each book. Adapt the mutation input and move storage into a repository. Test that books survive a restart.
4. For multiple users, store a user ID alongside each token digest and expiry. Replace the single demo credential with accounts using a dedicated password encoder such as BCrypt. SHA-256 here is for random tokens. Use HTTPS before sending credentials or bearer tokens across a network.
