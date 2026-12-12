package cl.minimarket.pos.dte.service;

import cl.minimarket.pos.dte.adapter.DteXmlBuilder;
import cl.minimarket.pos.dte.adapter.SiiGatewayAdapter;
import cl.minimarket.pos.dte.adapter.SiiProperties;
import cl.minimarket.pos.dte.dto.DteDocumentResponse;
import cl.minimarket.pos.dte.dto.EmitDteRequest;
import cl.minimarket.pos.dte.model.CafFolio;
import cl.minimarket.pos.dte.model.DteDocument;
import cl.minimarket.pos.dte.model.DteStatus;
import cl.minimarket.pos.dte.repository.CafFolioRepository;
import cl.minimarket.pos.dte.repository.DteDocumentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DteEmissionServiceTest {

    @Mock
    private CafFolioRepository cafFolioRepository;

    @Mock
    private DteDocumentRepository dteDocumentRepository;

    @Mock
    private SiiGatewayAdapter siiGatewayAdapter;

    private DteEmissionService service;

    @BeforeEach
    void setUp() {
        SiiProperties props = new SiiProperties(
                "mock", "76123456-7", "MINIMARKET ERP SPA", "ALIMENTOS", "471100",
                "AV PROVIDENCIA 1234", "PROVIDENCIA", "https://maullin.sii.cl", ""
        );
        service = new DteEmissionService(cafFolioRepository, dteDocumentRepository, new DteXmlBuilder(), siiGatewayAdapter, props);
    }

    @Test
    void emit_allocatesCafFolioAndEmitsBoleta39() {
        CafFolio caf = CafFolio.builder().id(1L).dteType(39).rangeStart(1L).rangeEnd(100L).currentFolio(0L).active(true).build();
        when(cafFolioRepository.findActiveForUpdate(39)).thenReturn(List.of(caf));
        when(siiGatewayAdapter.submitDte(any(), anyString()))
                .thenReturn(new SiiGatewayAdapter.SiiSubmissionResult("TRACK-1", DteStatus.ACCEPTED, "OK"));
        when(dteDocumentRepository.save(any(DteDocument.class))).thenAnswer(inv -> {
            DteDocument d = inv.getArgument(0);
            d.setId(50L);
            return d;
        });

        EmitDteRequest request = new EmitDteRequest(
                10L, 39, null, null, null, null, null,
                new BigDecimal("840"), new BigDecimal("160"), new BigDecimal("1000"),
                List.of(new EmitDteRequest.Item("Bebida Cola", BigDecimal.ONE, new BigDecimal("1000"), new BigDecimal("1000")))
        );

        DteDocumentResponse response = service.emit(request, "cajero1@minimarket.cl");

        assertThat(response.id()).isEqualTo(50L);
        assertThat(response.folio()).isEqualTo(1L);
        assertThat(response.siiStatus()).isEqualTo(DteStatus.ACCEPTED);
        assertThat(response.rutReceptor()).isEqualTo("66666666-6");
        assertThat(caf.getCurrentFolio()).isEqualTo(1L);
    }

    @Test
    void emit_requiresReceptorRutForFactura33() {
        EmitDteRequest request = new EmitDteRequest(
                11L, 33, null, null, null, null, null,
                new BigDecimal("8400"), new BigDecimal("1596"), new BigDecimal("9996"),
                List.of(new EmitDteRequest.Item("Caja Bebidas", BigDecimal.ONE, new BigDecimal("9996"), new BigDecimal("9996")))
        );

        assertThatThrownBy(() -> service.emit(request, "admin@minimarket.cl"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("RUT del receptor");
    }
}
