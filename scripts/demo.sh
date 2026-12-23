#!/usr/bin/env bash
# Walks one order from the catalogue to delivery against the local stack (make up, or make up-auth). Needs curl and jq.
set -euo pipefail
cd "$(dirname "$0")/.."

# setting <name> <default>: the environment first, then .env, then the default
setting() {
  local value="${!1:-}"
  [[ -z "$value" && -f .env ]] && value=$(sed -n "s/^$1=//p" .env)
  echo "${value:-$2}"
}
API=http://localhost:$(setting APP_PORT 8080)/api/v1
KEYCLOAK=http://localhost:$(setting KEYCLOAK_PORT 8180)/realms/oms/protocol/openid-connect/token
SKU="MUG-$RANDOM"

token() {
  curl -fsS "$KEYCLOAK" -d grant_type=password -d client_id=oms-local -d "username=$1" -d password=local-only | jq -r .access_token
}
if [[ $(curl -sS -o /dev/null -w '%{http_code}' "$API/orders") == 401 ]]; then
  MANAGER=$(token manager)
  ALICE=$(token alice)
else
  # Login is switched off: the API ignores the Authorization header, and one local user plays both roles.
  MANAGER=none
  ALICE=none
fi

# call <token> <method> <path> [json]
call() {
  local args=(-sS --fail-with-body -X "$2" -H "Authorization: Bearer $1" -H "Content-Type: application/json")
  [[ $# -gt 3 ]] && args+=(-d "$4")
  curl "${args[@]}" "$API$3"
}

wait_for() {
  for _ in $(seq 1 60); do
    status=$(call "$ALICE" GET "/orders/$ORDER" | jq -r .status)
    [[ "$status" == "$1" ]] && { echo "   order is $status"; return; }
    sleep 0.5
  done
  echo "Order is $status, expected $1" >&2
  exit 1
}

echo "1. Create product $SKU with price and stock"
call "$MANAGER" POST /products "{\"sku\":\"$SKU\",\"name\":\"Blue mug\",\"description\":\"\"}" | jq -c .
call "$MANAGER" PUT "/prices/$SKU" '{"amount":12.50,"currency":"EUR"}' | jq -c .
call "$MANAGER" POST "/inventory/$SKU/adjustments" '{"delta":10}' | jq -c .

echo "2. Alice registers (a second run answers 409, which is fine) and orders"
call "$ALICE" POST /customers '{"name":"Alice","email":"alice@example.com"}' || true
echo
ORDER=$(curl -sS --fail-with-body -X POST "$API/orders" -H "Authorization: Bearer $ALICE" -H "Content-Type: application/json" \
  -H "Idempotency-Key: demo-$SKU" -H "X-Correlation-Id: demo-$SKU" \
  -d "{\"currency\":\"EUR\",\"items\":[{\"sku\":\"$SKU\",\"quantity\":2}],\"paymentToken\":\"tok_visa\"}" | jq -r .id)
echo "   order $ORDER"
wait_for CONFIRMED

echo "3. The warehouse picks and dispatches"
sleep 1
call "$MANAGER" POST "/fulfilments/$ORDER/pick" | jq -c .
call "$MANAGER" POST "/fulfilments/$ORDER/dispatch" '{"carrier":"DHL","trackingNumber":"T-1"}' | jq -c .
wait_for SHIPPED

echo "4. The carrier delivers"
sleep 1
call "$MANAGER" POST "/shipments/$ORDER/events" '{"status":"DELIVERED","location":"Front door"}' | jq -c .status
wait_for DELIVERED
call "$MANAGER" GET "/inventory/$SKU" | jq -c .
call "$MANAGER" GET "/payments/by-order/$ORDER" | jq -c .

echo "Done. Follow the whole workflow in the logs: docker compose logs app | grep demo-$SKU"
