package cl.minimarket.pos.sales.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record OpenShiftRequest(
        @NotNull(message = "El cashRegisterId es obligatorio")
        Long cashRegisterId,

        @DecimalMin(value = "0.00", message = "El monto inicial de caja no puede ser negativo")
        BigDecimal openingAmount
) {
}
