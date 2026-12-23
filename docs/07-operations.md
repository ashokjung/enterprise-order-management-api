# Operations

## Deploy

1. Create the Secret once per namespace. Use External Secrets or Sealed Secrets in shared clusters.

   ```bash
   kubectl -n oms-dev create secret generic oms-secrets \
     --from-literal=DB_USERNAME=... --from-literal=DB_PASSWORD=... \
     --from-literal=RABBITMQ_USERNAME=... --from-literal=RABBITMQ_PASSWORD=... --from-literal=REDIS_PASSWORD=...
   ```

2. Replace the example hosts in `deploy/helm/oms/values-dev.yaml` or `values-prod.yaml`.
3. Install by digest, which the CI summary shows:

   ```bash
   helm upgrade --install oms deploy/helm/oms -n oms-dev -f deploy/helm/oms/values-dev.yaml \
     --set-string image.digest=sha256:... --atomic --timeout 10m
   ```

The platform's `deploy-helm.yml` can do this from CI, because the chart uses the value names it expects (`image.repository`,
`image.digest`). To see plain Kubernetes manifests, use `helm template` with the same arguments.

RabbitMQ needs three nodes for the quorum queues to survive the loss of one.

## Roll back

```bash
helm history oms -n oms-dev
helm rollback oms <revision> -n oms-dev
```

This restores the application, not the database. It works only if the old version can use the new schema, so follow the next section.

## Database migrations

Flyway runs at startup; one instance migrates while the others wait. During a rolling update the old version runs on the new
schema, so change it in two releases:

1. **Expand:** add the new column (nullable or with a default) and write to both.
2. **Contract:** remove the old column in a later release.

Create indexes on large tables with `create index concurrently`, in a migration of its own with `executeInTransaction=false`.

## Backup and restore

Use continuous archiving (point-in-time recovery), from your cloud provider or with pgBackRest. Suggested targets: lose at most 5
minutes, be back within an hour. A backup counts only after a restore was tested, so do that every quarter.

After restoring to an earlier time:

1. Keep the application stopped. Purge the work and retry queues: their messages belong to a future that no longer exists.
2. Start the application. Unsent outbox messages are published, and stuck orders time out.
3. Compare payments since the restore point with the provider's report. This step is manual.

RabbitMQ and Redis need no backup.

## Observe

Logs are JSON (Elastic Common Schema). Search for `correlationId` to see one request with all its messages. Metrics are at
`/actuator/prometheus`; alerts and a Grafana dashboard are in `deploy/monitoring`. Set `OTLP_ENABLED=true` for traces.

| Health check | Fails when |
|---|---|
| `/actuator/health/liveness` | The process is broken and should restart |
| `/actuator/health/readiness` | The database is not reachable |

## Runbooks

### Dead letters

*Alert OmsDeadLetters: a message failed 5 times or could not be read.*

1. Find the log line with `gave up on`. It has the consumer, type, message id and the error.
2. Fix the cause.
3. Move the messages back: in the RabbitMQ console open `oms.<module>.dlq`, choose **Move messages** and enter `oms.<module>`
   (needs the shovel plugins). Repeating is safe because of the inbox. A moved message has one attempt left, since its counter is kept.
4. For `payment.capture`, act the same day: the goods have left and the money has not been taken.

### Outbox stalled

*Alert OmsOutboxStalled: messages do not reach RabbitMQ. Orders are still accepted, but stay `PENDING`.*

1. Is RabbitMQ up, and is it blocking publishers because of a memory or disk alarm?
2. Log line `did not confirm`: no queue is bound for this type, or a queue refuses messages.
3. Nothing needs to be repeated: the relay continues by itself. After more than 15 minutes, orders will have been cancelled by the
   timeout. To prevent that during a long outage, raise `OMS_WORKFLOWTIMEOUT`.

### Stuck orders

*Alert OmsOrdersTimedOut: many orders were cancelled by a timeout.*

1. `select status, count(*) from customer_order group by status` shows the step they are stuck in.
2. Look at the queue of the module that should have answered: is it growing, and are there dead letters?
3. Often the payment provider is slow. Customers see the orders as cancelled with reason `TIMEOUT` and can order again.

### High error rate

1. Compare with the last deployment. If it started then, roll back first and analyse later.
2. Connections waiting for the pool: look for long queries in `pg_stat_activity` before making the pool larger.
3. Take a correlation id from an error response and search the logs.

### Stock looks wrong

This must return no rows. If it does, stop adjusting stock and investigate:

```sql
select s.sku, s.reserved, coalesce(sum(r.quantity), 0) as reservations
from stock_item s left join stock_reservation r on r.sku = s.sku and r.status = 'RESERVED'
group by s.sku, s.reserved having s.reserved <> coalesce(sum(r.quantity), 0);
```
