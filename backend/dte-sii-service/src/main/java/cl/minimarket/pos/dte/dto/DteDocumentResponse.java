package cl.minimarket.pos.dte.dto;

import cl.minimarket.pos.dte.model.DteStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record DteDocumentResponse(
        Long id,
        Long saleId,
        Integer dteType,
        String dteTypeName,
        Long folio,
        String rutEmisor,
        String rutReceptor,
        String razonSocialReceptor,
        BigDecimal montoNeto,
        BigDecimal montoIva,
        BigDecimal montoTotal,
        String siiTrackId,
        DteStatus siiStatus,
        String siiGlosa,
        OffsetDateTime emittedAt
) {
}
