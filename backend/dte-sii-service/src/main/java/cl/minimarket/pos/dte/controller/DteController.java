package cl.minimarket.pos.dte.controller;

import cl.minimarket.pos.dte.dto.CafFolioRequest;
import cl.minimarket.pos.dte.dto.CafFolioResponse;
import cl.minimarket.pos.dte.dto.DteDocumentResponse;
import cl.minimarket.pos.dte.dto.EmitDteRequest;
import cl.minimarket.pos.dte.dto.SiiConfigStatusResponse;
import cl.minimarket.pos.dte.model.DteStatus;
import cl.minimarket.pos.dte.security.JwtUserPrincipal;
import cl.minimarket.pos.dte.service.DteEmissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
@RequestMapping("/api/dte")
@RequiredArgsConstructor
@Tag(name = "DTE SII Chile", description = "Emisión de Boletas (39), Facturas (33), Notas de Crédito (61), CAF .xml oficial y firma XMLDSig SII")
public class DteController {

    private final DteEmissionService dteEmissionService;

    @PostMapping("/emit")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Emitir DTE (Boleta 39 / Factura 33 / NC 61)", description = "Asigna folio CAF, construye XML + TED (RSA si hay CAF .xml), firma XMLDSig si hay .pfx/.p12 y envía al adaptador SII.")
    public ResponseEntity<EntityModel<DteDocumentResponse>> emit(
            @Valid @RequestBody EmitDteRequest request,
            @AuthenticationPrincipal JwtUserPrincipal principal
    ) {
        String actor = principal != null ? principal.email() : "system";
        DteDocumentResponse emitted = dteEmissionService.emit(request, actor);
        return ResponseEntity.status(HttpStatus.CREATED).body(toModel(emitted));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Listar DTE emitidos", description = "Lista documentos tributarios emitidos con filtro opcional por tipo o estado (solo ADMIN).")
    public ResponseEntity<CollectionModel<EntityModel<DteDocumentResponse>>> findAll(
            @RequestParam(required = false) Integer dteType,
            @RequestParam(required = false) DteStatus status
    ) {
        List<EntityModel<DteDocumentResponse>> items = dteEmissionService.findAll(dteType, status).stream()
                .map(this::toModel)
                .toList();
        return ResponseEntity.ok(CollectionModel.of(
                items,
                linkTo(methodOn(DteController.class).findAll(dteType, status)).withSelfRel(),
                linkTo(methodOn(DteController.class).listCafRanges()).withRel("caf-folios")
        ));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Detalle de DTE", description = "Obtiene los metadatos de un documento tributario emitido.")
    public ResponseEntity<EntityModel<DteDocumentResponse>> findById(@PathVariable Long id) {
        return ResponseEntity.ok(toModel(dteEmissionService.findById(id)));
    }

    @GetMapping(value = "/{id}/xml", produces = MediaType.APPLICATION_XML_VALUE)
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Descargar XML DTE", description = "Devuelve el XML DTE estándar SII con nodo TED y firma XMLDSig si está habilitada.")
    public ResponseEntity<String> getXml(@PathVariable Long id) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_XML)
                .body(dteEmissionService.getXmlById(id));
    }

