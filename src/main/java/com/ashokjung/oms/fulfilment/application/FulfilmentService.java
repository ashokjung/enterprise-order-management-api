package com.ashokjung.oms.fulfilment.application;

import com.ashokjung.oms.fulfilment.api.FulfilmentCancelled;
import com.ashokjung.oms.fulfilment.api.FulfilmentDispatched;
import com.ashokjung.oms.fulfilment.api.FulfilmentFailed;
import com.ashokjung.oms.fulfilment.api.FulfilmentStarted;
import com.ashokjung.oms.fulfilment.api.StartFulfilment;
import com.ashokjung.oms.fulfilment.domain.FulfilmentStatus;
import com.ashokjung.oms.fulfilment.domain.FulfilmentTask;
import com.ashokjung.oms.shared.application.Actor;
import com.ashokjung.oms.shared.application.Role;
import com.ashokjung.oms.shared.application.TransactionRunner;
import com.ashokjung.oms.shared.domain.NotFoundException;
import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import com.ashokjung.oms.shared.messaging.MessagePublisher;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

public class FulfilmentService {

    private final FulfilmentRepository tasks;
    private final MessagePublisher publisher;
    private final TransactionRunner transactions;

    public FulfilmentService(FulfilmentRepository tasks, MessagePublisher publisher, TransactionRunner transactions) {
        this.tasks = tasks;
        this.publisher = publisher;
        this.transactions = transactions;
    }

    public FulfilmentTask get(Actor actor, UUID orderId) {
        requireWarehouse(actor);
        return transactions.call(() -> load(orderId));
    }

    public FulfilmentTask pick(Actor actor, UUID orderId) {
        return change(actor, orderId, task -> {
            task.startPicking();
            return new FulfilmentStarted(orderId);
        });
    }

    public FulfilmentTask dispatch(Actor actor, UUID orderId, String carrier, String trackingNumber) {
        return change(actor, orderId, task -> {
            task.dispatch();
            return new FulfilmentDispatched(orderId, carrier, trackingNumber);
        });
    }

    public FulfilmentTask fail(Actor actor, UUID orderId, String reason) {
        return change(actor, orderId, task -> {
            task.fail();
            return new FulfilmentFailed(orderId, reason);
        });
    }

    public void start(StartFulfilment command) {
        transactions.run(() -> {
            if (tasks.find(command.orderId()).isEmpty()) {
                tasks.add(new FulfilmentTask(command.orderId(), command.lines(), FulfilmentStatus.QUEUED, 0));
            }
        });
    }

    /**
     * When the task was already dispatched nothing is sent: the dispatch event moves the order to SHIPPED.
     * When the start command has not arrived yet, a cancelled record is stored so that it has no effect later.
     */
    public void cancel(UUID orderId) {
        transactions.run(() -> {
            Optional<FulfilmentTask> found = tasks.find(orderId);
            if (found.isEmpty()) {
                tasks.add(new FulfilmentTask(orderId, List.of(), FulfilmentStatus.CANCELLED, 0));
            } else if (found.get().status().open()) {
                found.get().cancel();
                tasks.update(found.get());
            } else if (found.get().status() != FulfilmentStatus.CANCELLED) {
                return;
            }
            publisher.publish(new FulfilmentCancelled(orderId));
        });
    }

    private FulfilmentTask change(Actor actor, UUID orderId, Function<FulfilmentTask, IntegrationMessage> change) {
        requireWarehouse(actor);
        return transactions.call(() -> {
            FulfilmentTask task = load(orderId);
            IntegrationMessage event = change.apply(task);
            tasks.update(task);
            publisher.publish(event);
            return task;
        });
    }

    private static void requireWarehouse(Actor actor) {
        actor.requireAny(Role.INVENTORY_MANAGER, Role.ORDER_MANAGER, Role.ADMIN);
    }

    private FulfilmentTask load(UUID orderId) {
        return tasks.find(orderId).orElseThrow(() -> new NotFoundException("Fulfilment for order", orderId));
    }
}
