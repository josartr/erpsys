package cl.minimarket.pos.sales.controller;

import cl.minimarket.pos.sales.dto.CancelSaleRequest;
import cl.minimarket.pos.sales.dto.CreateSaleRequest;
import cl.minimarket.pos.sales.dto.DailySalesSummaryResponse;
import cl.minimarket.pos.sales.dto.SaleResponse;
import cl.minimarket.pos.sales.security.JwtUserPrincipal;
import cl.minimarket.pos.sales.service.SaleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.EntityModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

@RestController
@RequestMapping("/api/sales")
@RequiredArgsConstructor
@Tag(name = "Ventas POS", description = "Registro de ventas integradas con descuento de inventario, emisión de DTE SII y anulaciones con Nota de Crédito 61")
public class SaleController {

    private final SaleService saleService;

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Registrar venta POS", description = "Valida turno abierto, descuenta stock en inventory-service y emite Boleta (39) o Factura (33) en dte-sii-service.")
    public ResponseEntity<EntityModel<SaleResponse>> createSale(
            @Valid @RequestBody CreateSaleRequest request,
            @AuthenticationPrincipal JwtUserPrincipal principal
    ) {
        SaleResponse created = saleService.createSale(request, principal);
        return ResponseEntity.status(HttpStatus.CREATED).body(toModel(created));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Anular venta con Nota de Crédito (DTE 61)", description = "Emite Nota de Crédito electrónica (DTE 61) referenciando el folio original y repone el stock en inventory-service (solo ADMIN).")
    public ResponseEntity<EntityModel<SaleResponse>> cancelSale(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) CancelSaleRequest request,
            @AuthenticationPrincipal JwtUserPrincipal principal
    ) {
        SaleResponse cancelled = saleService.cancelSale(id, request, principal);
        return ResponseEntity.ok(toModel(cancelled));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Listar todas las ventas", description = "Lista historial completo de ventas (solo ADMIN).")
    public ResponseEntity<CollectionModel<EntityModel<SaleResponse>>> findAll() {
        List<EntityModel<SaleResponse>> items = saleService.findAll().stream()
                .map(this::toModel)
                .toList();
        return ResponseEntity.ok(CollectionModel.of(
                items,
                linkTo(methodOn(SaleController.class).findAll()).withSelfRel(),
                linkTo(methodOn(SaleController.class).getDailySummary()).withRel("daily-summary")
        ));
    }

    @GetMapping("/my")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Mis ventas", description = "Lista las ventas registradas por el cajero autenticado.")
    public ResponseEntity<CollectionModel<EntityModel<SaleResponse>>> findMySales(
            @AuthenticationPrincipal JwtUserPrincipal principal
    ) {
        List<EntityModel<SaleResponse>> items = saleService.findByUser(principal.userId()).stream()
                .map(this::toModel)
                .toList();
        return ResponseEntity.ok(CollectionModel.of(
                items,
                linkTo(methodOn(SaleController.class).findMySales(null)).withSelfRel()
        ));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Detalle de venta", description = "Obtiene el detalle completo de una venta incluyendo ítems y folio DTE SII.")
    public ResponseEntity<EntityModel<SaleResponse>> findById(@PathVariable Long id) {
        return ResponseEntity.ok(toModel(saleService.findById(id)));
    }

    @GetMapping("/summary/daily")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Resumen diario de ventas", description = "Totales del día en CLP desglosados por medio de pago (solo ADMIN).")
    public ResponseEntity<DailySalesSummaryResponse> getDailySummary() {
        return ResponseEntity.ok(saleService.getDailySummary());
    }

    private EntityModel<SaleResponse> toModel(SaleResponse sale) {
        return EntityModel.of(
                sale,
                linkTo(methodOn(SaleController.class).findById(sale.id())).withSelfRel(),
                linkTo(methodOn(SaleController.class).findMySales(null)).withRel("my-sales")
        );
    }
}
