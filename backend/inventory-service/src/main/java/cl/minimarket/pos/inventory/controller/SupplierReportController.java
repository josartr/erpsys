package cl.minimarket.pos.inventory.controller;

import cl.minimarket.pos.inventory.dto.MarginReportResponse;
import cl.minimarket.pos.inventory.dto.SupplierSummaryResponse;
import cl.minimarket.pos.inventory.dto.XmlImportResponse;
import cl.minimarket.pos.inventory.service.SupplierReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
@Tag(name = "Proveedores y Márgenes ERP", description = "Consolidado de facturas XML de proveedores y reporte de márgenes estimados por producto")
public class SupplierReportController {

    private final SupplierReportService supplierReportService;

    @GetMapping("/suppliers/summary")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Resumen consolidado de proveedores", description = "Consolida facturas XML importadas agrupadas por proveedor con montos acumulados y folios (solo ADMIN).")
    public ResponseEntity<List<SupplierSummaryResponse>> getSuppliersSummary() {
        return ResponseEntity.ok(supplierReportService.getSuppliersSummary());
    }

    @GetMapping("/suppliers/{rut}/invoices")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Facturas importadas por RUT de proveedor", description = "Lista todas las facturas XML DTE importadas de un proveedor específico (solo ADMIN).")
    public ResponseEntity<List<XmlImportResponse>> findInvoicesBySupplier(@PathVariable String rut) {
        return ResponseEntity.ok(supplierReportService.findInvoicesBySupplierRut(rut));
    }

    @GetMapping("/reports/margins")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Reporte de márgenes estimados", description = "Calcula margen estimado por producto comparando precio de venta vs último costo unitario de factura XML (solo ADMIN).")
    public ResponseEntity<MarginReportResponse> getEstimatedMarginReport() {
        return ResponseEntity.ok(supplierReportService.getEstimatedMarginReport());
    }
}
