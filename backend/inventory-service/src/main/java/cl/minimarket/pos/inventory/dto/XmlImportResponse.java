package cl.minimarket.pos.inventory.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record XmlImportResponse(
        Long invoiceId,
        String supplierRut,
        String supplierName,
        Integer dteType,
        Long folio,
        LocalDate issueDate,
        BigDecimal netAmount,
        BigDecimal taxAmount,
        BigDecimal totalAmount,
        int productsUpdated,
        int productsCreated,
        OffsetDateTime importedAt,
        List<ItemResult> items
) {
    public record ItemResult(
            Long productId,
            String itemCode,
            String itemCodeType,
            String itemName,
            BigDecimal quantity,
            BigDecimal unitCost,
            BigDecimal lineTotal,
            boolean exempt,
            String action
    ) {
        public ItemResult(
                Long productId,
                String itemCode,
                String itemName,
                BigDecimal quantity,
                BigDecimal unitCost,
                BigDecimal lineTotal,
                String action
        ) {
            this(productId, itemCode, null, itemName, quantity, unitCost, lineTotal, false, action);
        }
    }
}
