# Architecture

One application, ten modules, one Maven module. Each module is a small hexagon: `domain` and `application` are plain Java, and
`adapter` connects them to the outside.

## Context

```mermaid
C4Context
  Person(customer, "Customer")
  Person(staff, "Staff", "Warehouse, finance, order management")
  System(oms, "Order Management", "Orders, stock, payments, returns")
  System_Ext(idp, "Identity provider", "OIDC, for example Keycloak")
  System_Ext(psp, "Payment provider", "Simulated in this repository")
  Rel(customer, oms, "Orders", "HTTPS")
  Rel(staff, oms, "Processes orders", "HTTPS")
  Rel(oms, idp, "Fetches signing keys", "HTTPS")
  Rel(oms, psp, "Authorize, capture, refund", "HTTPS")
```

## Containers

```mermaid
C4Container
  Person(user, "Customer or staff")
  System_Boundary(oms, "Order Management") {
    Container(app, "API and workers", "Spring Boot, 2 to 6 instances", "REST, message handling, scheduled jobs")
    ContainerDb(db, "Database", "PostgreSQL", "State, outbox, inbox")
    ContainerQueue(mq, "Broker", "RabbitMQ", "Work, retry and dead-letter queues")
    ContainerDb(redis, "Counters", "Redis", "Rate limits")
  }
  Rel(user, app, "JSON", "HTTPS")
  Rel(app, db, "SQL")
  Rel(app, mq, "Publishes and consumes", "AMQP 0.9.1")
  Rel(app, redis, "Counts requests")
```

## Components of one module

```mermaid
flowchart LR
  http([HTTP]) --> web[adapter.web<br/>OrderController]
  mq([RabbitMQ]) --> listener[platform.messaging<br/>MessageListener] --> handler
  subgraph application
    service[OrderService]
    handler[OrderMessageHandler]
    process[OrderProcess]
    port[[OrderRepository port]]
  end
  subgraph domain
    order[Order, OrderStatus]
  end
  web --> service --> process --> order
  handler --> process
  service --> port
  jpa[adapter.persistence<br/>JpaOrderRepository] -. implements .-> port
  jpa --> db[(PostgreSQL)]
```

## Modules

| Module | Responsible for | Offers to others (`api`) |
|---|---|---|
| customer | Profiles and their link to a login | `CustomerDirectory` |
| product | Catalogue | `ProductCatalog` |
| pricing | Prices, discounts, quotes | `PriceQuoter` |
| cart | Cart content | `CartAccess` |
| order | Order lifecycle and the saga | `OrderLookup` |
| inventory | Stock and reservations | Reserve, release, commit, restock messages |
| payment | Money and the payment provider | Authorize, capture, void, refund messages |
| fulfilment | Warehouse work | Start and cancel messages, progress events |
| shipment | Parcel tracking | `ShipmentDelivered` |
| returns | Returns and refund amounts | Nothing |
| shared | Money, errors, ports used by every module | Everything in it |
| platform | Wiring, messaging, security, error format | Only to adapters |

## Dependency rules

`ArchitectureTest` fails the build when one of these is broken:

1. `domain`, `application`, `api` and `shared` import only the JDK and project code. No Spring, no JPA.
2. A module uses another module only through its `api` package.
3. Dependencies point inwards: `adapter` → `application` → `domain`.
4. Only adapters may use `platform`.

Two modules may know each other's `api` (order and shipment do), because an `api` package contains only interfaces and messages.

## Transactions

| Use case | One transaction contains |
|---|---|
| Place an order | Idempotency key, cart checkout, order, first message |
| Handle a message | Inbox entry, state change, following messages |
| Payment | Two short transactions with the provider call between them, never inside |
| Timeout job | One transaction per order |

## Configuration

Settings come from environment variables; `application.yaml` holds safe defaults. Secrets have no working default. The simulated
payment provider must be switched on explicitly, so a production deployment without a real one does not start.

## The way to separate services

A module can move out when it needs its own scaling or team. What is already prepared: no foreign keys or joins between modules, and
all state changes by message. What remains: replace direct calls such as `PriceQuoter` with a client, give the service its own
outbox and inbox tables, and keep the message contracts. Inventory and payment are the easiest candidates, because nobody calls
them directly.
