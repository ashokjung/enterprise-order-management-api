package com.ashokjung.oms.returns.application;

import com.ashokjung.oms.returns.domain.ReturnLine;
import java.util.List;
import java.util.UUID;

public record RequestReturn(UUID orderId, List<ReturnLine> lines, String reason) {
}
