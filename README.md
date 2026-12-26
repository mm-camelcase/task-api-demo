<h1 align="center">Task API Demo</h1>

<p align="center">
  <strong>One task API, over REST and GraphQL.</strong><br>
  A small task management API built API-first with Spring Boot 3 and Java 17. It has one entity, <code>Task</code>, and offers the same operations over REST and GraphQL, protected by JWT authentication.
</p>

<p align="center">
  <a href="https://github.com/mm-camelcase/task-api-demo/actions/workflows/ci.yml"><img alt="CI" src="https://github.com/mm-camelcase/task-api-demo/actions/workflows/ci.yml/badge.svg"></a>
  <img alt="Java" src="https://img.shields.io/badge/Java-orange?logo=openjdk&logoColor=white">
  <img alt="Spring Boot" src="https://img.shields.io/badge/Spring_Boot-6DB33F?logo=springboot&logoColor=white">
  <img alt="GraphQL" src="https://img.shields.io/badge/GraphQL-E10098?logo=graphql&logoColor=white">
</p>

<p align="center">
  <a href="#run-it">Run it</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="#rest-api">REST API</a> ·
  <a href="#graphql-api">GraphQL API</a> ·
  <a href="#limits">Limits</a> ·
  <a href="AGENTS.md">For agents</a>
</p>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/readme/overview-dark.svg">
    <img src="docs/readme/overview-light.svg" width="560" alt="Diagram: The contract, task-api-spec.yaml in OpenAPI 3.0, is written first. Two things are generated from it: OpenAPI Generator makes the TasksApi interface and the models, which TaskController implements, and openapi-to-graphql makes the GraphQL schema task.graphqls, which TaskGraphQLController maps. Inside the Spring Boot app a JWT filter checks the bearer token, then the request reaches one of two APIs, /tasks or /graphql, and both call TaskService. Tests send requests through the real filter chain. TaskService stores tasks through Spring Data JPA in an in-memory H2 database.">
  </picture>
</p>

