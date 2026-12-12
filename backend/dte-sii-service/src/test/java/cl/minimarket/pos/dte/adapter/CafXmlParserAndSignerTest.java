package cl.minimarket.pos.dte.adapter;

import cl.minimarket.pos.dte.dto.EmitDteRequest;
import cl.minimarket.pos.dte.model.CafFolio;
import cl.minimarket.pos.dte.model.DteDocument;
import cl.minimarket.pos.dte.model.DteStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class CafXmlParserAndSignerTest {

    private final CafXmlParser cafXmlParser = new CafXmlParser();
    private final SiiXmlSigner xmlSigner = new SiiXmlSigner();
    private final DteXmlBuilder dteXmlBuilder = new DteXmlBuilder(xmlSigner);

    @Test
    void parseCafXml_andSignTedWithRealRsaKey() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair kp = kpg.generateKeyPair();

        String pkcs8Pem = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                        .encodeToString(kp.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----";

        String cafXml = """
                <?xml version="1.0" encoding="ISO-8859-1"?>
                <AUTORIZACION>
                  <CAF version="1.0">
                    <DA>
                      <RE>76123456-7</RE>
                      <RS>MINIMARKET ERP CHILE SPA</RS>
                      <TD>39</TD>
                      <RNG><D>101</D><H>200</H></RNG>
                      <FA>2026-12-12</FA>
                      <RSAPK><M>TESTMOD</M><E>AQAB</E></RSAPK>
                      <IDK>100</IDK>
                    </DA>
                    <FRMA algoritmo="SHA1withRSA">DEMOFRMA==</FRMA>
                  </CAF>
                  <RSASK>%s</RSASK>
                </AUTORIZACION>
                """.formatted(pkcs8Pem);

        CafXmlParser.ParsedCaf parsed = cafXmlParser.parse(cafXml.getBytes(StandardCharsets.ISO_8859_1));

        assertThat(parsed.rutEmisor()).isEqualTo("76123456-7");
        assertThat(parsed.dteType()).isEqualTo(39);
        assertThat(parsed.rangeStart()).isEqualTo(101L);
        assertThat(parsed.rangeEnd()).isEqualTo(200L);
        assertThat(parsed.authorizationDate()).isEqualTo(LocalDate.of(2026, 12, 12));
        assertThat(parsed.cafNodeXml()).contains("<CAF version=\"1.0\">");

        CafFolio cafFolio = CafFolio.builder()
                .dteType(parsed.dteType())
                .rangeStart(parsed.rangeStart())
                .rangeEnd(parsed.rangeEnd())
                .currentFolio(100L)
                .cafXml(parsed.cafNodeXml())
                .privateKeyPem(parsed.privateKeyPem())
                .hasCafXml(true)
                .build();

        SiiProperties props = new SiiProperties(
                "mock", "76123456-7", "MINIMARKET ERP CHILE SPA", "ALIMENTOS", "471100",
                "AV PROVIDENCIA 1234", "PROVIDENCIA", "https://maullin.sii.cl", ""
        );
        EmitDteRequest req = new EmitDteRequest(
                10L, 39, null, null, null, null, null,
                new BigDecimal("840"), new BigDecimal("160"), new BigDecimal("1000"),
                List.of(new EmitDteRequest.Item("Bebida Cola", BigDecimal.ONE, new BigDecimal("1000"), new BigDecimal("1000")))
        );

        DteXmlBuilder.BuiltDteXml built = dteXmlBuilder.build(req, 101L, props, "66666666-6", "CONSUMIDOR FINAL", null, cafFolio);

        assertThat(built.tedXml()).contains("<CAF version=\"1.0\">");
        assertThat(built.signed()).isFalse();

        // Cryptographically verify the RSA-SHA1 signature inside <FRMT> using the matching RSA public key
        String dd = built.tedXml().substring(built.tedXml().indexOf("<DD>"), built.tedXml().indexOf("</DD>") + 5);
        String frmtTag = "<FRMT algoritmo=\"SHA1withRSA\">";
        String sigBase64 = built.tedXml().substring(
                built.tedXml().indexOf(frmtTag) + frmtTag.length(),
                built.tedXml().indexOf("</FRMT>")
        );
        Signature verifier = Signature.getInstance("SHA1withRSA");
        verifier.initVerify(kp.getPublic());
        verifier.update(dd.getBytes(StandardCharsets.ISO_8859_1));
        assertThat(verifier.verify(Base64.getDecoder().decode(sigBase64))).isTrue();
    }

    @Test
    void parseCafXml_rejectsXxeDoctype() {
        String xxeXml = """
                <?xml version="1.0"?>
                <!DOCTYPE foo [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
                <AUTORIZACION><CAF><DA><RE>&xxe;</RE><TD>39</TD><RNG><D>1</D><H>10</H></RNG></DA></CAF></AUTORIZACION>
                """;
        assertThatThrownBy(() -> cafXmlParser.parse(xxeXml.getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void signDteAndEnvioDte_withRealPkcs12Certificate(@TempDir Path tempDir) throws Exception {
        // Generate real temporary PKCS#12 keystore via JDK keytool
        Path p12File = tempDir.resolve("test-sii-cert.p12");
        Process proc = new ProcessBuilder(
                "keytool", "-genkeypair",
                "-alias", "sii-test",
                "-keyalg", "RSA",
                "-keysize", "2048",
                "-sigalg", "SHA256withRSA",
                "-dname", "CN=Minimarket Test, O=Minimarket SpA, C=CL",
                "-validity", "365",
                "-storetype", "PKCS12",
                "-keystore", p12File.toString(),
                "-storepass", "secret123",
                "-keypass", "secret123"
        ).redirectErrorStream(true).start();
        int exit = proc.waitFor();
        assertThat(exit).isZero();

        SiiProperties props = new SiiProperties(
                "mock", "generic", "76123456-7", "MINIMARKET ERP CHILE SPA", "ALIMENTOS", "471100",
                "AV PROVIDENCIA 1234", "PROVIDENCIA", "https://maullin.sii.cl", "",
                p12File.toString(), "secret123", "sii-test", "76123456-7", "2026-01-01", 80
        );

        SiiXmlSigner.CertificateStatus status = xmlSigner.inspectCertificate(props);
        assertThat(status.configured()).isTrue();
        assertThat(status.validNow()).isTrue();
        assertThat(status.subject()).contains("Minimarket Test");

        EmitDteRequest req = new EmitDteRequest(
                99L, 33, "77112233-4", "CLIENTE SPA", null, null, null,
                new BigDecimal("8403"), new BigDecimal("1597"), new BigDecimal("10000"),
                List.of(new EmitDteRequest.Item("Caja Aceite", BigDecimal.ONE, new BigDecimal("10000"), new BigDecimal("10000")))
        );

        DteXmlBuilder.BuiltDteXml built = dteXmlBuilder.build(req, 5L, props, "77112233-4", "CLIENTE SPA", null, null);

        assertThat(built.signed()).isTrue();
        assertThat(built.xmlContent()).contains("<Signature");
        assertThat(built.xmlContent()).contains("<X509Certificate>");
        assertThat(built.envioDteXml()).contains("<EnvioDTE");
        assertThat(built.envioDteXml()).contains("<SetDTE ID=\"SetDoc\">");
        assertThat(built.envioDteXml()).contains("<NroResol>80</NroResol>");
        assertThat(built.envioDteXml()).contains("<Signature");
    }

    @Test
    void httpSiiGatewayAdapter_dispatchesToConfiguredProviderAndMapsStatuses() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        SiiProperties props = new SiiProperties(
                "http", "haulmer", "76123456-7", "MINIMARKET ERP CHILE SPA", "ALIMENTOS", "471100",
                "AV PROVIDENCIA 1234", "PROVIDENCIA", "https://dev-api.haulmer.com/v2/dte", "test-api-key",
                "", "", "", "76123456-7", "2026-01-01", 0
        );
        HttpSiiGatewayAdapter adapter = new HttpSiiGatewayAdapter(props, builder);

        server.expect(requestTo("https://dev-api.haulmer.com/v2/dte/document"))
                .andExpect(header("apikey", "test-api-key"))
                .andRespond(withSuccess("{\"trackId\":\"HAULMER-991\",\"estado\":\"ACEPTADO\",\"glosa\":\"DTE Recibido OK\"}", MediaType.APPLICATION_JSON));

        DteDocument doc = DteDocument.builder().dteType(39).folio(12L).rutEmisor("76123456-7").build();
        SiiGatewayAdapter.SiiSubmissionResult result = adapter.submitDte(doc, "<DTE/>");

        assertThat(result.trackId()).isEqualTo("HAULMER-991");
        assertThat(result.status()).isEqualTo(DteStatus.ACCEPTED);
        assertThat(result.glosa()).isEqualTo("DTE Recibido OK");
        assertThat(adapter.mapStatus("RCH", DteStatus.SENT)).isEqualTo(DteStatus.REJECTED);
        server.verify();
    }
}
