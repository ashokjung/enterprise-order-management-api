-- No foreign keys cross a module boundary: a module may later move to its own database.
-- Rules that must hold under concurrency are enforced here as well as in Java.

create table customer (
    id         uuid primary key,
    subject    varchar(255) not null unique,
    name       varchar(200) not null,
    email      varchar(320) not null,
    active     boolean      not null,
    version    bigint       not null,
    created_at timestamptz  not null default now(),
    updated_at timestamptz  not null default now()
);

create table product (
    sku         varchar(40) primary key,
    name        varchar(200)  not null,
    description varchar(2000) not null,
    active      boolean       not null,
    version     bigint        not null,
    created_at  timestamptz   not null default now(),
    updated_at  timestamptz   not null default now()
);
create index product_active_name_idx on product (name, sku) where active;

create table price (
    sku        varchar(40)    not null,
    currency   varchar(3)     not null,
    amount     numeric(19, 4) not null check (amount > 0),
    created_at timestamptz    not null default now(),
    updated_at timestamptz    not null default now(),
    primary key (sku, currency)
);

create table discount (
    code             varchar(40) primary key,
    percentage       numeric(5, 2)  not null check (percentage > 0 and percentage <= 100),
    minimum_subtotal numeric(19, 4) not null check (minimum_subtotal >= 0),
    currency         varchar(3)     not null,
    valid_from       timestamptz    not null,
    valid_until      timestamptz    not null,
    created_at       timestamptz    not null default now(),
    check (valid_from < valid_until)
);

create table cart (
    customer_id uuid primary key,
    version     bigint      not null,
    created_at  timestamptz not null default now(),
    updated_at  timestamptz not null default now()
);

create table cart_item (
    customer_id uuid        not null references cart on delete cascade,
    sku         varchar(40) not null,
    quantity    integer     not null check (quantity > 0),
    primary key (customer_id, sku)
);

create table customer_order (
    id            uuid primary key,
    customer_id   uuid           not null,
    status        varchar(30)    not null check (status in ('PENDING', 'INVENTORY_RESERVED', 'PAYMENT_AUTHORIZED', 'CONFIRMED',
                      'FULFILLING', 'SHIPPED', 'DELIVERED', 'CANCELLING', 'CANCELLED', 'REJECTED')),
    currency      varchar(3)     not null,
    subtotal      numeric(19, 4) not null,
    discount      numeric(19, 4) not null check (discount >= 0),
    total         numeric(19, 4) not null check (total > 0),
    discount_code varchar(40),
    payment_token varchar(120)   not null,
    auto_confirm  boolean        not null,
    close_reason  varchar(500),
    created_at    timestamptz    not null,
    updated_at    timestamptz    not null,
    delivered_at  timestamptz,
    version       bigint         not null,
    check (total = subtotal - discount)
);
create index customer_order_customer_idx on customer_order (customer_id, created_at desc);
create index customer_order_created_idx on customer_order (created_at desc);
-- Only the few orders that are still in progress are in this index, so the timeout search stays fast forever.
create index customer_order_open_idx on customer_order (updated_at)
    where status in ('PENDING', 'INVENTORY_RESERVED', 'PAYMENT_AUTHORIZED', 'CONFIRMED', 'CANCELLING');

create table order_line (
    order_id   uuid           not null references customer_order on delete cascade,
    line_no    integer        not null,
    sku        varchar(40)    not null,
    name       varchar(200)   not null,
    quantity   integer        not null check (quantity > 0),
    unit_price numeric(19, 4) not null check (unit_price > 0),
    primary key (order_id, line_no),
    unique (order_id, sku)
);

create table stock_item (
    sku        varchar(40) primary key,
    on_hand    integer     not null check (on_hand >= 0),
    reserved   integer     not null check (reserved >= 0),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    -- The last line of defence against overselling, whatever the application does.
    constraint stock_never_oversold check (reserved <= on_hand)
);

