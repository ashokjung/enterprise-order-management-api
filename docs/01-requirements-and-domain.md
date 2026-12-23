# Requirements and domain

## Functional requirements

| Area | The system must |
|---|---|
| Customers | Give each login one profile; let an administrator deactivate it |
| Products | Maintain a catalogue; withdraw products without losing order history |
| Pricing | Keep one price per product and currency; support percentage discounts with a period and a minimum |
| Cart | Keep one cart per customer; order it as a whole |
| Orders | Place, list, confirm and cancel orders; keep price and product name as they were when ordered |
| Inventory | Reserve all items of an order or none; never go below zero |
| Payments | Authorize when ordering, capture on dispatch, void on cancellation, refund on return |
| Fulfilment | Pick, dispatch, or report that an order cannot be fulfilled |
| Shipments | Record and show tracking events |
| Returns | Accept returns for 30 days, refund the amount really paid, put goods back in stock |

## Non-functional requirements

| Quality | Target | How it is met |
|---|---|---|
| Correct stock | No oversell under any load | One conditional update, plus a database constraint |
| Reliability | Every order reaches a final or waiting state after a crash | Outbox, inbox, retries, timeout job |
| Latency | 95% of requests under 500 ms | No provider or broker call during a request |
| Availability | Orders are accepted while RabbitMQ or Redis is down | Outbox buffers; the rate limiter fails open |
| Traceability | One id from request to last message | Correlation and causation ids |
| Security | Customers see only their own data | Ownership check in the use case, 404 for others |

The latency and availability targets are design goals. They have not been measured under load.

## User journeys

1. **Buy:** a customer fills the cart and orders. The answer comes at once with status `PENDING`. Stock and payment are checked in
   the background and the order becomes `CONFIRMED`, or `REJECTED` with a reason.
2. **Check first:** the customer orders with `autoConfirm: false`, sees `PAYMENT_AUTHORIZED`, and confirms within 30 minutes.
3. **Change of mind:** before confirmation, cancelling works at once. After it, the warehouse must stop first (`CANCELLING`). If the
   parcel has already left, the order becomes `SHIPPED` and the customer can return it.
4. **Send back:** the customer requests a return, staff approve it, the goods arrive, money and stock are corrected.

## Bounded contexts

```mermaid
flowchart LR
  Cart -->|asks| Customer
  Cart -->|asks| Product
  Cart -->|asks| Pricing
  Pricing -->|asks| Product
  Order -->|asks| Customer
  Order -->|asks| Pricing
  Order -->|asks| Cart
  Order <-.->|messages| Inventory
  Order <-.->|messages| Payment
  Order <-.->|messages| Fulfilment
  Fulfilment -.->|messages| Shipment
  Shipment -.->|messages| Order
  Shipment -->|asks| Order
  Returns -->|asks| Order
  Returns <-.->|messages| Payment
  Returns -.->|messages| Inventory
```

Solid arrows are direct calls that only read (the cart checkout is the one exception: it empties the cart in the order's
transaction). Dotted arrows are messages. Everything that changes stock, money or parcels uses messages.

## Aggregates

| Aggregate | Why the boundary is here | Must be atomic |
|---|---|---|
| Order | Lines, amounts and status only make sense together. Stock and payment are left out, or every order would lock them | Status change + outgoing message |
| StockLevel (per SKU) | The one number that buyers compete for; as small as possible to keep the lock short | Check and reserve in one statement |
| Reservation (per order) | Records what an order holds, so that giving it back is exact and happens once | All lines of the order |
| Payment | Refunds may never exceed the captured amount, so refunds live inside it | Refund limit check + refund record |
| FulfilmentTask | Dispatch and cancellation compete; the version check lets exactly one win | Status change + event |
| Shipment | Tracking is an ordered history that ends at delivery | New event + status |
| ReturnRequest | Moves through its own approval; many can exist per order | Total returned quantity per order (lock) |
| Cart | One customer, one cart | Checkout + new order |
| Product, Price, Discount, Customer | Change independently, by different people | Themselves only |

