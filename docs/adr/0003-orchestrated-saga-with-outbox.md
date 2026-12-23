# 3. Orchestrated saga with transactional outbox

**Status:** accepted

**Context.** An order touches stock, a payment provider and the warehouse. These cannot share a transaction. Sending a message
directly after a commit loses it when the process crashes in between.

**Decision.** `OrderProcess` controls the workflow. Messages are written to an outbox table in the business transaction, and a relay
polls it. Consumers store processed message ids. Change data capture (Debezium) was considered: it avoids polling, but is one more
system to operate.

**Consequences.** No lost messages and visible workflow logic. Messages arrive up to half a second later and may repeat, which every
consumer must handle.
