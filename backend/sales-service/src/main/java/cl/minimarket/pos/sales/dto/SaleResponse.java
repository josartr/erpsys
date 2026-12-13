package cl.minimarket.pos.sales.dto;

import cl.minimarket.pos.sales.model.PaymentMethod;
import cl.minimarket.pos.sales.model.SaleStatus;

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
        SaleStatus status,
        OffsetDateTime cancelledAt,
        Long cancelledBy,
        String cancellationReason,
        Long creditNoteFolio,
        String creditNoteTrackId,
        String creditNoteStatus,
        String junaebVoucherCode,
        String junaebProvider,
        String junaebBeneficiaryRut,
        String junaebCardLast4,
        OffsetDateTime createdAt,
        List<ItemResponse> items
) {
    public SaleResponse(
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
        this(id, cashShiftId, userId, saleNumber, subtotalNet, taxTotal, totalAmount, paymentMethod,
                siiDteType, siiFolio, siiTrackId, siiStatus, SaleStatus.COMPLETED,
                null, null, null, null, null, null,
                null, null, null, null, createdAt, items);
    }

    public SaleResponse(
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
            SaleStatus status,
            OffsetDateTime cancelledAt,
            Long cancelledBy,
            String cancellationReason,
            Long creditNoteFolio,
            String creditNoteTrackId,
            String creditNoteStatus,
            OffsetDateTime createdAt,
            List<ItemResponse> items
    ) {
        this(id, cashShiftId, userId, saleNumber, subtotalNet, taxTotal, totalAmount, paymentMethod,
                siiDteType, siiFolio, siiTrackId, siiStatus, status,
                cancelledAt, cancelledBy, cancellationReason,
                creditNoteFolio, creditNoteTrackId, creditNoteStatus,
                null, null, null, null, createdAt, items);
    }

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
