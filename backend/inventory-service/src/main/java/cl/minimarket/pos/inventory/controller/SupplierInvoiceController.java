package cl.minimarket.pos.inventory.controller;

import cl.minimarket.pos.inventory.dto.XmlImportResponse;
import cl.minimarket.pos.inventory.security.JwtUserPrincipal;
import cl.minimarket.pos.inventory.service.SupplierInvoiceImportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.EntityModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

@RestController
@RequestMapping("/api/inventory/xml-import")
@RequiredArgsConstructor
@Tag(name = "Importación XML Proveedores", description = "Carga automática de stock y lotes desde Facturas Electrónicas XML (DTE 33 SII)")
public class SupplierInvoiceController {

    private final SupplierInvoiceImportService importService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Importar factura XML (archivo)", description = "Procesa un archivo XML DTE SII de proveedor, actualiza stock/costos y crea lotes (solo ADMIN).")
    public ResponseEntity<EntityModel<XmlImportResponse>> importMultipart(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal JwtUserPrincipal principal
    ) throws IOException {
        String actor = principal != null ? principal.email() : "system";
        XmlImportResponse response = importService.importXml(file.getBytes(), actor);
        return ResponseEntity.status(HttpStatus.CREATED).body(toModel(response));
    }

    @PostMapping(value = "/raw", consumes = {MediaType.APPLICATION_XML_VALUE, MediaType.TEXT_XML_VALUE, MediaType.TEXT_PLAIN_VALUE})
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Importar factura XML (body raw)", description = "Procesa el XML DTE SII (ISO-8859-1 o UTF-8) enviado directamente en el cuerpo HTTP (solo ADMIN).")
    public ResponseEntity<EntityModel<XmlImportResponse>> importRaw(
            @RequestBody byte[] xmlBytes,
            @AuthenticationPrincipal JwtUserPrincipal principal
    ) {
        String actor = principal != null ? principal.email() : "system";
        XmlImportResponse response = importService.importXml(xmlBytes, actor);
        return ResponseEntity.status(HttpStatus.CREATED).body(toModel(response));
    }

    @PostMapping(value = "/batch", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Importar lote EnvioDTE XML (archivo)", description = "Procesa un archivo EnvioDTE con uno o múltiples DTE de proveedores (solo ADMIN).")
    public ResponseEntity<cl.minimarket.pos.inventory.dto.XmlBatchImportResponse> importBatchMultipart(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal JwtUserPrincipal principal
    ) throws IOException {
        String actor = principal != null ? principal.email() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(importService.importXmlBatch(file.getBytes(), actor));
    }

    @PostMapping(value = "/batch/raw", consumes = {MediaType.APPLICATION_XML_VALUE, MediaType.TEXT_XML_VALUE, MediaType.TEXT_PLAIN_VALUE})
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Importar lote EnvioDTE XML (body raw)", description = "Procesa un EnvioDTE con uno o múltiples DTE enviado en el cuerpo HTTP (ISO-8859-1 o UTF-8, solo ADMIN).")
    public ResponseEntity<cl.minimarket.pos.inventory.dto.XmlBatchImportResponse> importBatchRaw(
            @RequestBody byte[] xmlBytes,
            @AuthenticationPrincipal JwtUserPrincipal principal
    ) {
        String actor = principal != null ? principal.email() : "system";
        return ResponseEntity.status(HttpStatus.CREATED).body(importService.importXmlBatch(xmlBytes, actor));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Listar facturas XML importadas", description = "Historial de facturas de proveedores importadas al inventario (solo ADMIN).")
    public ResponseEntity<CollectionModel<EntityModel<XmlImportResponse>>> findAll() {
        List<EntityModel<XmlImportResponse>> items = importService.findAll().stream()
                .map(this::toModel)
                .toList();
        return ResponseEntity.ok(CollectionModel.of(
                items,
                linkTo(methodOn(SupplierInvoiceController.class).findAll()).withSelfRel()
        ));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Detalle de factura importada", description = "Obtiene los ítems procesados de una factura XML de proveedor (solo ADMIN).")
    public ResponseEntity<EntityModel<XmlImportResponse>> findById(@PathVariable Long id) {
        return ResponseEntity.ok(toModel(importService.findById(id)));
    }

    private EntityModel<XmlImportResponse> toModel(XmlImportResponse response) {
        return EntityModel.of(
                response,
                linkTo(methodOn(SupplierInvoiceController.class).findById(response.invoiceId())).withSelfRel(),
                linkTo(methodOn(SupplierInvoiceController.class).findAll()).withRel("imports")
        );
    }
}
