package com.ashokjung.oms.fulfilment.adapter.web;

import com.ashokjung.oms.fulfilment.api.FulfilmentLine;
import com.ashokjung.oms.fulfilment.application.FulfilmentService;
import com.ashokjung.oms.fulfilment.domain.FulfilmentStatus;
import com.ashokjung.oms.fulfilment.domain.FulfilmentTask;
import com.ashokjung.oms.platform.web.CurrentActor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/fulfilments/{orderId}")
@Tag(name = "Fulfilment", description = "Warehouse work")
class FulfilmentController {

    record DispatchRequest(@NotBlank @Size(max = 80) String carrier, @NotBlank @Size(max = 120) String trackingNumber) {
    }

    record FailRequest(@NotBlank @Size(max = 200) String reason) {
    }

    record FulfilmentResponse(UUID orderId, FulfilmentStatus status, List<FulfilmentLine> lines) {

        static FulfilmentResponse of(FulfilmentTask t) {
            return new FulfilmentResponse(t.orderId(), t.status(), t.lines());
        }
    }

    private final FulfilmentService fulfilment;
    private final CurrentActor actor;

    FulfilmentController(FulfilmentService fulfilment, CurrentActor actor) {
        this.fulfilment = fulfilment;
        this.actor = actor;
    }

    @GetMapping
    FulfilmentResponse get(@PathVariable UUID orderId) {
        return FulfilmentResponse.of(fulfilment.get(actor.get(), orderId));
    }

    @PostMapping("/pick")
    FulfilmentResponse pick(@PathVariable UUID orderId) {
        return FulfilmentResponse.of(fulfilment.pick(actor.get(), orderId));
    }

    @PostMapping("/dispatch")
    FulfilmentResponse dispatch(@PathVariable UUID orderId, @Valid @RequestBody DispatchRequest request) {
        return FulfilmentResponse.of(fulfilment.dispatch(actor.get(), orderId, request.carrier(), request.trackingNumber()));
    }

    @PostMapping("/fail")
    @Operation(summary = "The order cannot be fulfilled: it is cancelled, stock is released and the payment is voided")
    FulfilmentResponse fail(@PathVariable UUID orderId, @Valid @RequestBody FailRequest request) {
        return FulfilmentResponse.of(fulfilment.fail(actor.get(), orderId, request.reason()));
    }
}
