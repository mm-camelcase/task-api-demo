# Security notes

One page. It tells an agent and a reviewer what matters in this repo, so care goes where it is needed and not everywhere.

This is a public demo. It runs on a developer machine, with an in-memory database and sample data. Nothing in this repo deploys it.

## What is worth protecting

- The token signing secret (`JWT_SECRET`) and the demo password (`ADMIN_PASSWORD`). The app reads both from the environment. Neither is stored in this repo.
- The rule that `/tasks` and `/graphql` need a valid token. The paths that need no token are listed once, in `SecurityConfig.PUBLIC_PATHS`.
- The tests and the two workflows. They are what stops a bad change, so a change that weakens them is a security change.
- The two model keys the factory workflow uses, `ANTHROPIC_API_KEY` and `OPENAI_API_KEY`. GitHub holds them as repo secrets. Neither is stored in this repo.
- The task data is sample data, held in memory and lost when the app stops. It has little value, but reading or changing it still needs a token.

## Who might attack, and how

- A caller with no token, or with a token that is malformed, expired or signed with another key.
- A caller who guesses the demo password. Login has no rate limit.
- A pull request that adds a path to `PUBLIC_PATHS`, weakens a test, changes a workflow or adds a credential.
- A changed dependency, a changed action, or a changed script on a CDN that the documentation pages load.
- Text in an issue, a pull request or a file that tries to give an agent instructions.
- An issue that someone else wrote and the owner then labels `factory`. A coding agent reads its text.

## What must never happen

- A request without a valid token reaches `TaskController` or `TaskGraphQLController`.
- A secret, a password or a token is committed, or written into a test. Tests make random values for each run.
- A token is signed with a key shorter than 32 bytes, or an empty password is accepted.
- An unexpected error tells the client its cause. A REST 500 response carries no exception message.
- The CI workflow (`ci.yml`) gets a secret, or more than read access.
- The factory workflow (`factory.yml`) starts for anyone but the repo owner, or calls the pipeline at anything but a pinned commit.
- A change the pipeline made reaches `main` without a person merging it.

## Where the trust boundaries are

- Every HTTP request is untrusted. `JwtAuthenticationFilter` checks the bearer token inside the Spring Security filter chain, before any controller. GraphQL goes through the same filter. `SecurityFilterChainIntegrationTest` covers this.
- Input is checked in two places. The validation rules generated from `task-api-spec.yaml` check request bodies. `TaskService` checks the id, the status and the page size. On REST, bad input gets a 400.
- All database access goes through Spring Data JPA. No SQL is built from request text.
- A pull request runs its own code in CI. That run has a read-only token and no secrets. Both actions are pinned to a commit, and the Maven wrapper checks the SHA-256 of the Maven download.
- The factory workflow starts only when the repo owner's account puts the `factory` label on an issue. It calls the [code-factory](https://github.com/mm-camelcase/code-factory) pipeline at one pinned commit, and gives it two model keys and write access to branches, issues and pull requests.
- Inside the pipeline the coding agent is not trusted. Its job has a read-only token and only the key for its own model. Other jobs scan its change for keys, open the pull request, run `make check` with a read-only token and no keys, and ask a model from another vendor to review it. Written rules then label the pull request. Practice mode: a person reads it and merges it.
- `.code-factory.json` lists the paths the rules count as low risk: the controller, service and repository tests, and `README.md`. A change that touches anything else is labelled for a person. That covers the layering test, the security tests, the code, the workflows and the settings file itself.

## Known gaps

No issue is open for these yet. Some are also in the README under "Limits of this demo".

- One demo user, read from configuration. No user store, no roles, no rate limit on login.
- A token lasts one hour. There is no way to revoke one token.
- If `ADMIN_PASSWORD` is not set, the app makes a password and writes it once to the log. That is for local use.
- Spring Boot 3.1.3 no longer gets open source fixes. Known flaws in it and in the libraries it manages stay until the upgrade.
- `GraphQLExceptionHandler` returns the message of every exception to the client. REST hides the cause of an unexpected error. GraphQL does not.
- GraphQL has no limit on query depth or cost. Introspection is on, and `/graphql/schema` needs no token.
- `TaskController` and `TaskService` write task content to the log.
- `rapidoc.html` and `stoplight.html` load a script with no fixed version. No documentation page uses subresource integrity.
- CSRF protection is off. That is safe only while the API takes a bearer token and never a cookie.
- `main` has no branch rule, and this repo has no Dependabot config. Actions and dependencies are updated by hand.
- The pipeline needs the repo setting that lets GitHub Actions create and approve pull requests. The setting covers every workflow in this repo that has write access, not only the factory.
- The owner check reads which account added the label. It cannot tell the owner from a tool that acts through the owner's account.