**Status:** working demo. It runs on your machine. It is on Spring Boot 3.1.3, which no longer gets open source fixes, and the GraphiQL page is blank at present. See [Limits](#limits).

**Stack:** Java 17, Spring Boot 3.1.3, Spring Security with JWT, Spring GraphQL, Spring Data JPA, H2, OpenAPI Generator.

## What it shows

- **API-first.** [`task-api-spec.yaml`](task-api-spec.yaml) (OpenAPI 3.0) is written first. OpenAPI Generator produces the [`TasksApi`](src/main/java/com/camelcase/taskapi/api/TasksApi.java) interface and the request and response models from it. [`TaskController`](src/main/java/com/camelcase/taskapi/controller/TaskController.java) implements that interface, so its method signatures come from the spec. Integration tests check the parameter names and status codes.
- **One service, two APIs.** `TaskController` (REST) and [`TaskGraphQLController`](src/main/java/com/camelcase/taskapi/controller/TaskGraphQLController.java) (GraphQL) both call [`TaskService`](src/main/java/com/camelcase/taskapi/service/TaskService.java). The same validation rules and paging limits apply to both.
- **Stateless JWT security.** A filter in the Spring Security filter chain checks the bearer token on every request. The public paths are listed once, in [`SecurityConfig`](src/main/java/com/camelcase/taskapi/security/SecurityConfig.java).
- **Tests through the real filter chain.** [`SecurityFilterChainIntegrationTest`](src/test/java/com/camelcase/taskapi/security/SecurityFilterChainIntegrationTest.java) starts the whole application and sends requests with and without a token.
- **Layering checked by a test.** [`ArchitectureTest`](src/test/java/com/camelcase/taskapi/ArchitectureTest.java) checks the layering rules with ArchUnit, as part of `make check`.

## Run it

You need Java 17. The Maven wrapper (`./mvnw`) downloads Maven 3.9 on first use. An installed Maven 3.6.3 or newer also works.

```sh
git clone https://github.com/mm-camelcase/task-api-demo.git
cd task-api-demo
export ADMIN_PASSWORD='choose-a-password'
./mvnw spring-boot:run
```

Then open http://localhost:8080/.

The app uses an in-memory H2 database and loads sample tasks from `src/main/resources/data.sql` at startup. The data is lost when the app stops.

### Get a token and call the API

```sh
curl -X POST http://localhost:8080/api/auth/login \
    -H "Content-Type: application/json" \
    -d "{\"username\": \"admin\", \"password\": \"$ADMIN_PASSWORD\"}"
```

Example response:

```json
{
  "access_token": "your-jwt-token",
  "expires_in": "3600",
  "token_type": "Bearer"
}
```

Send the token in the `Authorization` header:

```sh
curl "http://localhost:8080/tasks?taskStatus=completed&page=1&size=5" \
    -H "Authorization: Bearer your-jwt-token"
```

## How it works

```mermaid
flowchart TB
    spec["task-api-spec.yaml<br/>OpenAPI 3.0"]
    client(["Client"])
    gen["TasksApi interface and models<br/>generated code"]
    chain["Spring Security filter chain<br/>JwtAuthenticationFilter"]
    schema["task.graphqls<br/>GraphQL schema"]
    rest["TaskController<br/>implements TasksApi"]
    gql["TaskGraphQLController"]
    svc["TaskService"]
    repo["TaskRepository<br/>Spring Data JPA"]
    db[("H2 in memory")]

    spec -.->|"OpenAPI Generator"| gen
    spec -.->|"openapi-to-graphql"| schema
    client -->|"HTTP with bearer token"| chain
    gen -.->|"implemented by"| rest
    chain -->|"/tasks"| rest
    chain -->|"/graphql"| gql
    schema -.->|"mapped by"| gql
    rest --> svc
    gql --> svc
    svc --> repo
    repo --> db
```

Solid arrows are the path of a request. Dotted arrows show where the generated code and the GraphQL schema come from.

## Configuration

No credentials are stored in this repository. The app reads them from environment variables (see [`application.yml`](src/main/resources/application.yml)):

| Variable | Purpose | If it is not set |
| --- | --- | --- |
| `ADMIN_USERNAME` | Demo user name | `admin` |
| `ADMIN_PASSWORD` | Demo user password | A random password is made at startup and written once to the log |
| `JWT_SECRET` | Signing secret for tokens, at least 32 bytes | A random key is made at startup, so tokens stop working when the app restarts |

The generated values are for local demo use. For anything else, set all three:

```sh
export ADMIN_PASSWORD='choose-a-password'
export JWT_SECRET="$(openssl rand -base64 48)"
./mvnw spring-boot:run
```

## REST API

| Method and path | What it does | Success |
| --- | --- | --- |
| `POST /api/auth/login` | Returns a token for the demo user | 200 |
| `GET /tasks` | Lists tasks, one page at a time | 200 |
| `POST /tasks` | Creates a task | 201 |
| `GET /tasks/{id}` | Returns one task | 200 |
| `PUT /tasks/{id}` | Updates a task | 200 |
| `DELETE /tasks/{id}` | Deletes a task | 200 |

`GET /tasks` takes three optional query parameters:

- `taskStatus`: `pending`, `in_progress` or `completed`.
- `page`: starts at 1. The default is 1.
- `size`: the default is 10. A value above 100 is reduced to 100.

Errors:

- 400 for invalid input: a title shorter than 3 characters, an unknown `taskStatus`, an id that is not a number, `size` below 1, a body that is not valid JSON.
- 401 when the token is missing, malformed, wrongly signed or expired. The request does not reach the controller.
- 404 when no task has the given id.
- 500 for an unexpected error. The response does not include the exception message.

The full contract is in [`task-api-spec.yaml`](task-api-spec.yaml).

## GraphQL API

The endpoint is `POST /graphql`. The schema is in [`task.graphqls`](src/main/resources/graphql/task.graphqls). Every request needs a token:

```sh
curl -X POST http://localhost:8080/graphql \
    -H "Authorization: Bearer your-jwt-token" \
    -H "Content-Type: application/json" \
    -d '{"query": "{ taskPage(page: 1, size: 5) { totalItems tasks { id title taskStatus } } }"}'
```

<details>
<summary><strong>The queries and mutations: list, get, create, update and delete</strong></summary>

List tasks. `page`, `size` and `taskStatus` are optional:

```graphql
query {
  taskPage(page: 1, size: 5, taskStatus: COMPLETED) {
    tasks {
      id
      title
      taskStatus
    }
    totalPages
    totalItems
  }
}
```

Get one task:

```graphql
query {
  task(id: "1") {
    id
    title
    taskStatus
  }
}
```

Create a task:

```graphql
mutation {
  create(taskCreateRequestInput: {
    title: "New Task",
    description: "A task for testing",
    taskStatus: PENDING,
    dueDate: "2030-01-01"
  }) {
    id
    title
    taskStatus
  }
}
```

Update a task:

```graphql
mutation {
  update(id: "1", taskUpdateRequestInput: {
    title: "Updated Task",
    taskStatus: COMPLETED
  }) {
    id
    title
    taskStatus
  }
}
```

Delete a task:

```graphql
mutation {
  delete(id: "1") {
    success
  }
}
```

</details>

## API documentation pages

The home page at http://localhost:8080/ links to these pages. None of them needs a token to open.

<p align="center">
  <img src="./assets/images/home.png" alt="Home page of the app with five buttons: Swagger UI, ReDoc, Stoplight Elements, RapiDoc and GraphiQL" width="500">
</p>

| Page | URL | Can send requests | Notes |
| --- | --- | --- | --- |
| Swagger UI (springdoc) | http://localhost:8080/swagger-ui.html | Yes | Redirects to `/swagger-ui/index.html` |
| Swagger UI (static page) | http://localhost:8080/swagger.html | Yes | |
| ReDoc | http://localhost:8080/redoc.html | No | Read only |
| Stoplight Elements | http://localhost:8080/stoplight.html | Yes | |
| RapiDoc | http://localhost:8080/rapidoc.html | Yes | |
| GraphiQL | http://localhost:8080/graphiql | | Blank at present, see [Limits](#limits) |
| OpenAPI document | http://localhost:8080/v3/api-docs | | JSON, generated by springdoc |
| GraphQL schema | http://localhost:8080/graphql/schema | | |

The four static pages (`swagger.html`, `redoc.html`, `stoplight.html`, `rapidoc.html`) load their scripts from public CDNs, so the browser needs internet access.

### Authentication in the documentation pages

The login endpoint follows the OAuth2 password flow, so Swagger UI can call it for you. Click **Authorize**, enter the demo user name and password, and Swagger UI sends the token with each request.

![Swagger UI Authorize dialog for the OAuth2 password flow, with username and password fields and the token URL /api/auth/login](./assets/images/docauth.png)

This login is for the demo. A production service would normally use an external identity provider and the authorization code flow.

## How it was built

1. **Write the spec.** `task-api-spec.yaml` defines the endpoints, the request and response models and the validation rules.
2. **Generate the interface and models** with OpenAPI Generator. The generated code is committed under `api/` and `model/`. `.openapi-generator/VERSION` records the generator version. `interfaceOnly=true` keeps the generated interface apart from the hand-written controller.
3. **Write the rest by hand.** The controller, `TaskService`, the JPA entity and repository, the exception handlers and the security configuration.
4. **Generate the GraphQL schema from the same spec** with `openapi-to-graphql-cli`. `TaskGraphQLController` maps the queries and mutations of that schema to `TaskService`.

<details>
<summary><strong>The command for step 2: generate the interface and models</strong></summary>

```sh
PROJECT_NAME=taskapi
PACKAGE_NAME=com.camelcase

docker run --rm -v ${PWD}:/local -u $(id -u):$(id -g) openapitools/openapi-generator-cli generate \
  -i /local/task-api-spec.yaml \
  -g spring \
  -o /local \
  --additional-properties=library=spring-boot,useSpringBoot3=true,java17=true,dateLibrary=java8,interfaceOnly=true \
  --api-package=${PACKAGE_NAME}.${PROJECT_NAME}.api \
  --model-package=${PACKAGE_NAME}.${PROJECT_NAME}.model \
  --group-id=${PACKAGE_NAME} \
  --artifact-id=${PROJECT_NAME} \
  --package-name=${PACKAGE_NAME}.${PROJECT_NAME}
```

</details>

<details>
<summary><strong>The command for step 4: generate the GraphQL schema</strong></summary>

```sh
docker run --rm -v $(pwd):/app -w /app -u $(id -u):$(id -g) node:22 npx openapi-to-graphql-cli ./task-api-spec.yaml \
--save schema.graphql

mv schema.graphql src/main/resources/graphql/task.graphqls
```

</details>

| Part | Generated | Written by hand |
| --- | --- | --- |
| Controller interface (`TasksApi`) | Yes, by OpenAPI Generator | `TaskController` implements it |
| Models (`Task`, `TaskCreateRequest`, `TaskUpdateRequest`, `TaskPage`, `ErrorResponse`) | Yes, by OpenAPI Generator | No |
| Validation annotations (`@NotNull`, `@Size`) | Yes, from the rules in the spec | `@Valid` on the REST and GraphQL inputs |
| GraphQL schema (`task.graphqls`) | Yes, by `openapi-to-graphql-cli` | `TaskGraphQLController` |
| Service, entity and repository | No | Yes |
| Exception handling | No | `GlobalExceptionHandler` and `GraphQLExceptionHandler` |
| Security (JWT filter, login endpoint) | No | Yes |

## Tests

The tests need no external services. They use the in-memory H2 database.

| Test class | What it covers |
| --- | --- |
| `SecurityFilterChainIntegrationTest` | The real security filter chain. No token, a malformed token, a wrongly signed token and an expired token all get 401 and do not reach the service. A valid token gets 200. The token is checked once per request. Public paths need no token. Login works and rejects a wrong password. |
| `TaskApiIntegrationTest` | REST and GraphQL with a token, against H2. Filter by `taskStatus`, 201 on create, 400 for invalid input, the page size cap, no exception message on a 500, GraphQL queries and mutations with validation. |
| `JwtUtilTest` | Signing and checking tokens, the minimum secret length, the random key when no secret is set. |
| `TaskServiceTest` | Service logic with a mocked repository. |
| `TaskControllerTest` | Controller mappings with a standalone MockMvc and no security. |
| `TaskRepositoryTest` | The repository queries, with `@DataJpaTest`. |
| `TaskApiApplicationTest` | The application starts with no secrets configured. |
| `ArchitectureTest` | The layering rules, checked with ArchUnit. Controllers call the service and the service calls the repository. Controllers do not use the JPA classes. No package cycles. |

## Limits

- One demo user, read from configuration. There is no user store, there are no roles and login is not rate limited.
- The database is H2 in memory. Hibernate creates the schema. There are no migrations.
- It runs on Spring Boot 3.1.3, which no longer gets open source fixes. The upgrade is a separate change.
- The GraphiQL page at `/graphiql` is blank at present. The page built into this Spring Boot version loads the newest GraphiQL script from a CDN, and current GraphiQL releases no longer have that file. Newer Spring Boot versions pin the script version. The GraphQL API itself works with curl or any GraphQL client.
- The generated code is committed. It is not generated during the build.

More known gaps are listed in [`docs/SECURITY.md`](docs/SECURITY.md).

## Work on it

```sh
make check
```

`make check` runs everything: it compiles the code and runs every test, including the layering test, with `./mvnw -B verify`. GitHub Actions runs `make check` on every push and pull request to `main` (see [`ci.yml`](.github/workflows/ci.yml)).

Coding agents: read [`AGENTS.md`](AGENTS.md) first. It has the commands, the layering rules and the rules for the generated code.

## Licence

[MIT](LICENSE)
