package cl.minimarket.pos.inventory.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record SupplierSummaryResponse(
        String supplierRut,
        String supplierName,
        int invoiceCount,
        BigDecimal totalNetAmount,
        BigDecimal totalTaxAmount,
        BigDecimal totalAmount,
        int totalItemsProcessed,
        LocalDate lastInvoiceDate,
        OffsetDateTime lastImportedAt,
        List<Long> folios
) {
}
