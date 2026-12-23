package com.ashokjung.oms.order.adapter.web;

import com.ashokjung.oms.order.application.OrderFilter;
import com.ashokjung.oms.order.application.OrderService;
import com.ashokjung.oms.order.application.OrderSummary;
import com.ashokjung.oms.order.application.PlaceOrder;
import com.ashokjung.oms.order.domain.Order;
import com.ashokjung.oms.order.domain.OrderStatus;
import com.ashokjung.oms.platform.web.CurrentActor;
import com.ashokjung.oms.platform.web.PageResponse;
import com.ashokjung.oms.pricing.api.QuoteLine;
import com.ashokjung.oms.shared.application.PageQuery;
import com.ashokjung.oms.shared.domain.Money;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orders")
@Tag(name = "Orders")
class OrderController {

    record Item(
            @NotBlank @Size(max = 40) @Schema(example = "MUG-BLUE") String sku,
            @Min(1) @Max(999) @Schema(example = "2") int quantity) {
    }

    record CreateRequest(
            @NotNull @jakarta.validation.constraints.Pattern(regexp = "[A-Z]{3}") @Schema(example = "EUR") String currency,
            @Size(min = 1, max = 50) @Schema(description = "Leave out to order the content of the cart")
            List<@Valid Item> items,
            @Size(max = 40) String discountCode,
            @NotNull @jakarta.validation.constraints.Pattern(regexp = "tok_[A-Za-z0-9_]{3,100}")
            @Schema(description = "Token from the payment provider, never a card number", example = "tok_visa") String paymentToken,
            @Schema(description = "false: wait for POST /confirm after stock and payment are secured", defaultValue = "true")
            Boolean autoConfirm) {

        PlaceOrder toCommand() {
            List<QuoteLine> lines = items == null ? null : items.stream().map(i -> new QuoteLine(i.sku(), i.quantity())).toList();
            return new PlaceOrder(currency, lines, discountCode, paymentToken, autoConfirm == null || autoConfirm);
        }
    }

    record CancelRequest(@NotBlank @Size(max = 200) String reason) {
    }

    record LineResponse(String sku, String name, int quantity, Money unitPrice, Money total) {
    }

    record OrderResponse(UUID id, UUID customerId, OrderStatus status, String closeReason, List<LineResponse> lines, Money subtotal,
                         Money discount, Money total, Instant createdAt, Instant updatedAt, Instant deliveredAt) {

        static OrderResponse of(Order o) {
            return new OrderResponse(o.id(), o.customerId(), o.status(), o.closeReason(),
                    o.lines().stream().map(l -> new LineResponse(l.sku(), l.name(), l.quantity(), l.unitPrice(), l.total())).toList(),
                    o.amounts().subtotal(), o.amounts().discount(), o.amounts().total(),
                    o.createdAt(), o.updatedAt(), o.deliveredAt());
        }
    }

    private final OrderService orders;
    private final CurrentActor actor;

    OrderController(OrderService orders, CurrentActor actor) {
        this.orders = orders;
        this.actor = actor;
    }

    @PostMapping
    @Operation(summary = "Place an order", description = "Stock and payment are checked in the background; "
            + "read the order to follow its status. "
            + "Repeating the request with the same Idempotency-Key returns the same order.")
    @ApiResponse(responseCode = "201", description = "Order accepted with status PENDING")
    @ApiResponse(responseCode = "422", description = "A business rule was broken, or the key was used for another request")
    ResponseEntity<OrderResponse> create(@RequestHeader("Idempotency-Key") String key,
                                         @Valid @RequestBody CreateRequest request) {
        Order order = orders.place(actor.get(), request.toCommand(), key);
        return ResponseEntity.created(java.net.URI.create("/api/v1/orders/" + order.id())).body(OrderResponse.of(order));
    }

    @GetMapping
    @Operation(summary = "List orders", description = "Customers see only their own orders")
    PageResponse<OrderSummary> list(
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) Instant createdFrom,
            @RequestParam(required = false) Instant createdTo,
            @RequestParam(defaultValue = "createdAt") @Schema(allowableValues = {"createdAt", "total", "status"}) String sort,
            @RequestParam(defaultValue = "true") boolean descending,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        OrderFilter filter = new OrderFilter(customerId, status, createdFrom, createdTo);
        return PageResponse.of(orders.search(actor.get(), filter, new PageQuery(page, size, sort, descending)), o -> o);
    }

    @GetMapping("/{id}")
    OrderResponse get(@PathVariable UUID id) {
        return OrderResponse.of(orders.get(actor.get(), id));
    }

    @PostMapping("/{id}/confirm")
    @Operation(summary = "Confirm an order that was placed with autoConfirm=false")
    OrderResponse confirm(@PathVariable UUID id) {
        return OrderResponse.of(orders.confirm(actor.get(), id));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel an order that has not shipped")
    @ApiResponse(responseCode = "200", description = "Cancelled")
    @ApiResponse(responseCode = "202", description = "Waiting for the warehouse; the order may still ship")
    ResponseEntity<OrderResponse> cancel(@PathVariable UUID id, @Valid @RequestBody CancelRequest request) {
        Order order = orders.cancel(actor.get(), id, request.reason());
        HttpStatus status = order.status() == OrderStatus.CANCELLING ? HttpStatus.ACCEPTED : HttpStatus.OK;
        return ResponseEntity.status(status).body(OrderResponse.of(order));
    }
}
