package cl.minimarket.pos.bff.controller;

import cl.minimarket.pos.bff.dto.DashboardResponse;
import cl.minimarket.pos.bff.dto.ErpOverviewResponse;
import cl.minimarket.pos.bff.dto.InventorySummaryResponse;
import cl.minimarket.pos.bff.dto.ProductDto;
import cl.minimarket.pos.bff.security.JwtUserPrincipal;
import cl.minimarket.pos.bff.service.BffService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/bff")
@RequiredArgsConstructor
@Tag(name = "BFF — Backend for Frontend", description = "Endpoints agregados para la aplicación POS y administración ERP")
public class BffController {

    private final BffService bffService;

    @GetMapping("/dashboard")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Dashboard POS", description = "Agrega perfil del usuario, productos disponibles y alertas de stock bajo (si es ADMIN).")
    public ResponseEntity<DashboardResponse> getDashboard(@AuthenticationPrincipal JwtUserPrincipal principal) {
        return ResponseEntity.ok(bffService.getDashboard(principal));
    }

    @GetMapping("/erp-overview")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Resumen Ejecutivo ERP (ADMIN)", description = "Agrega perfil, inventario, alertas de stock bajo, ventas del día y folios CAF SII disponibles.")
    public ResponseEntity<ErpOverviewResponse> getErpOverview(@AuthenticationPrincipal JwtUserPrincipal principal) {
        return ResponseEntity.ok(bffService.getErpOverview(principal));
    }

    @GetMapping("/products/available")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Productos disponibles para POS", description = "Obtiene el catálogo activo con stock disponible.")
    public ResponseEntity<List<ProductDto>> getAvailableProducts(@AuthenticationPrincipal JwtUserPrincipal principal) {
        return ResponseEntity.ok(bffService.getAvailableProducts(principal));
    }

    @GetMapping("/products/scan/{code}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Escaneo rápido POS vía BFF", description = "Resuelve un código de barras/pack o PLU para el punto de venta.")
    public ResponseEntity<ProductDto> scanProduct(
            @PathVariable String code,
            @AuthenticationPrincipal JwtUserPrincipal principal
    ) {
        return ResponseEntity.ok(bffService.scanProduct(code, principal));
    }

    @GetMapping("/inventory-summary")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Resumen estadístico de inventario", description = "Calcula totales de productos, unidades en stock y valorización estimada.")
    public ResponseEntity<InventorySummaryResponse> getInventorySummary(@AuthenticationPrincipal JwtUserPrincipal principal) {
        return ResponseEntity.ok(bffService.getInventorySummary(principal));
    }

    @GetMapping("/products")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Todos los productos (ADMIN)", description = "Obtiene todo el catálogo de productos desde inventory-service (solo ADMIN).")
    public ResponseEntity<List<ProductDto>> getAllProducts(@AuthenticationPrincipal JwtUserPrincipal principal) {
        return ResponseEntity.ok(bffService.getAllProducts(principal));
    }
}
