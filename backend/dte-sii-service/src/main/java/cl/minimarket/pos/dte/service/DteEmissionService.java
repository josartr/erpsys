package cl.minimarket.pos.dte.service;

import cl.minimarket.pos.dte.adapter.DteXmlBuilder;
import cl.minimarket.pos.dte.adapter.SiiGatewayAdapter;
import cl.minimarket.pos.dte.adapter.SiiProperties;
import cl.minimarket.pos.dte.dto.CafFolioRequest;
import cl.minimarket.pos.dte.dto.CafFolioResponse;
import cl.minimarket.pos.dte.dto.DteDocumentResponse;
import cl.minimarket.pos.dte.dto.EmitDteRequest;
import cl.minimarket.pos.dte.exception.DteNotFoundException;
import cl.minimarket.pos.dte.model.CafFolio;
import cl.minimarket.pos.dte.model.DteDocument;
import cl.minimarket.pos.dte.model.DteStatus;
import cl.minimarket.pos.dte.repository.CafFolioRepository;
import cl.minimarket.pos.dte.repository.DteDocumentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class DteEmissionService {

    private static final Set<Integer> SUPPORTED_TYPES = Set.of(33, 39, 61);
    private static final Set<Integer> REFERENCED_TYPES = Set.of(33, 39);
    private static final Set<Integer> VALID_COD_REF = Set.of(1, 2, 3);
    private static final String DEFAULT_BOLETA_RUT = "66666666-6";
    private static final String DEFAULT_BOLETA_NAME = "CONSUMIDOR FINAL";

    private final CafFolioRepository cafFolioRepository;
    private final DteDocumentRepository dteDocumentRepository;
    private final DteXmlBuilder xmlBuilder;
    private final SiiGatewayAdapter siiGatewayAdapter;
    private final SiiProperties siiProperties;

    @Transactional
    public DteDocumentResponse emit(EmitDteRequest request, String emittedBy) {
        validateRequest(request);

        Optional<DteDocument> referencedOriginal = Optional.empty();
        DteXmlBuilder.ReferenceData referenceData = null;

        if (request.dteType() == 61) {
            int codRef = request.refCodRef() != null ? request.refCodRef() : 1;
            if (codRef == 1 && dteDocumentRepository.existsByDteTypeAndRefDteTypeAndRefFolioAndRefCodRef(
                    61, request.refDteType(), request.refFolio(), 1)) {
                throw new IllegalStateException(
                        "Ya existe una Nota de Crédito (DTE 61) que anula el DTE tipo "
                                + request.refDteType() + " folio " + request.refFolio());
            }
            referencedOriginal = dteDocumentRepository.findByDteTypeAndFolio(request.refDteType(), request.refFolio());
            LocalDate refDate = request.refDate() != null
                    ? request.refDate()
                    : referencedOriginal.map(d -> d.getEmittedAt() != null ? d.getEmittedAt().toLocalDate() : LocalDate.now())
                            .orElse(LocalDate.now());
            String refReason = (request.refReason() != null && !request.refReason().isBlank())
                    ? request.refReason().trim()
                    : "Anulación de documento tributario";
            referenceData = new DteXmlBuilder.ReferenceData(
                    request.refDteType(),
                    request.refFolio(),
                    refDate,
                    codRef,
                    refReason
            );
        }

        String rutReceptor = (request.rutReceptor() != null && !request.rutReceptor().isBlank())
                ? request.rutReceptor().trim().toUpperCase()
                : referencedOriginal.map(DteDocument::getRutReceptor).orElse(DEFAULT_BOLETA_RUT);
        String razonSocialReceptor = (request.razonSocialReceptor() != null && !request.razonSocialReceptor().isBlank())
                ? request.razonSocialReceptor().trim()
                : referencedOriginal.map(DteDocument::getRazonSocialReceptor).orElse(DEFAULT_BOLETA_NAME);

        List<CafFolio> availableCafs = cafFolioRepository.findActiveForUpdate(request.dteType());
        if (availableCafs.isEmpty()) {
            throw new IllegalStateException("No existen folios CAF disponibles para DTE tipo " + request.dteType());
        }
        CafFolio caf = availableCafs.getFirst();
        long folio = caf.allocateNextFolio();
        cafFolioRepository.save(caf);

        DteXmlBuilder.BuiltDteXml builtXml = xmlBuilder.build(
                request, folio, siiProperties, rutReceptor, razonSocialReceptor, referenceData
        );

        DteDocument document = DteDocument.builder()
                .saleId(request.saleId())
                .dteType(request.dteType())
                .folio(folio)
                .rutEmisor(siiProperties.rutEmisor())
                .rutReceptor(rutReceptor)
                .razonSocialReceptor(razonSocialReceptor)
                .montoNeto(request.montoNeto())
                .montoIva(request.montoIva())
                .montoTotal(request.montoTotal())
                .refDteType(referenceData != null ? referenceData.refDteType() : null)
                .refFolio(referenceData != null ? referenceData.refFolio() : null)
                .refDate(referenceData != null ? referenceData.refDate() : null)
                .refCodRef(referenceData != null ? referenceData.refCodRef() : null)
                .refReason(referenceData != null ? referenceData.refReason() : null)
                .siiStatus(DteStatus.GENERATED)
                .xmlContent(builtXml.xmlContent())
                .tedXml(builtXml.tedXml())
                .emittedBy(emittedBy)
                .build();

        SiiGatewayAdapter.SiiSubmissionResult submission = siiGatewayAdapter.submitDte(document, builtXml.xmlContent());
        document.setSiiTrackId(submission.trackId());
        document.setSiiStatus(submission.status());
        document.setSiiGlosa(submission.glosa());

        DteDocument saved = dteDocumentRepository.save(document);
        log.info("DTE emitido id={} tipo={} folio={} saleId={} refType={} refFolio={} status={} trackId={}",
                saved.getId(), saved.getDteType(), saved.getFolio(), saved.getSaleId(),
                saved.getRefDteType(), saved.getRefFolio(), saved.getSiiStatus(), saved.getSiiTrackId());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public DteDocumentResponse findById(Long id) {
        DteDocument doc = dteDocumentRepository.findById(id)
                .orElseThrow(() -> new DteNotFoundException("Documento DTE no encontrado con id: " + id));
        return toResponse(doc);
    }

    @Transactional(readOnly = true)
    public String getXmlById(Long id) {
        DteDocument doc = dteDocumentRepository.findById(id)
                .orElseThrow(() -> new DteNotFoundException("Documento DTE no encontrado con id: " + id));
        return doc.getXmlContent();
    }

    @Transactional(readOnly = true)
    public DteDocumentResponse findBySaleId(Long saleId) {
        DteDocument doc = dteDocumentRepository.findFirstBySaleIdOrderByEmittedAtAsc(saleId)
                .orElseThrow(() -> new DteNotFoundException("No existe documento DTE asociado a la venta id: " + saleId));
        return toResponse(doc);
    }

    @Transactional(readOnly = true)
    public List<DteDocumentResponse> findAllBySaleId(Long saleId) {
        return dteDocumentRepository.findAllBySaleIdOrderByEmittedAtAsc(saleId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DteDocumentResponse> findAll(Integer dteType, DteStatus status) {
        List<DteDocument> docs;
        if (dteType != null) {
            docs = dteDocumentRepository.findByDteTypeOrderByEmittedAtDesc(dteType);
        } else if (status != null) {
            docs = dteDocumentRepository.findBySiiStatusOrderByEmittedAtDesc(status);
        } else {
            docs = dteDocumentRepository.findAllByOrderByEmittedAtDesc();
        }
        return docs.stream().map(this::toResponse).toList();
    }

    @Transactional
    public DteDocumentResponse checkStatus(Long id) {
        DteDocument doc = dteDocumentRepository.findById(id)
                .orElseThrow(() -> new DteNotFoundException("Documento DTE no encontrado con id: " + id));
        SiiGatewayAdapter.SiiStatusResult result = siiGatewayAdapter.queryStatus(doc.getSiiTrackId());
        doc.setSiiStatus(result.status());
        doc.setSiiGlosa(result.glosa());
        return toResponse(dteDocumentRepository.save(doc));
    }

    @Transactional(readOnly = true)
    public List<CafFolioResponse> listCafRanges() {
        return cafFolioRepository.findAllByOrderByDteTypeAscRangeStartAsc().stream()
                .map(this::toCafResponse)
                .toList();
    }

    @Transactional
    public CafFolioResponse loadCafRange(CafFolioRequest request) {
        if (!SUPPORTED_TYPES.contains(request.dteType())) {
            throw new IllegalArgumentException("Tipo de DTE no soportado: " + request.dteType() + " (use 39, 33 o 61)");
        }
        if (request.rangeEnd() < request.rangeStart()) {
            throw new IllegalArgumentException("El folio final no puede ser menor que el folio inicial");
        }
        String env = (request.environment() != null && !request.environment().isBlank())
                ? request.environment().trim().toUpperCase()
                : "CERTIFICACION";

        CafFolio caf = CafFolio.builder()
                .dteType(request.dteType())
                .rangeStart(request.rangeStart())
                .rangeEnd(request.rangeEnd())
                .currentFolio(request.rangeStart() - 1)
                .environment(env)
                .active(Boolean.TRUE)
                .build();

        CafFolio saved = cafFolioRepository.save(caf);
        log.info("Nuevo rango CAF cargado tipo={} rango={}-{} env={}",
                saved.getDteType(), saved.getRangeStart(), saved.getRangeEnd(), saved.getEnvironment());
        return toCafResponse(saved);
    }

    private void validateRequest(EmitDteRequest request) {
        if (!SUPPORTED_TYPES.contains(request.dteType())) {
            throw new IllegalArgumentException("Tipo de DTE no soportado: " + request.dteType() + " (use 39=Boleta, 33=Factura, 61=Nota de Crédito)");
        }
        if (request.dteType() == 33) {
            if (request.rutReceptor() == null || request.rutReceptor().isBlank()) {
                throw new IllegalArgumentException("Para emitir Factura Electrónica (DTE 33) el RUT del receptor es obligatorio");
            }
            if (request.razonSocialReceptor() == null || request.razonSocialReceptor().isBlank()) {
                throw new IllegalArgumentException("Para emitir Factura Electrónica (DTE 33) la razón social del receptor es obligatoria");
            }
        }
        if (request.dteType() == 61) {
            if (request.refDteType() == null || !REFERENCED_TYPES.contains(request.refDteType())) {
                throw new IllegalArgumentException("Para emitir Nota de Crédito (DTE 61) debe indicar el tipo de DTE referenciado (39=Boleta o 33=Factura)");
            }
            if (request.refFolio() == null || request.refFolio() <= 0) {
                throw new IllegalArgumentException("Para emitir Nota de Crédito (DTE 61) el folio del documento referenciado es obligatorio");
            }
            if (request.refCodRef() != null && !VALID_COD_REF.contains(request.refCodRef())) {
                throw new IllegalArgumentException("Código de referencia SII inválido (use 1=Anula, 2=Corrige texto, 3=Corrige montos)");
            }
        }
    }

    private String resolveDteName(Integer dteType) {
        return switch (dteType) {
            case 39 -> "Boleta Electrónica";
            case 33 -> "Factura Electrónica";
            case 61 -> "Nota de Crédito Electrónica";
            default -> "DTE " + dteType;
        };
    }

    private DteDocumentResponse toResponse(DteDocument doc) {
        return new DteDocumentResponse(
                doc.getId(),
                doc.getSaleId(),
                doc.getDteType(),
                resolveDteName(doc.getDteType()),
                doc.getFolio(),
                doc.getRutEmisor(),
                doc.getRutReceptor(),
                doc.getRazonSocialReceptor(),
                doc.getMontoNeto(),
                doc.getMontoIva(),
                doc.getMontoTotal(),
                doc.getSiiTrackId(),
                doc.getSiiStatus(),
                doc.getSiiGlosa(),
                doc.getEmittedAt(),
                doc.getRefDteType(),
                doc.getRefFolio(),
                doc.getRefDate(),
                doc.getRefCodRef(),
                doc.getRefReason()
        );
    }

    private CafFolioResponse toCafResponse(CafFolio caf) {
        return new CafFolioResponse(
                caf.getId(),
                caf.getDteType(),
                resolveDteName(caf.getDteType()),
                caf.getRangeStart(),
                caf.getRangeEnd(),
                caf.getCurrentFolio(),
                caf.remainingFolios(),
                caf.getEnvironment(),
                caf.getActive(),
                caf.getLoadedAt()
        );
    }
}
