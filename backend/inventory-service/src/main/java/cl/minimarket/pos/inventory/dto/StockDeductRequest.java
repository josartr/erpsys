package cl.minimarket.pos.inventory.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

public record StockDeductRequest(
        @NotEmpty(message = "Debe especificar al menos un producto para descontar stock")
        @Valid
        List<Item> items
) {
    public record Item(
            @NotNull(message = "El productId es obligatorio")
            Long productId,

            @NotNull(message = "La cantidad es obligatoria")
            @DecimalMin(value = "0.001", message = "La cantidad debe ser mayor a 0")
            BigDecimal quantity,

            @DecimalMin(value = "0.001", message = "El factor de conversión debe ser mayor a 0")
            BigDecimal conversionFactor
    ) {
    }
}
