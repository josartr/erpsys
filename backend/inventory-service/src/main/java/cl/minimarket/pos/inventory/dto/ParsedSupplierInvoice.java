package cl.minimarket.pos.inventory.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ParsedSupplierInvoice(
        String supplierRut,
        String supplierName,
        int dteType,
        long folio,
        LocalDate issueDate,
        BigDecimal netAmount,
        BigDecimal taxAmount,
        BigDecimal totalAmount,
        List<ParsedLine> lines
) {
    public record ParsedLine(
            int lineNumber,
            String itemCode,
            String itemCodeType,
            String itemName,
            BigDecimal quantity,
            BigDecimal listPrice,
            BigDecimal discountPct,
            BigDecimal discountAmount,
            BigDecimal unitCost,
            BigDecimal lineTotal,
            boolean exempt
    ) {
        public ParsedLine(
                int lineNumber,
                String itemCode,
                String itemName,
                BigDecimal quantity,
                BigDecimal unitCost,
                BigDecimal lineTotal
        ) {
            this(lineNumber, itemCode, null, itemName, quantity, unitCost, null, null, unitCost, lineTotal, false);
        }
    }
}
