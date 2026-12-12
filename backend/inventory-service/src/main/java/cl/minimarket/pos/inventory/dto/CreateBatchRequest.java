package cl.minimarket.pos.inventory.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CreateBatchRequest(
        @NotNull(message = "El productId es obligatorio")
        Long productId,

        @NotBlank(message = "El número de lote es obligatorio")
        @Size(max = 100, message = "El número de lote no puede exceder 100 caracteres")
        String batchNumber,

        LocalDate expirationDate,

        @NotNull(message = "La cantidad es obligatoria")
        @DecimalMin(value = "0.001", message = "La cantidad debe ser mayor a 0")
        BigDecimal quantity,

        @DecimalMin(value = "0.00", message = "El costo unitario no puede ser negativo")
        BigDecimal costPrice
) {
}
