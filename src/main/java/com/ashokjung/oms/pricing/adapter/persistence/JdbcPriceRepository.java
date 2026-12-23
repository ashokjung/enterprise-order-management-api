package com.ashokjung.oms.pricing.adapter.persistence;

import com.ashokjung.oms.pricing.application.PriceRepository;
import com.ashokjung.oms.pricing.domain.Discount;
import com.ashokjung.oms.shared.domain.Money;
import java.sql.Timestamp;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Prices are plain keyed values without behaviour or relations, so SQL is simpler here than an entity. */
@Repository
public class JdbcPriceRepository implements PriceRepository {

    private final JdbcTemplate jdbc;

    public JdbcPriceRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<String, Money> findPrices(String currency, Set<String> skus) {
        Map<String, Money> found = new HashMap<>();
        jdbc.query("select sku, amount from price where currency = ? and sku = any (?)",
                (rs, row) -> found.put(rs.getString(1), new Money(rs.getBigDecimal(2), currency)),
                currency, skus.toArray(String[]::new));
        return found;
    }

    @Override
    public void savePrice(String sku, Money price) {
        jdbc.update("""
                insert into price (sku, currency, amount) values (?, ?, ?)
                on conflict (sku, currency) do update set amount = excluded.amount""", sku, price.currency(), price.amount());
    }

    @Override
    public Optional<Discount> findDiscount(String code) {
        return jdbc.query("""
                select code, percentage, minimum_subtotal, currency, valid_from, valid_until from discount where code = ?""",
                (rs, row) -> new Discount(rs.getString(1), rs.getBigDecimal(2), new Money(rs.getBigDecimal(3), rs.getString(4)),
                        rs.getTimestamp(5).toInstant(), rs.getTimestamp(6).toInstant()), code).stream().findFirst();
    }

    @Override
    public void saveDiscount(Discount d) {
        jdbc.update("""
                insert into discount (code, percentage, minimum_subtotal, currency, valid_from, valid_until)
                values (?, ?, ?, ?, ?, ?)""", d.code(), d.percentage(), d.minimumSubtotal().amount(), d.minimumSubtotal().currency(),
                Timestamp.from(d.validFrom()), Timestamp.from(d.validUntil()));
    }
}
