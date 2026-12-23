package com.ashokjung.oms.inventory.application;

import com.ashokjung.oms.inventory.api.CommitStock;
import com.ashokjung.oms.inventory.api.ReleaseStock;
import com.ashokjung.oms.inventory.api.ReserveStock;
import com.ashokjung.oms.inventory.api.RestockItems;
import com.ashokjung.oms.shared.application.TransactionRunner;
import com.ashokjung.oms.shared.messaging.Inbox;
import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import com.ashokjung.oms.shared.messaging.TransactionalMessageHandler;

public class InventoryMessageHandler extends TransactionalMessageHandler {

    private final InventoryService inventory;

    public InventoryMessageHandler(InventoryService inventory, TransactionRunner transactions, Inbox inbox) {
        super(transactions, inbox);
        this.inventory = inventory;
    }

    @Override
    public String consumer() {
        return "inventory";
    }

    @Override
    protected void on(IntegrationMessage message) {
        switch (message) {
            case ReserveStock command -> inventory.reserve(command);
            case ReleaseStock command -> inventory.release(command.orderId());
            case CommitStock command -> inventory.commit(command.orderId());
            case RestockItems command -> inventory.restock(command);
            default -> unsupported(message);
        }
    }
}
