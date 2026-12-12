package cl.minimarket.pos.bff.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ProductDto(
        Long productId,
        String sku,
        String pluCode,
        String name,
        String unitType,
        String scannedCode,
        String packName,
        BigDecimal conversionFactor,
        BigDecimal unitSalePrice,
        BigDecimal finalPrice,
        BigDecimal stockQuantity
) {
}
