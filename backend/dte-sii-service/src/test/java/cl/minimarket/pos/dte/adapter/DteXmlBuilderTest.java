package cl.minimarket.pos.dte.adapter;

import cl.minimarket.pos.dte.dto.EmitDteRequest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DteXmlBuilderTest {

    private final DteXmlBuilder builder = new DteXmlBuilder();

    @Test
    void build_generatesValidSiiBoletaXmlWithTed() {
        SiiProperties props = new SiiProperties(
                "mock", "76123456-7", "MINIMARKET ERP SPA", "ALIMENTOS", "471100",
                "AV PROVIDENCIA 1234", "PROVIDENCIA", "https://maullin.sii.cl", ""
        );
        EmitDteRequest request = new EmitDteRequest(
                10L, 39, null, null, null, null, null,
                new BigDecimal("1681"), new BigDecimal("319"), new BigDecimal("2000"),
                List.of(new EmitDteRequest.Item("Bebida Cola 350ml", new BigDecimal("2"), new BigDecimal("1000"), new BigDecimal("2000")))
        );

        DteXmlBuilder.BuiltDteXml result = builder.build(request, 1L, props, "66666666-6", "CONSUMIDOR FINAL");

        assertThat(result.xmlContent()).contains("<TipoDTE>39</TipoDTE>");
        assertThat(result.xmlContent()).contains("<Folio>1</Folio>");
        assertThat(result.xmlContent()).contains("<MntTotal>2000</MntTotal>");
        assertThat(result.xmlContent()).contains("<TED version=\"1.0\">");
        assertThat(result.tedXml()).contains("<FRMT algoritmo=\"SHA1withRSA\">");
    }

    @Test
    void build_generatesCreditNote61WithReferenciaNode() {
        SiiProperties props = new SiiProperties(
                "mock", "76123456-7", "MINIMARKET ERP SPA", "ALIMENTOS", "471100",
                "AV PROVIDENCIA 1234", "PROVIDENCIA", "https://maullin.sii.cl", ""
        );
        EmitDteRequest request = new EmitDteRequest(
                10L, 61, "66666666-6", "CONSUMIDOR FINAL", null, null, null,
                new BigDecimal("1681"), new BigDecimal("319"), new BigDecimal("2000"),
                List.of(new EmitDteRequest.Item("Bebida Cola 350ml", new BigDecimal("2"), new BigDecimal("1000"), new BigDecimal("2000"))),
                39, 15L, java.time.LocalDate.of(2026, 12, 12), 1, "Anulación de venta POS"
        );

        DteXmlBuilder.BuiltDteXml result = builder.build(request, 1L, props, "66666666-6", "CONSUMIDOR FINAL");

        assertThat(result.xmlContent()).contains("<TipoDTE>61</TipoDTE>");
        assertThat(result.xmlContent()).contains("<Referencia>");
        assertThat(result.xmlContent()).contains("<TpoDocRef>39</TpoDocRef>");
        assertThat(result.xmlContent()).contains("<FolioRef>15</FolioRef>");
        assertThat(result.xmlContent()).contains("<CodRef>1</CodRef>");
        assertThat(result.xmlContent()).contains("<RazonRef>Anulación de venta POS</RazonRef>");
    }
}
