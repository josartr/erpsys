package cl.minimarket.pos.sales.dto;

import cl.minimarket.pos.sales.model.ShiftStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record CashShiftResponse(
        Long id,
        Long cashRegisterId,
        String cashRegisterCode,
        Long userId,
        OffsetDateTime openedAt,
        OffsetDateTime closedAt,
        BigDecimal openingAmount,
        BigDecimal expectedAmount,
        BigDecimal closingAmount,
        ShiftStatus status
) {
}
