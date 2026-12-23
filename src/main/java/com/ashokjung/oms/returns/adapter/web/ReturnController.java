package com.ashokjung.oms.returns.adapter.web;

import com.ashokjung.oms.platform.web.CurrentActor;
import com.ashokjung.oms.returns.application.RequestReturn;
import com.ashokjung.oms.returns.application.ReturnService;
import com.ashokjung.oms.returns.domain.ReturnLine;
import com.ashokjung.oms.returns.domain.ReturnRequest;
import com.ashokjung.oms.returns.domain.ReturnStatus;
import com.ashokjung.oms.shared.domain.Money;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Returns")
class ReturnController {

    record Item(@NotBlank String sku, @Min(1) @Max(999) int quantity) {
    }

    record CreateRequest(@NotEmpty @Size(max = 50) List<@Valid Item> items, @NotBlank @Size(max = 500) String reason) {
    }

    record ReturnResponse(UUID id, UUID orderId, ReturnStatus status, List<ReturnLine> items, String reason, Money refund,
                          Instant createdAt) {

        static ReturnResponse of(ReturnRequest r) {
            return new ReturnResponse(r.id(), r.orderId(), r.status(), r.lines(), r.reason(), r.refund(), r.createdAt());
        }
    }

    private final ReturnService returns;
    private final CurrentActor actor;

    ReturnController(ReturnService returns, CurrentActor actor) {
        this.returns = returns;
        this.actor = actor;
    }

    @PostMapping("/orders/{orderId}/return")
    @Operation(summary = "Request a return of delivered items within 30 days")
    ResponseEntity<ReturnResponse> request(@PathVariable UUID orderId,
                                           @RequestHeader("Idempotency-Key") String key,
                                           @Valid @RequestBody CreateRequest request) {
        List<ReturnLine> lines = request.items().stream().map(i -> new ReturnLine(i.sku(), i.quantity())).toList();
        ReturnRequest created = returns.request(actor.get(), new RequestReturn(orderId, lines, request.reason()), key);
        return ResponseEntity.created(java.net.URI.create("/api/v1/returns/" + created.id())).body(ReturnResponse.of(created));
    }

    @GetMapping("/returns/{id}")
    ReturnResponse get(@PathVariable UUID id) {
        return ReturnResponse.of(returns.get(actor.get(), id));
    }

    @PostMapping("/returns/{id}/approve")
    ReturnResponse approve(@PathVariable UUID id) {
        return ReturnResponse.of(returns.approve(actor.get(), id));
    }

    @PostMapping("/returns/{id}/reject")
    ReturnResponse reject(@PathVariable UUID id) {
        return ReturnResponse.of(returns.reject(actor.get(), id));
    }

    @PostMapping("/returns/{id}/receive")
    @Operation(summary = "The goods arrived: refunds the customer and restocks the items")
    ReturnResponse receive(@PathVariable UUID id) {
        return ReturnResponse.of(returns.receive(actor.get(), id));
    }
}
