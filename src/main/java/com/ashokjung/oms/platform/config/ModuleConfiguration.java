package com.ashokjung.oms.platform.config;

import com.ashokjung.oms.cart.api.CartAccess;
import com.ashokjung.oms.cart.application.CartRepository;
import com.ashokjung.oms.cart.application.CartService;
import com.ashokjung.oms.customer.api.CustomerDirectory;
import com.ashokjung.oms.customer.application.CustomerRepository;
import com.ashokjung.oms.customer.application.CustomerService;
import com.ashokjung.oms.fulfilment.application.FulfilmentMessageHandler;
import com.ashokjung.oms.fulfilment.application.FulfilmentRepository;
import com.ashokjung.oms.fulfilment.application.FulfilmentService;
import com.ashokjung.oms.inventory.application.InventoryMessageHandler;
import com.ashokjung.oms.inventory.application.InventoryService;
import com.ashokjung.oms.inventory.application.StockRepository;
import com.ashokjung.oms.order.api.OrderLookup;
import com.ashokjung.oms.order.application.OrderMessageHandler;
import com.ashokjung.oms.order.application.OrderProcess;
import com.ashokjung.oms.order.application.OrderRepository;
import com.ashokjung.oms.order.application.OrderService;
import com.ashokjung.oms.order.application.OrderTimeouts;
import com.ashokjung.oms.payment.application.PaymentGateway;
import com.ashokjung.oms.payment.application.PaymentRepository;
import com.ashokjung.oms.payment.application.PaymentService;
import com.ashokjung.oms.pricing.api.PriceQuoter;
import com.ashokjung.oms.pricing.application.PriceRepository;
import com.ashokjung.oms.pricing.application.PricingService;
import com.ashokjung.oms.product.api.ProductCatalog;
import com.ashokjung.oms.product.application.ProductRepository;
import com.ashokjung.oms.product.application.ProductService;
import com.ashokjung.oms.returns.application.ReturnMessageHandler;
import com.ashokjung.oms.returns.application.ReturnRepository;
import com.ashokjung.oms.returns.application.ReturnService;
import com.ashokjung.oms.shared.application.IdempotencyStore;
import com.ashokjung.oms.shared.application.TransactionRunner;
import com.ashokjung.oms.shared.messaging.Inbox;
import com.ashokjung.oms.shared.messaging.MessagePublisher;
import com.ashokjung.oms.shipment.application.ShipmentMessageHandler;
import com.ashokjung.oms.shipment.application.ShipmentRepository;
import com.ashokjung.oms.shipment.application.ShipmentService;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Composition root: the only place where modules are wired together. Domain and application classes stay free of Spring. */
@Configuration
@EnableScheduling
public class ModuleConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    CustomerService customerService(CustomerRepository customers, TransactionRunner tx) {
        return new CustomerService(customers, tx);
    }

    @Bean
    ProductService productService(ProductRepository products, TransactionRunner tx) {
        return new ProductService(products, tx);
    }

    @Bean
    PricingService pricingService(PriceRepository prices, ProductCatalog catalog, TransactionRunner tx, Clock clock) {
        return new PricingService(prices, catalog, tx, clock);
    }

    @Bean
    CartService cartService(CartRepository carts, CustomerDirectory customers, ProductCatalog catalog, PriceQuoter quoter,
                            TransactionRunner tx) {
        return new CartService(carts, customers, catalog, quoter, tx);
    }

    @Bean
    InventoryService inventoryService(StockRepository stock, MessagePublisher publisher, TransactionRunner tx) {
        return new InventoryService(stock, publisher, tx);
    }

    @Bean
    InventoryMessageHandler inventoryMessageHandler(InventoryService inventory, TransactionRunner tx, Inbox inbox) {
        return new InventoryMessageHandler(inventory, tx, inbox);
    }

    @Bean
    PaymentService paymentService(PaymentRepository payments, PaymentGateway gateway, MessagePublisher publisher, Inbox inbox,
                                  TransactionRunner tx) {
        return new PaymentService(payments, gateway, publisher, inbox, tx);
    }

    @Bean
    FulfilmentService fulfilmentService(FulfilmentRepository tasks, MessagePublisher publisher, TransactionRunner tx) {
        return new FulfilmentService(tasks, publisher, tx);
    }

    @Bean
    FulfilmentMessageHandler fulfilmentMessageHandler(FulfilmentService fulfilment, TransactionRunner tx, Inbox inbox) {
        return new FulfilmentMessageHandler(fulfilment, tx, inbox);
    }

    @Bean
    ShipmentService shipmentService(ShipmentRepository shipments, OrderLookup orders, MessagePublisher publisher,
                                    TransactionRunner tx, Clock clock) {
        return new ShipmentService(shipments, orders, publisher, tx, clock);
    }

    @Bean
    ShipmentMessageHandler shipmentMessageHandler(ShipmentService shipments, TransactionRunner tx, Inbox inbox) {
        return new ShipmentMessageHandler(shipments, tx, inbox);
    }

    @Bean
    OrderProcess orderProcess(MessagePublisher publisher, Clock clock) {
        return new OrderProcess(publisher, clock);
    }

    @Bean
    OrderService orderService(OrderRepository orders, CustomerDirectory customers, PriceQuoter quoter, CartAccess carts,
                              OrderProcess process, IdempotencyStore idempotency, TransactionRunner tx, Clock clock) {
        return new OrderService(orders, customers, quoter, carts, process, idempotency, tx, clock);
    }

    @Bean
    OrderMessageHandler orderMessageHandler(OrderRepository orders, OrderProcess process, TransactionRunner tx, Inbox inbox,
                                            Clock clock) {
        return new OrderMessageHandler(orders, process, tx, inbox, clock);
    }

    @Bean
    OrderTimeouts orderTimeouts(OrderRepository orders, OrderProcess process, TransactionRunner tx, Clock clock,
                                OmsProperties properties) {
        return new OrderTimeouts(orders, process, tx, clock, properties.workflowTimeout(), properties.confirmationTimeout());
    }

    @Bean
    ReturnService returnService(ReturnRepository returns, OrderLookup orders, MessagePublisher publisher,
                                IdempotencyStore idempotency, TransactionRunner tx, Clock clock) {
        return new ReturnService(returns, orders, publisher, idempotency, tx, clock);
    }

    @Bean
    ReturnMessageHandler returnMessageHandler(ReturnService returns, TransactionRunner tx, Inbox inbox) {
        return new ReturnMessageHandler(returns, tx, inbox);
    }
}
