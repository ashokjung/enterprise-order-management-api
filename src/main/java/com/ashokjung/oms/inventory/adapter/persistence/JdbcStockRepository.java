package com.ashokjung.oms.inventory.adapter.persistence;

import com.ashokjung.oms.inventory.application.StockRepository;
import com.ashokjung.oms.inventory.domain.Reservation;
import com.ashokjung.oms.inventory.domain.ReservationStatus;
import com.ashokjung.oms.inventory.domain.StockLevel;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Stock is changed with single conditional UPDATE statements. PostgreSQL locks the row, re-checks the condition against the
 * latest committed value and changes it in one step, so concurrent buyers of the last unit cannot both succeed.
 */
@Repository
public class JdbcStockRepository implements StockRepository {

    private final JdbcTemplate jdbc;

    public JdbcStockRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<StockLevel> find(String sku) {
        return jdbc.query("select sku, on_hand, reserved from stock_item where sku = ?",
                (rs, row) -> new StockLevel(rs.getString(1), rs.getInt(2), rs.getInt(3)), sku).stream().findFirst();
    }

    @Override
    public boolean tryReserve(String sku, int quantity) {
        return jdbc.update("update stock_item set reserved = reserved + ? where sku = ? and on_hand - reserved >= ?",
                quantity, sku, quantity) == 1;
    }

    @Override
    public void unreserve(String sku, int quantity) {
        jdbc.update("update stock_item set reserved = reserved - ? where sku = ?", quantity, sku);
    }

    @Override
    public void commitReserved(String sku, int quantity) {
        jdbc.update("update stock_item set reserved = reserved - ?, on_hand = on_hand - ? where sku = ?", quantity, quantity, sku);
    }

    @Override
    public boolean adjust(String sku, int delta) {
        jdbc.update("insert into stock_item (sku, on_hand, reserved) values (?, 0, 0) on conflict do nothing", sku);
        return jdbc.update("update stock_item set on_hand = on_hand + ? where sku = ? and on_hand + ? >= reserved", delta, sku, delta) == 1;
    }

    @Override
    public void addReservation(Reservation r) {
        jdbc.update("insert into stock_reservation (order_id, sku, quantity, status) values (?, ?, ?, ?)",
                r.orderId(), r.sku(), r.quantity(), r.status().name());
    }

    @Override
    public List<Reservation> lockReservations(UUID orderId) {
        return jdbc.query("select sku, quantity, status from stock_reservation where order_id = ? order by sku for update",
                (rs, row) -> new Reservation(orderId, rs.getString(1), rs.getInt(2), ReservationStatus.valueOf(rs.getString(3))), orderId);
    }

    @Override
    public void markReservations(UUID orderId, ReservationStatus status) {
        jdbc.update("update stock_reservation set status = ? where order_id = ? and status = 'RESERVED'", status.name(), orderId);
    }
}
