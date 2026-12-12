package cl.minimarket.pos.inventory.dto;

import cl.minimarket.pos.inventory.model.UnitType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record UpdateProductRequest(
        Long categoryId,

        @NotBlank(message = "El nombre del producto es obligatorio")
        @Size(max = 200, message = "El nombre no puede superar 200 caracteres")
        String name,

        String description,

        @NotNull(message = "El tipo de unidad (UNIT o WEIGHT) es obligatorio")
        UnitType unitType,

        @DecimalMin(value = "0.00", message = "El precio de costo no puede ser negativo")
        BigDecimal costPrice,

        @NotNull(message = "El precio de venta es obligatorio")
        @DecimalMin(value = "0.00", message = "El precio de venta no puede ser negativo")
        BigDecimal salePrice,

        @DecimalMin(value = "0.000", message = "El stock mínimo no puede ser negativo")
        BigDecimal minStock
) {
}