    @GetMapping(value = "/{id}/envio-xml", produces = MediaType.APPLICATION_XML_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Descargar sobre EnvioDTE firmado", description = "Devuelve el XML <EnvioDTE><SetDTE> firmado con certificado .pfx/.p12 listo para carga al SII (solo ADMIN).")
    public ResponseEntity<String> getEnvioXml(@PathVariable Long id) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_XML)
                .body(dteEmissionService.getEnvioXmlById(id));
    }

    @GetMapping("/by-sale/{saleId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Buscar DTE por venta", description = "Devuelve la boleta o factura electrónica original asociada a una venta POS.")
    public ResponseEntity<EntityModel<DteDocumentResponse>> findBySaleId(@PathVariable Long saleId) {
        return ResponseEntity.ok(toModel(dteEmissionService.findBySaleId(saleId)));
    }

    @GetMapping("/by-sale/{saleId}/all")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Listar todos los DTE de una venta", description = "Devuelve la boleta/factura original y eventuales Notas de Crédito (DTE 61) asociadas a una venta.")
    public ResponseEntity<CollectionModel<EntityModel<DteDocumentResponse>>> findAllBySaleId(@PathVariable Long saleId) {
        List<EntityModel<DteDocumentResponse>> items = dteEmissionService.findAllBySaleId(saleId).stream()
                .map(this::toModel)
                .toList();
        return ResponseEntity.ok(CollectionModel.of(
                items,
                linkTo(methodOn(DteController.class).findAllBySaleId(saleId)).withSelfRel()
        ));
    }

    @PostMapping("/{id}/check-status")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Consultar estado en SII", description = "Consulta el estado del envío en el adaptador SII usando el trackId (solo ADMIN).")
    public ResponseEntity<EntityModel<DteDocumentResponse>> checkStatus(@PathVariable Long id) {
        return ResponseEntity.ok(toModel(dteEmissionService.checkStatus(id)));
    }

    @GetMapping("/caf")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Consultar rangos CAF", description = "Muestra los folios CAF autorizados y disponibles por tipo de DTE (solo ADMIN).")
    public ResponseEntity<List<CafFolioResponse>> listCafRanges() {
        return ResponseEntity.ok(dteEmissionService.listCafRanges());
    }

    @PostMapping("/caf")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Cargar nuevo rango CAF manual", description = "Registra un nuevo rango de folios autorizados por el SII (solo ADMIN).")
    public ResponseEntity<CafFolioResponse> loadCafRange(@Valid @RequestBody CafFolioRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(dteEmissionService.loadCafRange(request));
    }

    @PostMapping(value = "/caf/xml", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Subir archivo CAF .xml oficial del SII", description = "Parsea un archivo CAF .xml oficial (<AUTORIZACION><CAF>...<RSASK>), valida su clave RSA y activa el rango de folios (solo ADMIN).")
    public ResponseEntity<CafFolioResponse> uploadCafXmlFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "CERTIFICACION") String environment
    ) throws IOException {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(dteEmissionService.loadCafXml(file.getBytes(), environment));
    }

    @PostMapping(value = "/caf/xml/raw", consumes = {MediaType.APPLICATION_XML_VALUE, MediaType.TEXT_XML_VALUE, MediaType.TEXT_PLAIN_VALUE})
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Cargar CAF .xml oficial del SII (raw)", description = "Recibe el contenido XML del archivo CAF SII en el cuerpo HTTP y registra el rango con firma RSA del TED (solo ADMIN).")
    public ResponseEntity<CafFolioResponse> uploadCafXmlRaw(
            @RequestBody String xmlContent,
            @RequestParam(defaultValue = "CERTIFICACION") String environment
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(dteEmissionService.loadCafXml(xmlContent.getBytes(StandardCharsets.ISO_8859_1), environment));
    }

    @GetMapping("/sii/config-status")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Estado de configuración SII y certificado digital", description = "Informa el adaptador activo (mock/http), proveedor DTE y vigencia del certificado PKCS#12 sin exponer claves (solo ADMIN).")
    public ResponseEntity<SiiConfigStatusResponse> getSiiConfigStatus() {
        return ResponseEntity.ok(dteEmissionService.getSiiConfigStatus());
    }

    private EntityModel<DteDocumentResponse> toModel(DteDocumentResponse doc) {
        return EntityModel.of(
                doc,
                linkTo(methodOn(DteController.class).findById(doc.id())).withSelfRel(),
                linkTo(methodOn(DteController.class).getXml(doc.id())).withRel("xml"),
                linkTo(methodOn(DteController.class).checkStatus(doc.id())).withRel("check-status")
        );
    }
}
