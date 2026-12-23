package com.ashokjung.oms.returns.adapter.persistence;

import com.ashokjung.oms.returns.domain.ReturnLine;
import com.ashokjung.oms.returns.domain.ReturnRequest;
import com.ashokjung.oms.returns.domain.ReturnStatus;
import com.ashokjung.oms.shared.domain.Money;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "return_request")
class ReturnEntity {

    @Id
    UUID id;
    UUID orderId;
    String reason;
    BigDecimal refund;
    String currency;
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    ReturnStatus status;
    Instant createdAt;
    @ElementCollection
    @CollectionTable(name = "return_line", joinColumns = @JoinColumn(name = "return_id"))
    @OrderColumn(name = "line_no")
    List<ReturnLineRow> lines = new ArrayList<>();
    @Version
    Long version;

    ReturnRequest toDomain() {
        return new ReturnRequest(id, orderId, lines.stream().map(l -> new ReturnLine(l.sku(), l.quantity())).toList(), reason,
                new Money(refund, currency), status, createdAt, version);
    }
}
