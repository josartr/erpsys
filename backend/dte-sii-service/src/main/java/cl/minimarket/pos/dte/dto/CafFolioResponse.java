package cl.minimarket.pos.dte.dto;

import java.time.OffsetDateTime;

public record CafFolioResponse(
        Long id,
        Integer dteType,
        String dteTypeName,
        Long rangeStart,
        Long rangeEnd,
        Long currentFolio,
        long remainingFolios,
        String environment,
        Boolean active,
        OffsetDateTime loadedAt
) {
}
