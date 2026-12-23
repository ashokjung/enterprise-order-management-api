# Build guide

Build the project in this order. Each step compiles and has its own tests, so you always know that what you have works. Every step
names the files in this repository; read them, or type them yourself and compare.

`oms/` below means `src/main/java/com/ashokjung/oms/`, and `test/` means `src/test/java/com/ashokjung/oms/`.

## Step 0: Tools

```bash
java -version     # 25
mvn -version      # 3.9 or later, and it must report Java 25
docker version    # Docker Desktop is running
```

On a Mac: `brew install openjdk@25 maven jq`, and follow the instructions Homebrew prints to make JDK 25 the active one.

## Step 1: Project skeleton

Create `pom.xml` and `oms/OmsApplication.java`.

Note the RabbitMQ starter: from Spring Boot 4.2 it is `spring-boot-starter-rabbitmq`. `spring-boot-starter-amqp` now means AMQP 1.0.

**Check:** `mvn -q compile`

## Step 2: Shared kernel

`oms/shared/domain` (Money, exceptions), `oms/shared/application` (Actor, TransactionRunner, IdempotencyStore) and
`oms/shared/messaging` (Envelope, Inbox, MessagePublisher). Plain Java, no Spring.

The idea to understand: use cases need transactions, so they ask for a `TransactionRunner`. Spring implements it later. That is why
all business logic can be tested without Spring.

**Check:** `mvn test -Dtest=MoneyTest`

## Step 3: Domain and use cases, one module at a time

In each module write `domain`, then `application`, then `api` (what other modules may use).

| Order | Module | What to look at |
|---|---|---|
| 1 | customer, product | The simplest aggregates |
| 2 | pricing, cart | `PricingService.quote`: prices are calculated once, then copied into the order |
| 3 | inventory | `StockRepository.tryReserve` and the sorted lines in `InventoryService.reserve` |
| 4 | payment | `PaymentService`: the provider is never called inside a transaction |
| 5 | order | `OrderStatus.next()` is the state machine, `OrderProcess` is the saga |
| 6 | fulfilment, shipment, returns | `FulfilmentService.cancel`, `ReturnPolicy.refundFor` |

Write `test/support/OmsWorld.java` alongside. It connects all modules in memory, so you can test a whole order before any database exists.

**Check:** `mvn test -Dtest='Order*Test,PaymentServiceTest,ReturnPolicyTest,ArchitectureTest'`

`OrderSagaChaosTest` is the most valuable one. It shuffles, repeats and fails messages in 400 random runs and checks that no stock
and no money is left behind. Delete a compensation in `OrderProcess` and watch it fail.

## Step 4: Database

`src/main/resources/db/migration/V1__schema.sql`, then the `adapter/persistence` packages and `oms/platform/persistence`.

Never edit a migration that has been released. Add `V2__...sql` instead.

**Check:** `mvn verify -Dit.test='PersistenceIT,InventoryConcurrencyIT'` (Docker must run)

## Step 5: Messaging

`oms/platform/messaging`, in this order: `MessageCatalog`, `EnvelopeCodec`, `RabbitTopology`, `OutboxPublisher`, `OutboxRelay`,
`MessageListener`.

**Check:** `mvn verify -Dit.test=MessagingIT`

## Step 6: REST API and security

`oms/platform/web`, `oms/platform/config`, then the `adapter/web` packages.

**Check:** `mvn verify -Dit.test='ApiContractIT,OrderWorkflowIT'`

## Step 7: Full build, exactly as in CI

```bash
./build.sh
```

This runs the same Maven goals as your platform's `java-ci.yml`, including its Checkstyle and SpotBugs rules. Fix findings here
instead of waiting for GitHub. The result is written to `build.log`, and coverage to `target/site/jacoco/index.html`.

## Step 8: Containers

`Dockerfile`, `compose.yaml` and `deploy/local`.

```bash
make up
make demo
```

With `OTLP_ENABLED=true docker compose --profile observability up --build` you also get Grafana (http://localhost:3000, `admin` /
`local-only`) and traces in Jaeger (http://localhost:16686).

## Step 9: CI and the Docker image

1. On Docker Hub, create a personal access token with **Read & Write** permission.
2. On GitHub, create the repository `enterprise-order-management-api`.
3. In its Settings, under Secrets and variables → Actions, add `DOCKERHUB_USERNAME` and `DOCKERHUB_TOKEN`.
4. Push the project:

   ```bash
   git init -b main
   git add .
   git commit -m "Enterprise order management API"
   git remote add origin https://github.com/<your-user>/enterprise-order-management-api.git
   git push -u origin main
   ```

What `.github/workflows/ci.yml` does with `ashokjung/github-actions-platform`:

```mermaid
flowchart LR
  push[Push or pull request] --> ci[java-ci.yml<br/>tests, 80% coverage, Checkstyle, SpotBugs,<br/>Gitleaks, Semgrep, Trivy, CodeQL]
  push --> helm[Lint Helm chart]
  ci --> image[docker-build.yml<br/>build and scan image]
  helm --> image
  image -->|main or tag only| hub[(Docker Hub<br/>+ SBOM + provenance)]
```

To release a version: `git tag v1.0.0 && git push origin v1.0.0`.

| If CI fails with | Then |
|---|---|
| "registry credentials are missing" | Step 9.3 was skipped |
| A coverage error | Open the `oms-jar-reports` artifact, or lower `coverage-threshold` for a while |
| Trivy findings in the image | Update the base image or the Spring Boot version; Dependabot proposes both |
| Workflow not found | The platform repository must be public, or allow access under its Settings → Actions → General |

## Step 10: Kubernetes

Read [Operations](07-operations.md). Two things are needed first: a Secret with the credentials, and for production a real
`PaymentGateway` implementation in place of the simulated one.
