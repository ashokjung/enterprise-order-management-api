package com.ashokjung.oms.support;

import com.ashokjung.oms.cart.application.CartRepository;
import com.ashokjung.oms.cart.application.CartService;
import com.ashokjung.oms.cart.domain.Cart;
import com.ashokjung.oms.customer.api.CustomerView;
import com.ashokjung.oms.customer.application.CustomerRepository;
import com.ashokjung.oms.customer.application.CustomerService;
import com.ashokjung.oms.customer.domain.Customer;
import com.ashokjung.oms.fulfilment.application.FulfilmentMessageHandler;
import com.ashokjung.oms.fulfilment.application.FulfilmentRepository;
import com.ashokjung.oms.fulfilment.application.FulfilmentService;
import com.ashokjung.oms.fulfilment.domain.FulfilmentTask;
import com.ashokjung.oms.inventory.application.InventoryMessageHandler;
import com.ashokjung.oms.inventory.application.InventoryService;
import com.ashokjung.oms.inventory.application.StockRepository;
import com.ashokjung.oms.inventory.domain.Reservation;
import com.ashokjung.oms.inventory.domain.ReservationStatus;
import com.ashokjung.oms.inventory.domain.StockLevel;
import com.ashokjung.oms.order.application.OrderFilter;
import com.ashokjung.oms.order.application.OrderMessageHandler;
import com.ashokjung.oms.order.application.OrderProcess;
import com.ashokjung.oms.order.application.OrderRepository;
import com.ashokjung.oms.order.application.OrderService;
import com.ashokjung.oms.order.application.OrderSummary;
import com.ashokjung.oms.order.application.OrderTimeouts;
import com.ashokjung.oms.order.domain.Order;
import com.ashokjung.oms.order.domain.OrderStatus;
import com.ashokjung.oms.payment.application.PaymentRepository;
import com.ashokjung.oms.payment.application.PaymentService;
import com.ashokjung.oms.payment.domain.Payment;
import com.ashokjung.oms.platform.messaging.MessageCatalog;
import com.ashokjung.oms.pricing.application.PriceRepository;
import com.ashokjung.oms.pricing.application.PricingService;
import com.ashokjung.oms.pricing.domain.Discount;
import com.ashokjung.oms.product.api.ProductView;
import com.ashokjung.oms.product.application.ProductRepository;
import com.ashokjung.oms.product.application.ProductService;
import com.ashokjung.oms.product.domain.Product;
import com.ashokjung.oms.returns.application.ReturnMessageHandler;
import com.ashokjung.oms.returns.application.ReturnRepository;
import com.ashokjung.oms.returns.application.ReturnService;
import com.ashokjung.oms.returns.domain.ReturnRequest;
import com.ashokjung.oms.shared.application.Actor;
import com.ashokjung.oms.shared.application.IdempotencyStore;
import com.ashokjung.oms.shared.application.PageQuery;
import com.ashokjung.oms.shared.application.PageResult;
import com.ashokjung.oms.shared.application.Role;
import com.ashokjung.oms.shared.domain.BusinessRuleException;
import com.ashokjung.oms.shared.domain.Money;
import com.ashokjung.oms.shared.messaging.CorrelationContext;
import com.ashokjung.oms.shared.messaging.Envelope;
import com.ashokjung.oms.shared.messaging.Inbox;
import com.ashokjung.oms.shared.messaging.IntegrationMessage;
import com.ashokjung.oms.shared.messaging.MessageHandler;
import com.ashokjung.oms.shared.messaging.MessagePublisher;
import com.ashokjung.oms.shipment.application.ShipmentMessageHandler;
import com.ashokjung.oms.shipment.application.ShipmentRepository;
import com.ashokjung.oms.shipment.application.ShipmentService;
import com.ashokjung.oms.shipment.domain.Shipment;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The complete application without Spring, database or broker: real services and handlers on in-memory adapters. Messages wait
 * in {@link #queue} until a test delivers them, which makes every interleaving reproducible.
 */
public final class OmsWorld {

    public static final Actor ADMIN = new Actor("admin", Set.of(Role.ADMIN));
    public static final Actor ALICE = new Actor("alice", Set.of(Role.CUSTOMER));
    public static final Actor BOB = new Actor("bob", Set.of(Role.CUSTOMER));

    public record Delivery(String consumer, Envelope envelope) {
    }

    public final MutableClock clock = new MutableClock();
    public final InMemoryTransactions tx = new InMemoryTransactions();
    public final FakeGateway gateway = new FakeGateway(tx);

    private final Map<UUID, Customer> customerRows = tx.table();
    private final Map<String, Product> productRows = tx.table();
    private final Map<String, Money> priceRows = tx.table();
    private final Map<String, Discount> discountRows = tx.table();
    private final Map<UUID, Map<String, Integer>> cartRows = tx.table();
    private final Map<UUID, Order> orderRows = tx.table();
    private final Map<String, StockLevel> stockRows = tx.table();
    private final Map<String, Reservation> reservationRows = tx.table();
    private final Map<UUID, Payment> paymentRows = tx.table();
    private final Map<UUID, FulfilmentTask> fulfilmentRows = tx.table();
    private final Map<UUID, Shipment> shipmentRows = tx.table();
    private final Map<UUID, ReturnRequest> returnRows = tx.table();
    private final Map<String, Object[]> idempotencyRows = tx.table();
    private final Map<String, Boolean> inboxRows = tx.table();
    private final Map<UUID, Envelope> outbox = tx.table();
    public final List<Delivery> queue = new ArrayList<>();
    public final List<IntegrationMessage> sent = new ArrayList<>();

    public final Inbox inbox = new Inbox() {
        @Override
        public boolean claim(String consumer, UUID messageId) {
            return inboxRows.putIfAbsent(consumer + messageId, true) == null;
        }

        @Override
        public boolean alreadyProcessed(String consumer, UUID messageId) {
            return inboxRows.containsKey(consumer + messageId);
        }
    };

    public final MessagePublisher publisher = message -> {
        if (!tx.active()) {
            throw new AssertionError("Published outside a transaction");
        }
        Envelope envelope = MessageCatalog.wrap(message, clock.instant());
        outbox.put(envelope.messageId(), envelope);
    };

    private final IdempotencyStore idempotency = (scope, key, hash, newId) -> {
        Object[] existing = idempotencyRows.putIfAbsent(scope + "/" + key, new Object[] {hash, newId});
        if (existing != null && !existing[0].equals(hash)) {
            throw new BusinessRuleException("idempotency-key-reused", "reused");
        }
        return existing == null ? newId : (UUID) existing[1];
    };

    public final CustomerService customers = new CustomerService(new Customers(), tx);
    public final ProductService products = new ProductService(new Products(), tx);
    public final PricingService pricing = new PricingService(new Prices(), products, tx, clock);
    public final CartService carts = new CartService(new Carts(), customers, products, pricing, tx);
    public final InventoryService inventory = new InventoryService(new Stock(), publisher, tx);
    public final PaymentService payments = new PaymentService(new Payments(), gateway, publisher, inbox, tx);
    public final FulfilmentService fulfilment = new FulfilmentService(new Fulfilments(), publisher, tx);
    private final Orders orderRepository = new Orders();
    private final OrderProcess process = new OrderProcess(publisher, clock);
    public final OrderService orders = new OrderService(orderRepository, customers, pricing, carts, process, idempotency, tx, clock);
    public final ShipmentService shipments = new ShipmentService(new Shipments(), orders, publisher, tx, clock);
    public final ReturnService returns = new ReturnService(new Returns(), orders, publisher, idempotency, tx, clock);
    public final OrderTimeouts timeouts =
            new OrderTimeouts(orderRepository, process, tx, clock, Duration.ofMinutes(15), Duration.ofMinutes(30));

    private final Map<String, MessageHandler> handlers = Stream.of(
            new OrderMessageHandler(orderRepository, process, tx, inbox, clock),
            new InventoryMessageHandler(inventory, tx, inbox),
            payments,
            new FulfilmentMessageHandler(fulfilment, tx, inbox),
            new ShipmentMessageHandler(shipments, tx, inbox),
            new ReturnMessageHandler(returns, tx, inbox)).collect(Collectors.toMap(MessageHandler::consumer, h -> h));

    /** A world with both customers registered. */
    public OmsWorld() {
        customers.register(ALICE, "Alice", "alice@example.com");
        customers.register(BOB, "Bob", "bob@example.com");
    }

    public void sell(String sku, String price, int stock) {
        products.create(ADMIN, sku, "Product " + sku, "");
        pricing.setPrice(ADMIN, sku, Money.of(price, "EUR"));
        if (stock > 0) {
            inventory.adjust(ADMIN, sku, stock);
        }
    }

    public OrderBuilder order() {
        return new OrderBuilder(this);
    }

    /** What the outbox relay does: every committed message goes to each of its consumers. */
    public void relay() {
        outbox.values().forEach(envelope -> {
            sent.add(envelope.payload());
            MessageCatalog.of(envelope.payload()).consumers().stream().sorted()
                    .forEach(consumer -> queue.add(new Delivery(consumer, envelope)));
        });
        outbox.clear();
    }

    public void handle(Delivery delivery) {
        Envelope envelope = delivery.envelope();
        CorrelationContext.runWith(envelope.correlationId(), envelope.messageId().toString(),
                () -> handlers.get(delivery.consumer()).handle(envelope));
    }

    /** Delivers in order until nothing is left. */
    public void settle() {
        relay();
        while (!queue.isEmpty()) {
            handle(queue.removeFirst());
            relay();
        }
    }

    public Order read(Order order) {
        return orders.get(ADMIN, order.id());
    }

    public OrderStatus statusOf(Order order) {
        return read(order).status();
    }

    public StockLevel stock(String sku) {
        return stockRows.get(sku);
    }

    public Collection<Payment> allPayments() {
        return paymentRows.values();
    }

    public Collection<Reservation> allReservations() {
        return reservationRows.values();
    }

    private static void requireVersion(long expected, long actual) {
        if (expected != actual) {
            throw new IllegalStateException("Concurrent change");
        }
    }

    private final class Customers implements CustomerRepository {
        @Override
        public Optional<Customer> findById(UUID id) {
            return Optional.ofNullable(customerRows.get(id)).map(this::copy);
        }

        @Override
        public Optional<Customer> findBySubject(String subject) {
            return customerRows.values().stream().filter(c -> c.subject().equals(subject)).findFirst().map(this::copy);
        }

        @Override
        public void save(Customer customer) {
            customerRows.put(customer.id(), copy(customer));
        }

        private Customer copy(Customer c) {
            CustomerView v = c.view();
            return new Customer(v.id(), v.subject(), v.name(), v.email(), v.active());
        }
    }

    private final class Products implements ProductRepository {
        @Override
        public Optional<Product> findBySku(String sku) {
            return Optional.ofNullable(productRows.get(sku)).map(this::copy);
        }

        @Override
        public List<Product> findAllBySku(Set<String> skus) {
            return skus.stream().map(this::findBySku).flatMap(Optional::stream).toList();
        }

        @Override
        public PageResult<Product> findActive(PageQuery query) {
            List<Product> active = productRows.values().stream().filter(p -> p.view().active()).toList();
            return new PageResult<>(active.stream().skip(query.offset()).limit(query.size()).toList(), query.page(), query.size(), active.size());
        }

        @Override
        public void save(Product product) {
            productRows.put(product.view().sku(), copy(product));
        }

        private Product copy(Product p) {
            ProductView v = p.view();
            return new Product(v.sku(), v.name(), v.description(), v.active());
        }
    }

    private final class Prices implements PriceRepository {
        @Override
        public Map<String, Money> findPrices(String currency, Set<String> skus) {
            return skus.stream().filter(s -> priceRows.containsKey(s + currency)).collect(Collectors.toMap(s -> s, s -> priceRows.get(s + currency)));
        }

        @Override
        public void savePrice(String sku, Money price) {
            priceRows.put(sku + price.currency(), price);
        }

        @Override
        public Optional<Discount> findDiscount(String code) {
            return Optional.ofNullable(discountRows.get(code));
        }

        @Override
        public void saveDiscount(Discount discount) {
            discountRows.put(discount.code(), discount);
        }
    }

    private final class Carts implements CartRepository {
        @Override
        public Optional<Cart> find(UUID customerId) {
            return Optional.ofNullable(cartRows.get(customerId)).map(items -> new Cart(customerId, items));
        }

        @Override
        public void save(Cart cart) {
            cartRows.put(cart.customerId(), Map.copyOf(cart.items()));
        }
    }

    private final class Orders implements OrderRepository {
        @Override
        public Optional<Order> findById(UUID id) {
            return Optional.ofNullable(orderRows.get(id)).map(o -> copy(o, o.version()));
        }

        @Override
        public void add(Order order) {
            orderRows.put(order.id(), copy(order, 0));
        }

        @Override
        public void update(Order order) {
            requireVersion(order.version(), orderRows.get(order.id()).version());
            orderRows.put(order.id(), copy(order, order.version() + 1));
        }

        @Override
        public PageResult<OrderSummary> search(OrderFilter f, PageQuery page) {
            List<OrderSummary> all = orderRows.values().stream()
                    .filter(o -> f.customerId() == null || f.customerId().equals(o.customerId()))
                    .filter(o -> f.status() == null || f.status() == o.status())
                    .map(o -> new OrderSummary(o.id(), o.customerId(), o.status(), o.amounts().total(), o.createdAt())).toList();
            return new PageResult<>(all.stream().skip(page.offset()).limit(page.size()).toList(), page.page(), page.size(), all.size());
        }

        @Override
        public List<UUID> findStale(Set<OrderStatus> statuses, Instant before, int limit) {
            return orderRows.values().stream().filter(o -> statuses.contains(o.status()) && o.updatedAt().isBefore(before))
                    .map(Order::id).limit(limit).toList();
        }

        private Order copy(Order o, long version) {
            return new Order(o.id(), o.customerId(), o.lines(), o.amounts(), o.paymentToken(), o.autoConfirm(), o.status(), o.closeReason(),
                    o.createdAt(), o.updatedAt(), o.deliveredAt(), version);
        }
    }

    private final class Stock implements StockRepository {
        @Override
        public Optional<StockLevel> find(String sku) {
            return Optional.ofNullable(stockRows.get(sku));
        }

        @Override
        public boolean tryReserve(String sku, int quantity) {
            StockLevel s = stockRows.get(sku);
            if (s == null || s.available() < quantity) {
                return false;
            }
            stockRows.put(sku, new StockLevel(sku, s.onHand(), s.reserved() + quantity));
            return true;
        }

        @Override
        public void unreserve(String sku, int quantity) {
            StockLevel s = stockRows.get(sku);
            stockRows.put(sku, new StockLevel(sku, s.onHand(), s.reserved() - quantity));
        }

        @Override
        public void commitReserved(String sku, int quantity) {
            StockLevel s = stockRows.get(sku);
            stockRows.put(sku, new StockLevel(sku, s.onHand() - quantity, s.reserved() - quantity));
        }

        @Override
        public boolean adjust(String sku, int delta) {
            StockLevel s = stockRows.getOrDefault(sku, new StockLevel(sku, 0, 0));
            if (s.onHand() + delta < s.reserved()) {
                return false;
            }
            stockRows.put(sku, new StockLevel(sku, s.onHand() + delta, s.reserved()));
            return true;
        }

        @Override
        public void addReservation(Reservation r) {
            reservationRows.put(r.orderId() + r.sku(), r);
        }

        @Override
        public List<Reservation> lockReservations(UUID orderId) {
            return reservationRows.values().stream().filter(r -> r.orderId().equals(orderId)).toList();
        }

        @Override
        public void markReservations(UUID orderId, ReservationStatus status) {
            lockReservations(orderId).stream().filter(r -> r.status() == ReservationStatus.RESERVED)
                    .forEach(r -> addReservation(new Reservation(orderId, r.sku(), r.quantity(), status)));
        }
    }

    private final class Payments implements PaymentRepository {
        @Override
        public Optional<Payment> findByOrder(UUID orderId) {
            return Optional.ofNullable(paymentRows.get(orderId)).map(p -> copy(p, p.version()));
        }

        @Override
        public void add(Payment payment) {
            paymentRows.put(payment.orderId(), copy(payment, 0));
        }

        @Override
        public void update(Payment payment) {
            requireVersion(payment.version(), paymentRows.get(payment.orderId()).version());
            paymentRows.put(payment.orderId(), copy(payment, payment.version() + 1));
        }

        private Payment copy(Payment p, long version) {
            return new Payment(p.id(), p.orderId(), p.amount(), p.status(), p.providerReference(), p.declineReason(), p.refunds(), version);
        }
    }

    private final class Fulfilments implements FulfilmentRepository {
        @Override
        public Optional<FulfilmentTask> find(UUID orderId) {
            return Optional.ofNullable(fulfilmentRows.get(orderId)).map(t -> copy(t, t.version()));
        }

        @Override
        public void add(FulfilmentTask task) {
            fulfilmentRows.put(task.orderId(), copy(task, 0));
        }

        @Override
        public void update(FulfilmentTask task) {
            requireVersion(task.version(), fulfilmentRows.get(task.orderId()).version());
            fulfilmentRows.put(task.orderId(), copy(task, task.version() + 1));
        }

        private FulfilmentTask copy(FulfilmentTask t, long version) {
            return new FulfilmentTask(t.orderId(), t.lines(), t.status(), version);
        }
    }

    private final class Shipments implements ShipmentRepository {
        @Override
        public Optional<Shipment> find(UUID orderId) {
            return Optional.ofNullable(shipmentRows.get(orderId)).map(s -> copy(s, s.version()));
        }

        @Override
        public void add(Shipment shipment) {
            shipmentRows.put(shipment.orderId(), copy(shipment, 0));
        }

        @Override
        public void update(Shipment shipment) {
            shipmentRows.put(shipment.orderId(), copy(shipment, shipment.version() + 1));
        }

        private Shipment copy(Shipment s, long version) {
            return new Shipment(s.orderId(), s.carrier(), s.trackingNumber(), s.events(), version);
        }
    }

    private final class Returns implements ReturnRepository {
        @Override
        public void lockOrder(UUID orderId) {
            // one thread, nothing to lock
        }

        @Override
        public Optional<ReturnRequest> findById(UUID id) {
            return Optional.ofNullable(returnRows.get(id)).map(r -> copy(r, r.version()));
        }

        @Override
        public List<ReturnRequest> findByOrder(UUID orderId) {
            return returnRows.values().stream().filter(r -> r.orderId().equals(orderId)).map(r -> copy(r, r.version())).toList();
        }

        @Override
        public void add(ReturnRequest request) {
            returnRows.put(request.id(), copy(request, 0));
        }

        @Override
        public void update(ReturnRequest request) {
            returnRows.put(request.id(), copy(request, request.version() + 1));
        }

        private ReturnRequest copy(ReturnRequest r, long version) {
            return new ReturnRequest(r.id(), r.orderId(), r.lines(), r.reason(), r.refund(), r.status(), r.createdAt(), version);
        }
    }
}
