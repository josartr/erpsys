package cl.minimarket.pos.dte.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record CafFolioRequest(
        @NotNull(message = "El tipo de DTE es obligatorio (39, 33 o 61)")
        Integer dteType,

        @NotNull @Min(1)
        Long rangeStart,

        @NotNull @Min(1)
        Long rangeEnd,

        String environment
) {
}
