package cl.minimarket.pos.inventory.service;

import cl.minimarket.pos.inventory.dto.ParsedSupplierInvoice;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SupplierXmlParserTest {

    private final SupplierXmlParser parser = new SupplierXmlParser();

    private static final String SAMPLE_DTE_33 = """
            <?xml version="1.0" encoding="UTF-8"?>
            <EnvioDTE xmlns="http://www.sii.cl/SiiDte" version="1.0">
              <SetDTE ID="SetDoc">
                <DTE version="1.0">
                  <Documento ID="F12345">
                    <Encabezado>
                      <IdDoc>
                        <TipoDTE>33</TipoDTE>
                        <Folio>12345</Folio>
                        <FchEmis>2026-12-10</FchEmis>
                      </IdDoc>
                      <Emisor>
                        <RUTEmisor>76543210-K</RUTEmisor>
                        <RznSoc>Distribuidora Alimentos Chile SpA</RznSoc>
                      </Emisor>
                      <Totales>
                        <MntNeto>45000</MntNeto>
                        <IVA>8550</IVA>
                        <MntTotal>53550</MntTotal>
                      </Totales>
                    </Encabezado>
                    <Detalle>
                      <NroLinDet>1</NroLinDet>
                      <CdgItem>
                        <TpoCodigo>EAN13</TpoCodigo>
                        <VlrCodigo>7801610001011</VlrCodigo>
                      </CdgItem>
                      <NmbItem>Bebida Cola Lata 350ml</NmbItem>
                      <QtyItem>48</QtyItem>
                      <PrcItem>620</PrcItem>
                      <MontoItem>29760</MontoItem>
                    </Detalle>
                    <Detalle>
                      <NroLinDet>2</NroLinDet>
                      <CdgItem>
                        <TpoCodigo>EAN13</TpoCodigo>
                        <VlrCodigo>7802222333444</VlrCodigo>
                      </CdgItem>
                      <NmbItem>Aceite Maravilla 1L</NmbItem>
                      <QtyItem>12</QtyItem>
                      <PrcItem>1270</PrcItem>
                      <MontoItem>15240</MontoItem>
                    </Detalle>
                  </Documento>
                </DTE>
              </SetDTE>
            </EnvioDTE>
            """;

    @Test
    void parse_extractsHeaderTotalsAndDetailLines() {
        ParsedSupplierInvoice parsed = parser.parse(SAMPLE_DTE_33);

        assertThat(parsed.dteType()).isEqualTo(33);
        assertThat(parsed.folio()).isEqualTo(12345L);
        assertThat(parsed.supplierRut()).isEqualTo("76543210-K");
        assertThat(parsed.supplierName()).isEqualTo("Distribuidora Alimentos Chile SpA");
        assertThat(parsed.totalAmount()).isEqualByComparingTo("53550");
        assertThat(parsed.lines()).hasSize(2);
        assertThat(parsed.lines().get(0).itemCode()).isEqualTo("7801610001011");
        assertThat(parsed.lines().get(0).quantity()).isEqualByComparingTo("48");
        assertThat(parsed.lines().get(1).itemName()).isEqualTo("Aceite Maravilla 1L");
    }

    @Test
    void parse_rejectsXxeDoctypeAttack() {
        String xxeXml = """
                <?xml version="1.0"?>
                <!DOCTYPE foo [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
                <DTE><Documento><IdDoc><Folio>1</Folio></IdDoc></Documento></DTE>
                """;

        assertThatThrownBy(() -> parser.parse(xxeXml))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