create table stock_reservation (
    order_id   uuid        not null,
    sku        varchar(40) not null references stock_item,
    quantity   integer     not null check (quantity > 0),
    status     varchar(20) not null check (status in ('RESERVED', 'RELEASED', 'COMMITTED')),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    primary key (order_id, sku)
);

create table payment (
    id                 uuid primary key,
    order_id           uuid           not null unique,
    amount             numeric(19, 4) not null check (amount > 0),
    currency           varchar(3)     not null,
    status             varchar(20)    not null check (status in ('PENDING', 'AUTHORIZED', 'DECLINED', 'CAPTURED', 'VOIDED')),
    provider_reference varchar(200),
    decline_reason     varchar(200),
    version            bigint         not null,
    created_at         timestamptz    not null default now(),
    updated_at         timestamptz    not null default now()
);

create table payment_refund (
    payment_id uuid           not null references payment on delete cascade,
    line_no    integer        not null,
    refund_id  uuid           not null unique,
    amount     numeric(19, 4) not null check (amount > 0),
    completed  boolean        not null,
    primary key (payment_id, line_no)
);

create table fulfilment (
    order_id   uuid primary key,
    status     varchar(20) not null check (status in ('QUEUED', 'PICKING', 'DISPATCHED', 'FAILED', 'CANCELLED')),
    version    bigint      not null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table fulfilment_line (
    order_id uuid        not null references fulfilment on delete cascade,
    line_no  integer     not null,
    sku      varchar(40) not null,
    quantity integer     not null check (quantity > 0),
    primary key (order_id, line_no)
);

create table shipment (
    order_id        uuid primary key,
    carrier         varchar(80)  not null,
    tracking_number varchar(120) not null,
    version         bigint       not null,
    created_at      timestamptz  not null default now(),
    updated_at      timestamptz  not null default now()
);

create table shipment_event (
    order_id    uuid         not null references shipment on delete cascade,
    line_no     integer      not null,
    status      varchar(20)  not null,
    location    varchar(200) not null,
    occurred_at timestamptz  not null,
    primary key (order_id, line_no)
);

create table return_request (
    id         uuid primary key,
    order_id   uuid           not null,
    reason     varchar(500)   not null,
    refund     numeric(19, 4) not null check (refund >= 0),
    currency   varchar(3)     not null,
    status     varchar(20)    not null check (status in ('REQUESTED', 'APPROVED', 'REJECTED', 'RECEIVED', 'REFUNDED')),
    created_at timestamptz    not null,
    updated_at timestamptz    not null default now(),
    version    bigint         not null
);
create index return_request_order_idx on return_request (order_id);

create table return_line (
    return_id uuid        not null references return_request on delete cascade,
    line_no   integer     not null,
    sku       varchar(40) not null,
    quantity  integer     not null check (quantity > 0),
    primary key (return_id, line_no)
);

create table idempotency_key (
    scope        varchar(80)  not null,
    key          varchar(100) not null,
    request_hash varchar(64)  not null,
    resource_id  uuid         not null,
    created_at   timestamptz  not null default now(),
    primary key (scope, key)
);

create table outbox_message (
    seq          bigint generated always as identity primary key,
    id           uuid        not null unique,
    type         varchar(80) not null,
    body         text        not null,
    created_at   timestamptz not null default now(),
    published_at timestamptz
);
create index outbox_unpublished_idx on outbox_message (seq) where published_at is null;

create table inbox_message (
    consumer     varchar(40) not null,
    message_id   uuid        not null,
    processed_at timestamptz not null default now(),
    primary key (consumer, message_id)
);

create function touch_updated_at() returns trigger language plpgsql as $$
begin
    new.updated_at := now();
    return new;
end $$;

do $$
declare t text;
begin
    foreach t in array array ['customer', 'product', 'price', 'cart', 'stock_item', 'stock_reservation', 'payment', 'fulfilment',
        'shipment', 'return_request'] loop
        execute format('create trigger touch before update on %I for each row execute function touch_updated_at()', t);
    end loop;
end $$;
