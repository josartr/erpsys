package cl.minimarket.pos.inventory.dto;

import cl.minimarket.pos.inventory.model.UnitType;

import java.math.BigDecimal;

public record PosProductResponse(
        Long productId,
        String sku,
        String pluCode,
        String name,
        UnitType unitType,
        String scannedCode,
        String packName,
        BigDecimal conversionFactor,
        BigDecimal unitSalePrice,
        BigDecimal finalPrice,
        BigDecimal stockQuantity
) {
}
