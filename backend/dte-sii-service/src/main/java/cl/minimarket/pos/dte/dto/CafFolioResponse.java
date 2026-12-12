package cl.minimarket.pos.dte.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public record CafFolioResponse(
        Long id,
        Integer dteType,
        String dteTypeName,
        Long rangeStart,
        Long rangeEnd,
        Long currentFolio,
        Long remainingFolios,
        String environment,
        Boolean active,
        OffsetDateTime loadedAt,
        String rutEmisor,
        LocalDate authorizationDate,
        boolean hasCafXml
) {
    public CafFolioResponse(
            Long id,
            Integer dteType,
            String dteTypeName,
            Long rangeStart,
            Long rangeEnd,
            Long currentFolio,
            Long remainingFolios,
            String environment,
            Boolean active,
            OffsetDateTime loadedAt
    ) {
        this(id, dteType, dteTypeName, rangeStart, rangeEnd, currentFolio, remainingFolios,
                environment, active, loadedAt, null, null, false);
    }
}
