package cl.minimarket.pos.inventory.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateBarcodeRequest(
        @NotBlank(message = "El código de barras es obligatorio")
        @Size(max = 64, message = "El código de barras no puede superar 64 caracteres")
        String barcode,

        @Size(max = 100, message = "El nombre del pack no puede superar 100 caracteres")
        String packName,

        @DecimalMin(value = "0.001", message = "El factor de conversión debe ser mayor a 0")
        BigDecimal conversionFactor,

        @DecimalMin(value = "0.00", message = "El precio especial no puede ser negativo")
        BigDecimal overrideSalePrice,

        Boolean isPrimary
) {
}
