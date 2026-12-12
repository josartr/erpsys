package cl.minimarket.pos.sales.dto;

import jakarta.validation.constraints.Size;

public record CancelSaleRequest(
        @Size(max = 255, message = "El motivo de anulación no puede superar 255 caracteres")
        String reason
) {
}
