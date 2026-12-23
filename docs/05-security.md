# Security

## Who may do what

| Operation | CUSTOMER | ORDER_MANAGER | INVENTORY_MANAGER | FINANCE_ADMIN | ADMIN |
|---|---|---|---|---|---|
| Own profile, cart, orders, returns | own | | | | |
| Read any order | | yes | | yes | yes |
| Confirm or cancel any order | | yes | | yes | yes |
| Products | read | read | read | read | write |
| Prices, discounts | read | read | read | write | write |
| Stock | | read | write | | write |
| Payments | | read | | read | read |
| Fulfilment | | yes | yes | | yes |
| Tracking events, returns | | yes | | | yes |

Roles come from the token (`roles` or Keycloak's `realm_access.roles`). Unknown roles are ignored.

## Layers

1. **Token:** signature, issuer, audience and expiry are checked for every `/api` request. Any other path is denied unless listed.
2. **Role:** checked inside the use case, so it also holds when the use case is called from somewhere else than HTTP.
3. **Ownership:** the customer id always comes from the token, never from the request. Someone else's order answers **404**, not 403,
   so nobody can find out which ids exist. `customerId` as a filter is overwritten for customers.

## Running without login

`AUTH_ENABLED=false` (`oms.auth-enabled`) removes layer 1: every caller becomes the administrator `local-user`. It exists for local
use only. The application's own default is `true`, so a deployment is protected unless somebody switches it off; `compose.yaml` and
the Makefile set `false` and bind to 127.0.0.1. A warning is logged at startup. `SWAGGER_ENABLED=false` hides the API documentation.

## Other protections

| Risk | Protection |
|---|---|
| Card data | Only provider tokens (`tok_...`) are accepted; a card number fails validation. Card data must go from the browser directly to the provider |
| Injection | Bound parameters everywhere; the sort field is chosen from a fixed list |
| Too many requests | 300 per minute per user, counted in Redis (HTTP 429). If Redis fails, requests are allowed |
| Other websites | CORS allows no origin until one is configured |
| CSRF | Off, because browsers never send bearer tokens by themselves |
| Forged correlation ids in logs | Only 8 to 64 safe characters are accepted |
| Leaking internals | Unexpected errors return a generic message with the correlation id |
| Secrets | Environment only; the chart refers to an existing Secret. Gitleaks scans every push |
| Container | Non-root user, read-only file system, no capabilities |

Before the token is checked there is no rate limit, so a flood of invalid tokens must be stopped by the ingress or a firewall.

## Tests

`ApiContractIT` covers missing tokens, wrong roles and access to another customer's order over HTTP. `OrderServiceTest` covers the
same rules without HTTP. Customer isolation is tested; there is no tenant concept (assumption 4).
