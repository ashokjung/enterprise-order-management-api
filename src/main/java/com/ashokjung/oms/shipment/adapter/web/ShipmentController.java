package com.ashokjung.oms.shipment.adapter.web;

import com.ashokjung.oms.platform.web.CurrentActor;
import com.ashokjung.oms.shipment.application.ShipmentService;
import com.ashokjung.oms.shipment.domain.Shipment;
import com.ashokjung.oms.shipment.domain.TrackingEvent;
import com.ashokjung.oms.shipment.domain.TrackingStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
@RequestMapping("/api/v1")
@Tag(name = "Shipments")
class ShipmentController {

    record TrackRequest(@NotNull TrackingStatus status, @NotBlank @Size(max = 200) String location) {
    }

    record TrackingResponse(UUID orderId, String carrier, String trackingNumber, TrackingStatus status, List<TrackingEvent> events) {

        static TrackingResponse of(Shipment s) {
            return new TrackingResponse(s.orderId(), s.carrier(), s.trackingNumber(), s.status(), s.events());
        }
    }

    private final ShipmentService shipments;
    private final CurrentActor actor;

    ShipmentController(ShipmentService shipments, CurrentActor actor) {
        this.shipments = shipments;
        this.actor = actor;
    }

    @GetMapping("/orders/{orderId}/tracking")
    TrackingResponse tracking(@PathVariable UUID orderId) {
        return TrackingResponse.of(shipments.tracking(actor.get(), orderId));
    }

    @PostMapping("/shipments/{orderId}/events")
    @Operation(summary = "Record a carrier update; DELIVERED completes the order")
    TrackingResponse track(@PathVariable UUID orderId, @Valid @RequestBody TrackRequest request) {
        return TrackingResponse.of(shipments.track(actor.get(), orderId, request.status(), request.location()));
    }
}
