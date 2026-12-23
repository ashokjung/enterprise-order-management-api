# Persistence and concurrency

## No overselling

The dangerous version reads the stock, compares it in Java, and writes it back. Two buyers read "1 left", and both succeed.

This project uses one statement:

```sql
update stock_item set reserved = reserved + ? where sku = ? and on_hand - reserved >= ?
```

PostgreSQL locks the row. A second buyer waits, and then PostgreSQL checks the condition **again** with the new value. It no longer
matches, zero rows are updated, and the order is rejected. If some future code gets this wrong, the constraint
`reserved <= on_hand` still refuses the write.

Orders with several items reserve them in SKU order. Without that, order 1 (A, B) and order 2 (B, A) could wait for each other
forever.

`InventoryConcurrencyIT` proves both.

## Which lock where

| Approach | Good for | Bad for | Used for |
|---|---|---|---|
| Conditional update | Counters under heavy competition; no retries, shortest lock | Rules that need more than one row | Stock |
| Optimistic (`@Version`) | Changes that rarely collide | Heavy competition: most attempts fail and repeat | Orders, payments, fulfilment, shipments, returns |
| Pessimistic (`for update`) | Read, decide, write on existing rows | Long transactions | An order's reservations; outbox rows with `skip locked` |
| Advisory lock | Competing to create rows that do not exist yet | Forgetting that every writer must take it | New returns for one order |
| Unique key | "Only once" | Anything else | Idempotency keys, inbox, one payment per order |

An optimistic conflict becomes HTTP 409 for a client and an automatic retry for a message.

## JPA or SQL

JPA maps aggregates that are loaded, changed and saved as a whole. Plain SQL is used where the statement itself is the logic: stock,
outbox, inbox, idempotency keys and prices. Both use the same transaction. Entities never leave their package, and controllers
return their own response types.

## Queries

| Topic | Decision |
|---|---|
| N+1 | The order list selects columns, not entities, and has no lines. One order loads in two queries |
| Paging | Offset paging, at most 100 rows, with the id as last sort key so that rows never repeat |
| Pool | 15 connections per instance. Instances × 15 must stay below `max_connections` |
| Lazy loading in views | Off (`open-in-view: false`) |

Indexes and the query each one serves:

| Index | Query |
|---|---|
| `customer_order (customer_id, created_at desc)` | My orders, newest first |
| `customer_order (created_at desc)` | All orders, newest first |
| `customer_order (updated_at)` for open orders | Timeout job; stays small because finished orders are not in it |
| `outbox_message (seq)` for unpublished | Outbox relay |

To check a plan on production-like data:

```sql
explain (analyze, buffers)
select id, status, total from customer_order where customer_id = '...' order by created_at desc, id limit 20;
```

Expect an index scan on `customer_order_customer_idx`. A sequential scan is normal only while the table is small.

## Audit fields

Every business table has `created_at`; tables that change also have `updated_at`, kept by a trigger, so that no code path can forget
it. Who made a change is not stored yet; see the [review](08-architecture-review.md).
