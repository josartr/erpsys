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

    @Test
    void parse_supportsIso88591WithAccentsAndEnye() {
        String isoXml = """
                <?xml version="1.0" encoding="ISO-8859-1"?>
                <DTE xmlns="http://www.sii.cl/SiiDte" version="1.0">
                  <Documento ID="F881">
                    <Encabezado>
                      <IdDoc>
                        <TipoDTE>33</TipoDTE>
                        <Folio>881</Folio>
                        <FchEmis>2026-12-11</FchEmis>
                      </IdDoc>
                      <Emisor>
                        <RUTEmisor>77112233-4</RUTEmisor>
                        <RznSoc>Viña y Piñón Ñuble Ltda.</RznSoc>
                      </Emisor>
                      <Totales>
                        <MntNeto>10000</MntNeto>
                        <IVA>1900</IVA>
                        <MntTotal>11900</MntTotal>
                      </Totales>
                    </Encabezado>
                    <Detalle>
                      <NroLinDet>1</NroLinDet>
                      <NmbItem>Café Molido Edición Española</NmbItem>
                      <QtyItem>2</QtyItem>
                      <PrcItem>5000</PrcItem>
                      <MontoItem>10000</MontoItem>
                    </Detalle>
                  </Documento>
                </DTE>
                """;

        byte[] isoBytes = isoXml.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        ParsedSupplierInvoice parsed = parser.parse(isoBytes);

        assertThat(parsed.supplierName()).isEqualTo("Viña y Piñón Ñuble Ltda.");
        assertThat(parsed.lines().get(0).itemName()).isEqualTo("Café Molido Edición Española");
        assertThat(parsed.lines().get(0).unitCost()).isEqualByComparingTo("5000.00");
    }

    @Test
    void parse_prioritizesEan13ComputesRealNetUnitCostAfterDiscountAndDetectsExempt() {
        String xml = """
                <DTE xmlns="http://www.sii.cl/SiiDte" version="1.0">
                  <Documento ID="F990">
                    <Encabezado>
                      <IdDoc>
                        <TipoDTE>33</TipoDTE>
                        <Folio>990</Folio>
                        <FchEmis>2026-12-12</FchEmis>
                      </IdDoc>
                      <Emisor>
                        <RUTEmisor>76543210-k</RUTEmisor>
                        <RznSoc>Mayorista Sur SpA</RznSoc>
                      </Emisor>
                      <Totales>
                        <MntNeto>9000</MntNeto>
                        <IVA>1710</IVA>
                        <MntTotal>13210</MntTotal>
                      </Totales>
                    </Encabezado>
                    <Detalle>
                      <NroLinDet>1</NroLinDet>
                      <CdgItem>
                        <TpoCodigo>INT1</TpoCodigo>
                        <VlrCodigo>PROV-001</VlrCodigo>
                      </CdgItem>
                      <CdgItem>
                        <TpoCodigo>EAN13</TpoCodigo>
                        <VlrCodigo>7801610009999</VlrCodigo>
                      </CdgItem>
                      <NmbItem>Pack Bebida 10u</NmbItem>
                      <QtyItem>10</QtyItem>
                      <PrcItem>1000</PrcItem>
                      <DescuentoPct>10</DescuentoPct>
                      <DescuentoMonto>1000</DescuentoMonto>
                      <MontoItem>9000</MontoItem>
                    </Detalle>
                    <Detalle>
                      <NroLinDet>2</NroLinDet>
                      <IndExe>1</IndExe>
                      <CdgItem>
                        <TpoCodigo>INT1</TpoCodigo>
                        <VlrCodigo>SERV-FLETE</VlrCodigo>
                      </CdgItem>
                      <NmbItem>Flete Exento</NmbItem>
                      <MontoItem>2500</MontoItem>
                    </Detalle>
                  </Documento>
                </DTE>
                """;

        ParsedSupplierInvoice parsed = parser.parse(xml);

        assertThat(parsed.supplierRut()).isEqualTo("76543210-K");
        assertThat(parsed.lines()).hasSize(2);

        ParsedSupplierInvoice.ParsedLine line1 = parsed.lines().get(0);
        assertThat(line1.itemCode()).isEqualTo("7801610009999");
        assertThat(line1.itemCodeType()).isEqualTo("EAN13");
        assertThat(line1.listPrice()).isEqualByComparingTo("1000");
        assertThat(line1.discountPct()).isEqualByComparingTo("10");
        assertThat(line1.discountAmount()).isEqualByComparingTo("1000");
        // Costo unitario real = MontoItem(9000) / QtyItem(10) = 900.00 (no PrcItem 1000)
        assertThat(line1.unitCost()).isEqualByComparingTo("900.00");
        assertThat(line1.exempt()).isFalse();

        ParsedSupplierInvoice.ParsedLine line2 = parsed.lines().get(1);
        assertThat(line2.itemCode()).isEqualTo("SERV-FLETE");
        assertThat(line2.itemCodeType()).isEqualTo("INT1");
        assertThat(line2.quantity()).isEqualByComparingTo("1");
        assertThat(line2.unitCost()).isEqualByComparingTo("2500.00");
        assertThat(line2.exempt()).isTrue();
    }

    @Test
    void parseAll_extractsMultipleDocumentsFromEnvioDte() {
        String multiDte = """
                <?xml version="1.0" encoding="ISO-8859-1"?>
                <EnvioDTE xmlns="http://www.sii.cl/SiiDte" version="1.0">
                  <SetDTE ID="Set1">
                    <DTE version="1.0">
                      <Documento ID="F101">
                        <Encabezado>
                          <IdDoc><TipoDTE>33</TipoDTE><Folio>101</Folio><FchEmis>2026-12-10</FchEmis></IdDoc>
                          <Emisor><RUTEmisor>76111111-1</RUTEmisor><RznSoc>Proveedor Uno</RznSoc></Emisor>
                          <Totales><MntNeto>1000</MntNeto><IVA>190</IVA><MntTotal>1190</MntTotal></Totales>
                        </Encabezado>
                        <Detalle><NroLinDet>1</NroLinDet><NmbItem>Item 1</NmbItem><QtyItem>1</QtyItem><MontoItem>1000</MontoItem></Detalle>
                      </Documento>
                    </DTE>
                    <DTE version="1.0">
                      <Documento ID="F102">
                        <Encabezado>
                          <IdDoc><TipoDTE>34</TipoDTE><Folio>102</Folio><FchEmis>2026-12-11</FchEmis></IdDoc>
                          <Emisor><RUTEmisor>76222222-2</RUTEmisor><RznSoc>Proveedor Dos</RznSoc></Emisor>
                          <Totales><MntTotal>5000</MntTotal></Totales>
                        </Encabezado>
                        <Detalle><NroLinDet>1</NroLinDet><NmbItem>Servicio Exento</NmbItem><QtyItem>2</QtyItem><MontoItem>5000</MontoItem></Detalle>
                      </Documento>
                    </DTE>
                  </SetDTE>
                </EnvioDTE>
                """;

        var docs = parser.parseAll(multiDte.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));

        assertThat(docs).hasSize(2);
        assertThat(docs.get(0).folio()).isEqualTo(101L);
        assertThat(docs.get(0).lines().get(0).exempt()).isFalse();
        assertThat(docs.get(1).folio()).isEqualTo(102L);
        assertThat(docs.get(1).dteType()).isEqualTo(34);
        assertThat(docs.get(1).lines().get(0).exempt()).isTrue();
        assertThat(docs.get(1).lines().get(0).unitCost()).isEqualByComparingTo("2500.00");
    }
}
