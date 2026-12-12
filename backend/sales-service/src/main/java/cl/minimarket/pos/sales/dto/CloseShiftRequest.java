package cl.minimarket.pos.sales.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record CloseShiftRequest(
        @NotNull(message = "El monto de cierre en efectivo es obligatorio")
        @DecimalMin(value = "0.00", message = "El monto de cierre no puede ser negativo")
        BigDecimal closingAmount
) {
}
