package cl.minimarket.pos.sales.dto;

import cl.minimarket.pos.sales.model.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record CreateSaleRequest(
        @NotNull(message = "El cashShiftId es obligatorio")
        Long cashShiftId,

        @NotNull(message = "El método de pago es obligatorio")
        PaymentMethod paymentMethod,

        Integer dteType,
        String rutReceptor,
        String razonSocialReceptor,

        @NotEmpty(message = "La venta debe incluir al menos un ítem")
        @Valid
        List<ItemRequest> items,

        @Size(max = 80, message = "El código de comprobante JUNAEB no puede exceder 80 caracteres")
        String junaebVoucherCode,

        @Size(max = 40, message = "El operador JUNAEB no puede exceder 40 caracteres")
        String junaebProvider,

        @Size(max = 20, message = "El RUT del beneficiario no puede exceder 20 caracteres")
        String junaebBeneficiaryRut,

        @Size(max = 4, message = "Los últimos 4 dígitos de tarjeta no pueden exceder 4 caracteres")
        String junaebCardLast4
) {
    public CreateSaleRequest(
            Long cashShiftId,
            PaymentMethod paymentMethod,
            Integer dteType,
            String rutReceptor,
            String razonSocialReceptor,
            List<ItemRequest> items
    ) {
        this(cashShiftId, paymentMethod, dteType, rutReceptor, razonSocialReceptor, items,
                null, null, null, null);
    }

    public record ItemRequest(
            @NotNull(message = "El productId es obligatorio")
            Long productId,

            String barcodeScanned,

            @NotBlank(message = "El nombre del producto es obligatorio")
            String productName,

            @NotBlank(message = "El tipo de unidad (UNIT o WEIGHT) es obligatorio")
            String unitType,

            @NotNull(message = "La cantidad es obligatoria")
            @DecimalMin(value = "0.001", message = "La cantidad debe ser mayor a 0")
            BigDecimal quantity,

            BigDecimal conversionFactor,

            @NotNull(message = "El precio unitario es obligatorio")
            @DecimalMin(value = "0.00", message = "El precio unitario no puede ser negativo")
            BigDecimal unitPrice,

            BigDecimal discountAmount
    ) {
    }
}
