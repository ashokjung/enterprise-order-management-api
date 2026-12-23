# 5. Capture money on dispatch

**Status:** accepted

**Context.** Money can be taken when ordering, or only held and taken later.

**Decision.** Authorize when ordering, capture when the parcel leaves.

**Consequences.** A cancelled order is never charged, so no refund is needed. In return, authorizations can expire and a capture can
fail after the goods have left (review finding 2).
