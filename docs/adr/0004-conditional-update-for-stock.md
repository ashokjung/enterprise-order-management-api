# 4. Conditional update for stock

**Status:** accepted

**Context.** Many buyers may want the last unit at the same time.

**Decision.** Reserve with a single conditional `update`, protected by a `check` constraint. Optimistic locking would make most
buyers of a popular product fail and retry. Holding the stock in Redis would be faster, but creates a second truth that can differ
from the database.

**Consequences.** Correct without retries. Reservations for one product happen one after the other, which limits the rate for a
single very popular product. If a load test shows that this matters, split its stock over several rows.
