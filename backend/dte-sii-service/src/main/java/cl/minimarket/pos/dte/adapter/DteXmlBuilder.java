package cl.minimarket.pos.dte.adapter;

import cl.minimarket.pos.dte.dto.EmitDteRequest;
import cl.minimarket.pos.dte.model.CafFolio;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;

/**
 * Construye el XML estándar DTE SII Chile (Boleta Electrónica Tipo 39, Factura Electrónica Tipo 33,
 * Nota de Crédito Tipo 61) junto con su nodo TED (Timbre Electrónico de DTE).
 *
 * - Si el rango CAF posee XML oficial (<CAF> + <RSASK>), embebe <CAF> en <DD> y firma <FRMT> con SHA1withRSA real.
 * - Si SiiProperties configura un certificado digital PKCS#12 (.pfx/.p12), aplica firma digital XMLDSig
 *   tanto al <Documento> como al sobre <EnvioDTE><SetDTE>.
 */
@Component
public class DteXmlBuilder {

    private final SiiXmlSigner xmlSigner;

    public DteXmlBuilder() {
        this(new SiiXmlSigner());
    }

    @Autowired
    public DteXmlBuilder(SiiXmlSigner xmlSigner) {
        this.xmlSigner = xmlSigner;
    }

    public BuiltDteXml build(
            EmitDteRequest request,
            long folio,
            SiiProperties emitter,
            String rutReceptor,
            String razonSocialReceptor
    ) {
        ReferenceData ref = (request.refDteType() != null && request.refFolio() != null)
                ? new ReferenceData(
                        request.refDteType(),
                        request.refFolio(),
                        request.refDate() != null ? request.refDate() : LocalDate.now(),
                        request.refCodRef() != null ? request.refCodRef() : 1,
                        (request.refReason() != null && !request.refReason().isBlank())
                                ? request.refReason().trim()
                                : "Anulación de documento tributario")
                : null;
        return build(request, folio, emitter, rutReceptor, razonSocialReceptor, ref, null);
    }

    public BuiltDteXml build(
            EmitDteRequest request,
            long folio,
            SiiProperties emitter,
            String rutReceptor,
            String razonSocialReceptor,
            ReferenceData reference
    ) {
        return build(request, folio, emitter, rutReceptor, razonSocialReceptor, reference, null);
    }

    public BuiltDteXml build(
            EmitDteRequest request,
            long folio,
            SiiProperties emitter,
            String rutReceptor,
            String razonSocialReceptor,
            ReferenceData reference,
            CafFolio cafFolio
    ) {
        String docId = "T" + request.dteType() + "F" + folio;
        String today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE);
        String timestamp = OffsetDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        String firstItem = request.items().getFirst().name();
        if (firstItem.length() > 40) {
            firstItem = firstItem.substring(0, 40);
        }

        String montoNeto = request.montoNeto().setScale(0, RoundingMode.HALF_UP).toPlainString();
        String montoIva = request.montoIva().setScale(0, RoundingMode.HALF_UP).toPlainString();
        String montoTotal = request.montoTotal().setScale(0, RoundingMode.HALF_UP).toPlainString();

        boolean hasRealCaf = cafFolio != null
                && Boolean.TRUE.equals(cafFolio.getHasCafXml())
                && cafFolio.getCafXml() != null && !cafFolio.getCafXml().isBlank()
                && cafFolio.getPrivateKeyPem() != null && !cafFolio.getPrivateKeyPem().isBlank();

        StringBuilder ddBuilder = new StringBuilder();
        ddBuilder.append("<DD>")
                .append("<RE>").append(escapeXml(emitter.rutEmisor())).append("</RE>")
                .append("<TD>").append(request.dteType()).append("</TD>")
                .append("<F>").append(folio).append("</F>")
                .append("<FE>").append(today).append("</FE>")
                .append("<RR>").append(escapeXml(rutReceptor)).append("</RR>")
                .append("<RSR>").append(escapeXml(razonSocialReceptor)).append("</RSR>")
                .append("<MNT>").append(montoTotal).append("</MNT>")
                .append("<IT1>").append(escapeXml(firstItem)).append("</IT1>");
        if (hasRealCaf) {
            ddBuilder.append(cafFolio.getCafXml().trim());
        }
        ddBuilder.append("<TSTED>").append(timestamp).append("</TSTED>")
                .append("</DD>");

        String dd = ddBuilder.toString();
        String signature = hasRealCaf
                ? xmlSigner.signTedDd(dd, cafFolio.getPrivateKeyPem())
                : computeFallbackDigestSignature(dd);

        String tedXml = "<TED version=\"1.0\">" + dd
                + "<FRMT algoritmo=\"SHA1withRSA\">" + signature + "</FRMT>"
                + "</TED>";

        StringBuilder detalles = new StringBuilder();
        int line = 1;
        for (EmitDteRequest.Item item : request.items()) {
            detalles.append("      <Detalle>\n")
                    .append("        <NroLinDet>").append(line++).append("</NroLinDet>\n")
                    .append("        <NmbItem>").append(escapeXml(item.name())).append("</NmbItem>\n")
                    .append("        <QtyItem>").append(item.quantity().stripTrailingZeros().toPlainString()).append("</QtyItem>\n")
                    .append("        <PrcItem>").append(item.unitPrice().setScale(0, RoundingMode.HALF_UP).toPlainString()).append("</PrcItem>\n")
                    .append("        <MontoItem>").append(item.lineTotal().setScale(0, RoundingMode.HALF_UP).toPlainString()).append("</MontoItem>\n")
                    .append("      </Detalle>\n");
        }

