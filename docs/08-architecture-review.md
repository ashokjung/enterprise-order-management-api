# Architecture review

A critical look at this code base. **Verdict: a sound basis, not ready for production.** Findings 1 to 4 must be closed first.

| # | Severity | Component | Finding | Business impact | Fix | Regression test |
|---|---|---|---|---|---|---|
| 1 | Critical | Payment | Only `SimulatedPaymentGateway` exists | No money can be collected. The application refuses to start without it, so this cannot be overlooked | Implement `PaymentGateway` for your provider, passing our ids as idempotency keys | Contract tests in the provider's sandbox: the same key twice, unknown outcome |
| 2 | High | Payment | Capture happens after dispatch. If it fails for good, only a dead letter and an alert remain | Goods left without payment | A list of uncaptured payments for finance; renew authorizations before they expire (often 7 days) | Capture fails 5 times: payment appears in the list |
| 3 | High | Operations | No load test was run. Latency and availability targets are assumptions | Surprises at the first sale event | Test with production-like data; look at one very popular product, because its row lock is the natural bottleneck | Load test in the release pipeline |
| 4 | High | Audit | `updated_at` exists, but not **who** changed prices, stock or orders | Disputes and fraud cannot be investigated | Append-only audit table written by the use cases, which already know the `Actor` | A price change creates an audit row |
| 5 | Medium | Messaging | All consumers share one listener container | A slow payment provider occupies the threads that inventory needs | One container per module with its own concurrency | Blocked payment consumer; inventory still answers |
| 6 | Medium | Messaging | The relay always reads the oldest 100 rows. 100 messages that can never be routed would block everything behind them | All orders stop | Count attempts per row and set hopeless ones aside | 100 unroutable messages, then a good one |
| 7 | Medium | Order | The payment token stays in the order and the outbox after use | More sensitive data than necessary | Clear it after authorization; shorten outbox retention | Token is gone after `payment.authorized` |
| 8 | Medium | Observability | The correlation id crosses the outbox, the trace context does not | One order appears as several traces | Store `traceparent` with the outbox row and restore it on publishing | One trace id from request to consumer |
| 9 | Medium | Privacy | Customer data can be deactivated but not erased or exported | Data protection requests need manual work | Add erasure that anonymises the profile and keeps orders | Erased profile, readable order |
| 10 | Medium | Security | `/actuator/prometheus` and the API documentation need no login; only ingress and network policy hide them | Business figures visible inside the cluster | Move management to a separate port | Request on the main port answers 404 |
| 11 | Low | Order list | Offset paging gets slower with depth, and `count(*)` runs for every page | Slow staff screens with millions of orders | Page by key (`created_at`, `id`) | Query plan for page 10,000 |
| 12 | Low | Rate limit | Fixed windows allow twice the limit around a minute change | Small | Token bucket in a Lua script | Burst across the boundary |
| 13 | Low | Structure | Cart checkout runs in the order's transaction | One more thing to replace when modules are separated | Accept until then | none |

## Checked and found sound

- **Overselling:** prevented by one statement and a constraint, tested with simultaneous buyers.
- **Transactions:** no provider or broker call inside a business transaction. The outbox relay holds a transaction while it waits for
  confirms, on purpose: it blocks only its own rows, which others skip.
- **Aggregate boundaries:** no transaction changes order, stock and payment together.
- **Access to other customers' data:** the owner always comes from the token.

## Scores

| Area | Score | Reason |
|---|---|---|
| Architecture | 8 | Clear boundaries, enforced by a test; one shared database |
| Security | 7 | Good access control; findings 7, 9 and 10 |
| Reliability | 8 | Every failure has a compensation; findings 2 and 6 |
| Scalability | 6 | Stateless instances, but nothing measured |
| Maintainability | 8 | Business logic without frameworks, fast tests |
| Production readiness | 5 | Findings 1 to 4 |

The scores are the author's own judgement. Have someone review this who did not write it.
