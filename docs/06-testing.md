# Testing

| Layer | Classes | Proves | Needs Docker |
|---|---|---|---|
| Domain | `MoneyTest`, `OrderTest`, `ReturnPolicyTest`, `ShipmentTest` | Rules and state machines | no |
| Use cases | `*ServiceTest` | Behaviour with in-memory adapters | no |
| Saga | `OrderSagaTest` | Every success and failure path, duplicates, timeouts | no |
| Chaos | `OrderSagaChaosTest` | No stranded stock or money in 400 random message orders | no |
| Architecture | `ArchitectureTest` | Module boundaries | no |
| Contracts | `MessageCatalogTest`, `EnvelopeCodecTest` | Published message schemas stay readable | no |
| Adapters | `MessageListenerTest`, `RateLimitFilterTest`, `RoleConverterTest` | Retry, dead letter, limits, roles | no |
| Database | `PersistenceIT`, `InventoryConcurrencyIT` | Mapping, locking, no overselling, no deadlock | yes |
| Broker | `MessagingIT` | Outbox, deduplication, retry, dead letters | yes |
| API | `ApiContractIT`, `WithoutLoginIT`, `OrderWorkflowIT` | Status codes, security, the complete workflow | yes |

## Principles

- **Fakes instead of mocks for business logic.** `OmsWorld` runs the real services on in-memory adapters that roll back and check
  versions like a database. Mocks are used only at the edges (broker, Redis).
- **Deterministic.** Time comes from `MutableClock`. Random tests use fixed seeds, and a failure names its seed.
- **Builders.** `world.order().item("MUG", 2).token("tok_declined").place()` states only what matters.
- **Independent.** Each integration test creates its own product and customer, so order and parallel use do not matter. Nothing
  outside your machine is called.

## Coverage

CI requires 80% line coverage. More important is that tests fail when the logic is wrong. To check that, remove a line on purpose,
for example the `ReleaseStock` for dead orders in `OrderProcess`, and run `mvn test`.

## Not covered yet

Load tests, browser clients, upgrade tests from an older schema, and contract tests against a real payment provider.
