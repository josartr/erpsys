package cl.minimarket.pos.bff.dto;

import java.math.BigDecimal;

public record InventorySummaryResponse(
        Long userId,
        int totalAvailableProducts,
        int unitProductsCount,
        int weightProductsCount,
        BigDecimal totalStockUnits,
        BigDecimal estimatedInventoryValue
) {
}
