package cl.minimarket.pos.inventory.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record UpdateStockRequest(
        @NotNull(message = "La cantidad de stock es obligatoria")
        @DecimalMin(value = "0.000", message = "El stock no puede ser negativo")
        BigDecimal stockQuantity
) {
}
