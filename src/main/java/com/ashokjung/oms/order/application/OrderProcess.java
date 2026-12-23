package com.ashokjung.oms.order.application;

import com.ashokjung.oms.fulfilment.api.CancelFulfilment;
import com.ashokjung.oms.fulfilment.api.FulfilmentLine;
import com.ashokjung.oms.fulfilment.api.StartFulfilment;
import com.ashokjung.oms.inventory.api.CommitStock;
import com.ashokjung.oms.inventory.api.ReleaseStock;
import com.ashokjung.oms.inventory.api.ReserveStock;
import com.ashokjung.oms.inventory.api.StockLine;
import com.ashokjung.oms.order.domain.Order;
import com.ashokjung.oms.order.domain.OrderStatus;
import com.ashokjung.oms.payment.api.AuthorizePayment;
import com.ashokjung.oms.payment.api.CapturePayment;
import com.ashokjung.oms.payment.api.VoidPayment;
import com.ashokjung.oms.shared.messaging.MessagePublisher;
import java.time.Clock;

/**
 * The order saga. Each method makes one local change and sends the next command or the compensating commands.
 * One rule covers every race with cancellation: a success reply for a dead order is immediately undone.
 */
public class OrderProcess {

    private final MessagePublisher publisher;
    private final Clock clock;

    public OrderProcess(MessagePublisher publisher, Clock clock) {
        this.publisher = publisher;
        this.clock = clock;
    }

    void placed(Order order) {
        publisher.publish(new ReserveStock(order.id(),
                order.lines().stream().map(l -> new StockLine(l.sku(), l.quantity())).toList()));
    }

    void stockReserved(Order order) {
        if (order.status() == OrderStatus.PENDING) {
            order.stockReserved(clock.instant());
            publisher.publish(new AuthorizePayment(order.id(), order.amounts().total(), order.paymentToken()));
        } else if (order.status().dead()) {
            publisher.publish(new ReleaseStock(order.id()));
        }
    }

    void stockRejected(Order order, String sku) {
        if (order.status() == OrderStatus.PENDING) {
            order.reject("OUT_OF_STOCK: " + sku, clock.instant());
        }
    }

    void paymentAuthorized(Order order) {
        if (order.status() == OrderStatus.INVENTORY_RESERVED) {
            order.paymentAuthorized(clock.instant());
            if (order.autoConfirm()) {
                confirm(order);
            }
        } else if (order.status().dead()) {
            publisher.publish(new VoidPayment(order.id()));
        }
    }

    void paymentDeclined(Order order, String reason) {
        if (order.status() == OrderStatus.INVENTORY_RESERVED) {
            order.reject("PAYMENT_DECLINED: " + reason, clock.instant());
            publisher.publish(new ReleaseStock(order.id()));
        }
    }

    void confirm(Order order) {
        order.confirm(clock.instant());
        startFulfilment(order);
    }

    void fulfilmentStarted(Order order) {
        if (order.status() == OrderStatus.CONFIRMED) {
            order.fulfilmentStarted(clock.instant());
        }
    }

    /** Money is captured and stock reduced only now, when the goods have really left. */
    void dispatched(Order order) {
        order.shipped(clock.instant());
        publisher.publish(new CapturePayment(order.id()));
        publisher.publish(new CommitStock(order.id()));
    }

    void warehouseStopped(Order order, String reason) {
        if (!order.status().dead()) {
            order.close(reason, clock.instant());
            giveBack(order);
        }
    }

    void cancel(Order order, String reason) {
        switch (order.cancel(reason, clock.instant())) {
            case DONE -> giveBack(order);
            case WAITING_FOR_WAREHOUSE -> publisher.publish(new CancelFulfilment(order.id()));
            case ALREADY_REQUESTED -> { /* compensation is already on its way */ }
        }
    }

    /** Called for orders that made no progress for too long. */
    void recover(Order order) {
        switch (order.status()) {
            case PENDING, INVENTORY_RESERVED, PAYMENT_AUTHORIZED -> cancel(order, "TIMEOUT");
            case CONFIRMED -> {
                startFulfilment(order);
                order.touch(clock.instant());
            }
            case CANCELLING -> {
                publisher.publish(new CancelFulfilment(order.id()));
                order.touch(clock.instant());
            }
            default -> { /* it moved on since the search */ }
        }
    }

    private void startFulfilment(Order order) {
        publisher.publish(new StartFulfilment(order.id(),
                order.lines().stream().map(l -> new FulfilmentLine(l.sku(), l.quantity())).toList()));
    }

    /** Both commands are harmless when there is nothing to give back. */
    private void giveBack(Order order) {
        publisher.publish(new ReleaseStock(order.id()));
        publisher.publish(new VoidPayment(order.id()));
    }
}
