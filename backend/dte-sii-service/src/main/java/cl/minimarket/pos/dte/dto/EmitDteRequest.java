package cl.minimarket.pos.dte.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record EmitDteRequest(
        Long saleId,

        @NotNull(message = "El tipo de DTE es obligatorio (39=Boleta, 33=Factura, 61=Nota de Crédito)")
        Integer dteType,

        String rutReceptor,
        String razonSocialReceptor,
        String giroReceptor,
        String dirReceptor,
        String cmnaReceptor,

        @NotNull(message = "El monto neto es obligatorio")
        @DecimalMin(value = "0.00", message = "El monto neto no puede ser negativo")
        BigDecimal montoNeto,

        @NotNull(message = "El monto IVA es obligatorio")
        @DecimalMin(value = "0.00", message = "El monto IVA no puede ser negativo")
        BigDecimal montoIva,

        @NotNull(message = "El monto total es obligatorio")
        @DecimalMin(value = "0.00", message = "El monto total no puede ser negativo")
        BigDecimal montoTotal,

        @NotEmpty(message = "El DTE debe contener al menos un ítem de detalle")
        @Valid
        List<Item> items,

        Integer refDteType,
        Long refFolio,
        LocalDate refDate,
        Integer refCodRef,
        String refReason
) {
    public EmitDteRequest(
            Long saleId,
            Integer dteType,
            String rutReceptor,
            String razonSocialReceptor,
            String giroReceptor,
            String dirReceptor,
            String cmnaReceptor,
            BigDecimal montoNeto,
            BigDecimal montoIva,
            BigDecimal montoTotal,
            List<Item> items
    ) {
        this(saleId, dteType, rutReceptor, razonSocialReceptor, giroReceptor, dirReceptor, cmnaReceptor,
                montoNeto, montoIva, montoTotal, items, null, null, null, null, null);
    }

    public record Item(
            @NotBlank(message = "El nombre del ítem es obligatorio")
            String name,

            @NotNull(message = "La cantidad es obligatoria")
            @DecimalMin(value = "0.001", message = "La cantidad debe ser mayor a 0")
            BigDecimal quantity,

            @NotNull(message = "El precio unitario es obligatorio")
            @DecimalMin(value = "0.00", message = "El precio unitario no puede ser negativo")
            BigDecimal unitPrice,

            @NotNull(message = "El total de línea es obligatorio")
            @DecimalMin(value = "0.00", message = "El total de línea no puede ser negativo")
            BigDecimal lineTotal
    ) {
    }
}
