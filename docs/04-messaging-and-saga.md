# Messaging and saga

## Success

```mermaid
sequenceDiagram
  actor C as Customer
  participant O as Order
  participant I as Inventory
  participant P as Payment
  participant F as Fulfilment
  participant S as Shipment
  C->>O: POST /orders
  O-->>C: 201 PENDING
  O->>I: inventory.reserve
  I->>O: inventory.reserved
  O->>P: payment.authorize
  P->>O: payment.authorized
  Note over O: CONFIRMED
  O->>F: fulfilment.start
  F->>O: fulfilment.started
  F->>O: fulfilment.dispatched
  F->>S: fulfilment.dispatched
  Note over O: SHIPPED
  O->>P: payment.capture
  O->>I: inventory.commit
  S->>O: shipment.delivered
  Note over O: DELIVERED
```

## Failures

```mermaid
sequenceDiagram
  participant O as Order
  participant I as Inventory
  participant P as Payment
  participant F as Fulfilment
  rect rgba(200, 80, 80, 0.12)
    Note over O,P: Payment declined
    P->>O: payment.declined
    O->>I: inventory.release
    Note over O: REJECTED
  end
  rect rgba(200, 160, 60, 0.12)
    Note over O,F: Cancelled after confirmation
    O->>F: fulfilment.cancel
    F->>O: fulfilment.cancelled
    O->>I: inventory.release
    O->>P: payment.void
    Note over O: CANCELLED
  end
  rect rgba(80, 120, 200, 0.12)
    Note over O,I: Cancellation overtakes the reservation
    Note over O: CANCELLED
    O->>I: inventory.release (nothing reserved yet)
    I->>O: inventory.reserved (late)
    O->>I: inventory.release
  end
```

The last case is the rule that makes cancellation safe: **a success reply for a dead order is undone at once.**

| Failure | Compensation |
|---|---|
| Out of stock | None needed, nothing was held |
| Payment declined | Release stock |
| Cancelled before confirmation, or timeout | Release stock, void payment |
| Cancelled after confirmation | Stop the warehouse, then release stock and void payment |
| Warehouse failure | Release stock, void payment |

## Why an orchestrated saga

`OrderProcess` decides every next step. With pure events, each module would react to the others, and the answer to "what happens
when payment fails?" would be spread over five places.

## Guarantees

**Messages are delivered at least once, and in no guaranteed order.** Duplicates must be expected because no system can both do work
and record that it did so in two places at the same instant:

- The relay publishes, then crashes before marking the row: it publishes again.
- A consumer commits, then crashes before acknowledging: RabbitMQ delivers again.

The *effect* happens once, because each consumer stores the message id in the same transaction as its work.

| Step | Mechanism |
|---|---|
| Change and message together | Outbox: both in one transaction |
| Outbox to broker | Publisher confirm, `mandatory` flag, persistent message, quorum queue |
| Broker to consumer | Acknowledged only after the commit |
| Duplicate | Inbox: primary key (consumer, message id) |
| Wrong order | Transitions check the current state; a message that is too early is retried |

## Queues

Exchange `oms.messages` (topic, durable). Per consumer:

| Queue | Purpose |
|---|---|
| `oms.<module>` | Work |
| `oms.<module>.retry` | Waits 10 seconds, then returns to work |
| `oms.<module>.dlq` | After 5 attempts, or at once if unreadable. Raises an alert |

The retry delay is a queue argument. RabbitMQ refuses to change it on an existing queue: delete the empty `.retry` queue first.

## Messages

`MessageCatalog` lists every type with its version and consumers, and creates the queue bindings from it.

```json
{
  "messageId": "0d2f4a52-4d4e-4a42-8d3a-3f0f0e6f1c22",
  "type": "payment.authorize.v1",
  "version": 1,
  "occurredAt": "2026-01-15T10:00:00Z",
  "correlationId": "request-42",
  "causationId": "5c0e...",
  "payload": {"orderId": "7b1f...", "amount": {"amount": 12.50, "currency": "EUR"}, "paymentToken": "tok_visa"}
}
```

`correlationId` is the same for everything one request caused. `causationId` is the message that led directly to this one.

**Changing a message:** a new optional field is fine, readers ignore what they do not know. Anything else needs a new version: add
`payment.authorize.v2` next to v1, deploy consumers that understand both, switch the producer, and remove v1 when its queue is empty.
`MessageCatalogTest` fails when a published schema changes.

## Timeouts

A job runs every minute:

| Order has been in | For | Action |
|---|---|---|
| PENDING, INVENTORY_RESERVED | 15 min | Cancel and give everything back |
| PAYMENT_AUTHORIZED | 30 min | Cancel: the customer did not confirm |
| CONFIRMED, CANCELLING | 15 min | Send the warehouse command again |

`CONFIRMED` also covers orders waiting normally for picking. Repeating the command is harmless, because the warehouse ignores it
when the task exists.