**Value objects:** Money, OrderAmounts, OrderLine, TrackingEvent, Refund. **Domain service:** ReturnPolicy, because the refund depends
on an order and all its earlier returns. **Domain events:** see the [message list](04-messaging-and-saga.md#messages).

## Rules that always hold

1. `0 <= reserved <= on hand` for every SKU.
2. An order's total is its subtotal less the discount, and more than zero.
3. Order lines and amounts never change after creation.
4. Money is captured only when goods have left the warehouse.
5. A cancelled or rejected order holds no stock and no payment once its messages are processed.
6. Refunds never exceed the captured amount, and returning everything refunds exactly what was paid.
7. One idempotency key creates at most one order.

## State machines

```mermaid
stateDiagram-v2
  [*] --> PENDING
  PENDING --> INVENTORY_RESERVED: stock reserved
  PENDING --> REJECTED: out of stock
  INVENTORY_RESERVED --> PAYMENT_AUTHORIZED: payment authorized
  INVENTORY_RESERVED --> REJECTED: payment declined
  PAYMENT_AUTHORIZED --> CONFIRMED: automatic or by customer
  CONFIRMED --> FULFILLING: picking started
  CONFIRMED --> CANCELLING: cancel
  FULFILLING --> CANCELLING: cancel
  FULFILLING --> SHIPPED: dispatched
  CANCELLING --> CANCELLED: warehouse stopped
  CANCELLING --> SHIPPED: parcel had already left
  SHIPPED --> DELIVERED
  PENDING --> CANCELLED: cancel or timeout
  INVENTORY_RESERVED --> CANCELLED: cancel or timeout
  PAYMENT_AUTHORIZED --> CANCELLED: cancel or timeout
  CONFIRMED --> CANCELLED: warehouse failure
  FULFILLING --> CANCELLED: warehouse failure
```

| Aggregate | States |
|---|---|
| Payment | PENDING → AUTHORIZED → CAPTURED; PENDING → DECLINED; PENDING or AUTHORIZED → VOIDED |
| Reservation | RESERVED → COMMITTED or RELEASED |
| Fulfilment | QUEUED → PICKING → DISPATCHED; QUEUED or PICKING → CANCELLED or FAILED |
| Return | REQUESTED → APPROVED → RECEIVED → REFUNDED; REQUESTED → REJECTED |

## Failure scenarios

| Failure | Recovery |
|---|---|
| Crash after the order is saved | The first message is in the same transaction and is sent after the restart |
| RabbitMQ is down | Orders are accepted; messages wait in the outbox |
| A message arrives twice or late | Inbox, and transitions that check the current state |
| Payment provider is slow or down | Retries, then dead letter; after 15 minutes the order is cancelled and everything is given back |
| Cancellation overtakes a reservation or authorization | The late success is undone at once |
| Warehouse cannot fulfil | Order is cancelled, stock released, payment voided |
| Capture fails after dispatch | Retries, then dead letter and an alert: a person must decide |

## Glossary

| Term | Meaning |
|---|---|
| Authorize / capture / void | Hold money / take it / let it go without taking it |
| Reserve / commit / release | Hold stock / remove it because it left / let it go |
| Compensation | A new action that undoes the business effect of an earlier one |
| Dead order | An order that is `CANCELLED` or `REJECTED` |
| SKU | The code of a sellable product |

## Assumptions

| # | Assumption | If it is wrong |
|---|---|---|
| 1 | One warehouse | Stock and reservations need a location |
| 2 | An order ships in one parcel | Fulfilment and capture become per parcel |
| 3 | Prices include tax; shipping is free | Pricing needs tax and shipping lines |
| 4 | One company uses the system | Every table and query needs a tenant id |
| 5 | The payment provider supports idempotency keys | The payment module needs its own reconciliation |
| 6 | Staff enter carrier updates | Add an adapter for the carrier's webhook |
