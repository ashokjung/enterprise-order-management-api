# Enterprise Order Management API

Order management as a modular monolith: Java 25, Spring Boot 4.2, PostgreSQL, RabbitMQ, Redis. Ten business modules, a saga
with compensation for every failure, and no overselling under concurrent orders.

## Run it

You need Docker. The demo script also needs `curl` and `jq`.

```bash
make up      # builds and starts everything; the first start takes a few minutes
make demo    # one order from catalogue to delivery
make down    # stops it and keeps the data
```

No login is needed: every call runs as one local administrator. Open Swagger UI and try the API. Before the first order, create
your customer profile with `POST /api/v1/customers`. Run `make` to see all commands; `make run` starts the application with Maven.

Is a port already taken? Copy `.env.example` to `.env` and change it there. The addresses below use the default ports.

| What | Where | Login (local only) |
|---|---|---|
| API documentation | http://localhost:8080/swagger-ui.html | none; a token after `make up-auth` |
| RabbitMQ | http://localhost:15672 | `oms` / `local-only` |
| Keycloak (only with `make up-auth`) | http://localhost:8180 | `admin` / `local-only` |

### With login

`make up-auth` starts Keycloak too, and every API call then needs a token (in Swagger UI: **Authorize**).

```bash
curl -s http://localhost:8180/realms/oms/protocol/openid-connect/token \
  -d grant_type=password -d client_id=oms-local -d username=alice -d password=local-only | jq -r .access_token
```

Users: `alice` and `bob` (customers), `manager` (admin). Payment tokens: `tok_visa` succeeds, `tok_declined` is declined,
`tok_unavailable` simulates a provider outage.

## Test it

You need JDK 25 and Maven. Integration tests also need a running Docker.

```bash
make unit     # fast, without Docker
make test     # unit and integration tests
make check    # everything CI runs: all tests, coverage, Checkstyle, SpotBugs
```

## Documentation

| Document | Content |
|---|---|
| [Build guide](docs/BUILD_GUIDE.md) | **Start here**: build the project step by step, up to a published image |
| [Requirements and domain](docs/01-requirements-and-domain.md) | Requirements, bounded contexts, aggregates, state machines, glossary |
| [Architecture](docs/02-architecture.md) | C4 diagrams, dependency rules, transactions, module responsibilities |
| [Persistence and concurrency](docs/03-persistence.md) | How overselling is prevented, locking choices, query plans |
| [Messaging and saga](docs/04-messaging-and-saga.md) | Outbox, inbox, retries, sequence diagrams, guarantees |
| [Security](docs/05-security.md) | Roles, ownership, rate limits, payment data |
| [Testing](docs/06-testing.md) | Test layers and what each one proves |
| [Operations](docs/07-operations.md) | Deployment, rollback, backup, runbooks |
| [Architecture review](docs/08-architecture-review.md) | Known weaknesses, scored and prioritised |
| [Decisions](docs/adr) | Architecture decision records |
