package cl.minimarket.pos.dte.dto;

import cl.minimarket.pos.dte.model.DteStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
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
        OffsetDateTime emittedAt,
        Integer refDteType,
        Long refFolio,
        LocalDate refDate,
        Integer refCodRef,
        String refReason,
        boolean signed
) {
    public DteDocumentResponse(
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
        this(id, saleId, dteType, dteTypeName, folio, rutEmisor, rutReceptor, razonSocialReceptor,
                montoNeto, montoIva, montoTotal, siiTrackId, siiStatus, siiGlosa, emittedAt,
                null, null, null, null, null, false);
    }

    public DteDocumentResponse(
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
            OffsetDateTime emittedAt,
            Integer refDteType,
            Long refFolio,
            LocalDate refDate,
            Integer refCodRef,
            String refReason
    ) {
        this(id, saleId, dteType, dteTypeName, folio, rutEmisor, rutReceptor, razonSocialReceptor,
                montoNeto, montoIva, montoTotal, siiTrackId, siiStatus, siiGlosa, emittedAt,
                refDteType, refFolio, refDate, refCodRef, refReason, false);
    }
}
