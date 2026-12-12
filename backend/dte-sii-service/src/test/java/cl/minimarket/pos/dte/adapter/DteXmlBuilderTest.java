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
}
