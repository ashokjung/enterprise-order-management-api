package com.ashokjung.oms.fulfilment.adapter.persistence;

import com.ashokjung.oms.fulfilment.api.FulfilmentLine;
import com.ashokjung.oms.fulfilment.domain.FulfilmentStatus;
import com.ashokjung.oms.fulfilment.domain.FulfilmentTask;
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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "fulfilment")
class FulfilmentEntity {

    @Id
    UUID orderId;
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    FulfilmentStatus status;
    @ElementCollection
    @CollectionTable(name = "fulfilment_line", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "line_no")
    List<FulfilmentLineRow> lines = new ArrayList<>();
    @Version
    Long version;

    FulfilmentTask toDomain() {
        return new FulfilmentTask(orderId, lines.stream().map(l -> new FulfilmentLine(l.sku(), l.quantity())).toList(), status, version);
    }
}
