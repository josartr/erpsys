package cl.minimarket.pos.sales.dto;

import cl.minimarket.pos.sales.model.PaymentMethod;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record SaleResponse(
        Long id,
        Long cashShiftId,
        Long userId,
        String saleNumber,
        BigDecimal subtotalNet,
        BigDecimal taxTotal,
        BigDecimal totalAmount,
        PaymentMethod paymentMethod,
        Integer siiDteType,
        Long siiFolio,
        String siiTrackId,
        String siiStatus,
        OffsetDateTime createdAt,
        List<ItemResponse> items
) {
    public record ItemResponse(
            Long id,
            Long productId,
            String barcodeScanned,
            String productName,
            String unitType,
            BigDecimal quantity,
            BigDecimal conversionFactor,
            BigDecimal unitPrice,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal lineTotal
    ) {
    }
}
