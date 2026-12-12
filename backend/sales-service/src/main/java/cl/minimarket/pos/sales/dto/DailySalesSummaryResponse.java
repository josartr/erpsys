package cl.minimarket.pos.sales.dto;

import java.math.BigDecimal;
import java.util.Map;

public record DailySalesSummaryResponse(
        long totalSalesCount,
        BigDecimal totalNetAmount,
        BigDecimal totalTaxAmount,
        BigDecimal totalGrossAmount,
        Map<String, BigDecimal> totalsByPaymentMethod
) {
}