        StringBuilder referenciaXml = new StringBuilder();
        if (reference != null) {
            String refDate = (reference.refDate() != null ? reference.refDate() : LocalDate.now())
                    .format(DateTimeFormatter.ISO_LOCAL_DATE);
            referenciaXml.append("    <Referencia>\n")
                    .append("      <NroLinRef>1</NroLinRef>\n")
                    .append("      <TpoDocRef>").append(reference.refDteType()).append("</TpoDocRef>\n")
                    .append("      <FolioRef>").append(reference.refFolio()).append("</FolioRef>\n")
                    .append("      <FchRef>").append(refDate).append("</FchRef>\n")
                    .append("      <CodRef>").append(reference.refCodRef()).append("</CodRef>\n")
                    .append("      <RazonRef>").append(escapeXml(reference.refReason())).append("</RazonRef>\n")
                    .append("    </Referencia>\n");
        }

        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"ISO-8859-1\"?>\n")
                .append("<DTE xmlns=\"http://www.sii.cl/SiiDte\" version=\"1.0\">\n")
                .append("  <Documento ID=\"").append(docId).append("\">\n")
                .append("    <Encabezado>\n")
                .append("      <IdDoc>\n")
                .append("        <TipoDTE>").append(request.dteType()).append("</TipoDTE>\n")
                .append("        <Folio>").append(folio).append("</Folio>\n")
                .append("        <FchEmis>").append(today).append("</FchEmis>\n")
                .append("      </IdDoc>\n")
                .append("      <Emisor>\n")
                .append("        <RUTEmisor>").append(escapeXml(emitter.rutEmisor())).append("</RUTEmisor>\n")
                .append("        <RznSoc>").append(escapeXml(emitter.razonSocial())).append("</RznSoc>\n")
                .append("        <GiroEmis>").append(escapeXml(emitter.giro())).append("</GiroEmis>\n")
                .append("        <Acteco>").append(escapeXml(emitter.acteco())).append("</Acteco>\n")
                .append("        <DirOrigen>").append(escapeXml(emitter.dirOrigen())).append("</DirOrigen>\n")
                .append("        <CmnaOrigen>").append(escapeXml(emitter.cmnaOrigen())).append("</CmnaOrigen>\n")
                .append("      </Emisor>\n")
                .append("      <Receptor>\n")
                .append("        <RUTRecep>").append(escapeXml(rutReceptor)).append("</RUTRecep>\n")
                .append("        <RznSocRecep>").append(escapeXml(razonSocialReceptor)).append("</RznSocRecep>\n");
        if (request.giroReceptor() != null && !request.giroReceptor().isBlank()) {
            xml.append("        <GiroRecep>").append(escapeXml(request.giroReceptor())).append("</GiroRecep>\n");
        }
        if (request.dirReceptor() != null && !request.dirReceptor().isBlank()) {
            xml.append("        <DirRecep>").append(escapeXml(request.dirReceptor())).append("</DirRecep>\n");
        }
        if (request.cmnaReceptor() != null && !request.cmnaReceptor().isBlank()) {
            xml.append("        <CmnaRecep>").append(escapeXml(request.cmnaReceptor())).append("</CmnaRecep>\n");
        }
        xml.append("      </Receptor>\n")
                .append("      <Totales>\n")
                .append("        <MntNeto>").append(montoNeto).append("</MntNeto>\n")
                .append("        <TasaIVA>19</TasaIVA>\n")
                .append("        <IVA>").append(montoIva).append("</IVA>\n")
                .append("        <MntTotal>").append(montoTotal).append("</MntTotal>\n")
                .append("      </Totales>\n")
                .append("    </Encabezado>\n")
                .append(detalles)
                .append(referenciaXml)
                .append("    ").append(tedXml).append("\n")
                .append("    <TmstFirma>").append(timestamp).append("</TmstFirma>\n")
                .append("  </Documento>\n")
                .append("</DTE>\n");

        String finalXml = xml.toString();
        String envioDteXml = null;
        boolean signed = false;

        if (emitter.hasCertificateConfigured()) {
            finalXml = xmlSigner.signDteDocumento(finalXml, docId, emitter);
            envioDteXml = xmlSigner.buildAndSignEnvioDte(finalXml, request.dteType(), rutReceptor, emitter);
            signed = true;
        }

        return new BuiltDteXml(finalXml, tedXml, envioDteXml, signed);
    }

    private String computeFallbackDigestSignature(String dd) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(dd.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("Error calculando firma TED", ex);
        }
    }

    private String escapeXml(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    public record BuiltDteXml(String xmlContent, String tedXml, String envioDteXml, boolean signed) {
        public BuiltDteXml(String xmlContent, String tedXml) {
            this(xmlContent, tedXml, null, false);
        }
    }

    public record ReferenceData(
            Integer refDteType,
            Long refFolio,
            LocalDate refDate,
            Integer refCodRef,
            String refReason
    ) {
    }
}
