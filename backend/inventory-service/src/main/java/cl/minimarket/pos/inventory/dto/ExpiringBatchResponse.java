package cl.minimarket.pos.inventory.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record ExpiringBatchResponse(
        Long batchId,
        Long productId,
        String productSku,
        String productName,
        String batchNumber,
        LocalDate expirationDate,
        Long daysUntilExpiration,
        boolean expired,
        BigDecimal initialQuantity,
        BigDecimal currentQuantity,
        BigDecimal costPrice,
        OffsetDateTime receivedAt
) {
}
