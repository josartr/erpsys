package cl.minimarket.pos.sales.controller;

import cl.minimarket.pos.sales.dto.CashShiftResponse;
import cl.minimarket.pos.sales.dto.CloseShiftRequest;
import cl.minimarket.pos.sales.dto.OpenShiftRequest;
import cl.minimarket.pos.sales.model.CashRegister;
import cl.minimarket.pos.sales.security.JwtUserPrincipal;
import cl.minimarket.pos.sales.service.ShiftService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.hateoas.EntityModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

@RestController
@RequiredArgsConstructor
@Tag(name = "Cajas y Turnos", description = "Apertura, consulta y cuadratura/cierre de turnos de caja")
public class ShiftController {

    private final ShiftService shiftService;

    @GetMapping("/api/cash-registers")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Listar cajas activas", description = "Devuelve las cajas registradoras configuradas en el minimarket.")
    public ResponseEntity<List<CashRegister>> listRegisters() {
        return ResponseEntity.ok(shiftService.listActiveRegisters());
    }

    @PostMapping("/api/shifts/open")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Abrir turno de caja", description = "Inicia un turno de caja para el cajero autenticado.")
    public ResponseEntity<EntityModel<CashShiftResponse>> openShift(
            @Valid @RequestBody OpenShiftRequest request,
            @AuthenticationPrincipal JwtUserPrincipal principal
    ) {
        CashShiftResponse shift = shiftService.openShift(request, principal.userId());
        return ResponseEntity.status(HttpStatus.CREATED).body(toModel(shift));
    }

    @PatchMapping("/api/shifts/{id}/close")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Cerrar turno de caja", description = "Cierra el turno calculando el efectivo esperado según ventas en efectivo.")
    public ResponseEntity<EntityModel<CashShiftResponse>> closeShift(
            @PathVariable Long id,
            @Valid @RequestBody CloseShiftRequest request
    ) {
        return ResponseEntity.ok(toModel(shiftService.closeShift(id, request)));
    }

    @GetMapping("/api/shifts/current")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Turno abierto actual", description = "Obtiene el turno de caja abierto del usuario autenticado.")
    public ResponseEntity<EntityModel<CashShiftResponse>> getCurrentShift(
            @AuthenticationPrincipal JwtUserPrincipal principal
    ) {
        return ResponseEntity.ok(toModel(shiftService.getCurrentShift(principal.userId())));
    }

    private EntityModel<CashShiftResponse> toModel(CashShiftResponse shift) {
        return EntityModel.of(
                shift,
                linkTo(methodOn(ShiftController.class).getCurrentShift(null)).withRel("current"),
                linkTo(methodOn(ShiftController.class).closeShift(shift.id(), null)).withRel("close")
        );
    }
}
