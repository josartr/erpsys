package cl.minimarket.pos.dte.adapter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.crypto.dsig.CanonicalizationMethod;
import javax.xml.crypto.dsig.DigestMethod;
import javax.xml.crypto.dsig.Reference;
import javax.xml.crypto.dsig.SignatureMethod;
import javax.xml.crypto.dsig.SignedInfo;
import javax.xml.crypto.dsig.Transform;
import javax.xml.crypto.dsig.XMLSignature;
import javax.xml.crypto.dsig.XMLSignatureFactory;
import javax.xml.crypto.dsig.dom.DOMSignContext;
import javax.xml.crypto.dsig.keyinfo.KeyInfo;
import javax.xml.crypto.dsig.keyinfo.KeyInfoFactory;
import javax.xml.crypto.dsig.keyinfo.KeyValue;
import javax.xml.crypto.dsig.keyinfo.X509Data;
import javax.xml.crypto.dsig.spec.C14NMethodParameterSpec;
import javax.xml.crypto.dsig.spec.TransformParameterSpec;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.List;

/**
 * Motor criptográfico oficial para DTE SII Chile:
 * 1) Firma RSA-SHA1 del nodo <DD> del Timbre Electrónico (<TED>) usando <RSASK> del CAF .xml (PKCS#1 o PKCS#8).
 * 2) Firma digital XMLDSig (enveloped RSA-SHA1) con certificado PKCS#12 (.pfx / .p12) para <Documento> y <EnvioDTE>.
 */
@Slf4j
@Component
public class SiiXmlSigner {

    private static final byte[] PKCS8_RSA_ALGO_ID = new byte[]{
            0x30, 0x0d,
            0x06, 0x09, 0x2a, (byte) 0x86, 0x48, (byte) 0x86, (byte) 0xf7, 0x0d, 0x01, 0x01, 0x01,
            0x05, 0x00
    };

    /**
     * Firma el bloque <DD> del Timbre Electrónico (<TED>) usando SHA1withRSA con la clave privada <RSASK> del CAF.
     */
    public String signTedDd(String ddXml, String rsaPrivateKeyPem) {
        try {
            PrivateKey privateKey = parseRsaPrivateKey(rsaPrivateKeyPem);
            Signature signature = Signature.getInstance("SHA1withRSA");
            signature.initSign(privateKey);
            signature.update(ddXml.getBytes(StandardCharsets.ISO_8859_1));
            return Base64.getEncoder().encodeToString(signature.sign());
        } catch (Exception ex) {
            throw new IllegalArgumentException("Error firmando timbre TED con clave RSASK del CAF: " + ex.getMessage(), ex);
        }
    }

    /**
     * Parsea claves privadas RSA en formato PEM PKCS#8 (BEGIN PRIVATE KEY) o PKCS#1 (BEGIN RSA PRIVATE KEY, formato SII).
     */
    public PrivateKey parseRsaPrivateKey(String pem) {
        if (pem == null || pem.isBlank()) {
            throw new IllegalArgumentException("La clave privada RSA (RSASK) no puede estar vacía");
        }
        try {
            boolean isPkcs1 = pem.contains("BEGIN RSA PRIVATE KEY");
            String normalized = pem
                    .replace("-----BEGIN RSA PRIVATE KEY-----", "")
                    .replace("-----END RSA PRIVATE KEY-----", "")
                    .replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", "")
                    .replaceAll("\\s+", "");
            byte[] keyBytes = Base64.getDecoder().decode(normalized);
            byte[] pkcs8Bytes = isPkcs1 ? wrapPkcs1InPkcs8(keyBytes) : keyBytes;
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(pkcs8Bytes));
        } catch (Exception ex) {
            throw new IllegalArgumentException("Clave privada RSA inválida en CAF (<RSASK>): " + ex.getMessage(), ex);
        }
    }

    /**
     * Firma digitalmente el nodo <Documento ID="..."> dentro de un XML <DTE> usando XMLDSig con certificado .pfx/.p12.
     */
    public String signDteDocumento(String dteXml, String docId, SiiProperties props) {
        LoadedCertificate cert = loadCertificate(props);
        return signElementById(dteXml, "Documento", docId, cert.privateKey(), cert.certificate());
    }

    /**
     * Construye el sobre <EnvioDTE><SetDTE ID="SetDoc">...</SetDTE></EnvioDTE> y lo firma con XMLDSig.
     */
    public String buildAndSignEnvioDte(
            String signedDteXml,
            int dteType,
            String rutReceptor,
            SiiProperties props
    ) {
        LoadedCertificate cert = loadCertificate(props);
        String timestamp = OffsetDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        String rutEnvia = (props.rutEnvia() != null && !props.rutEnvia().isBlank())
                ? props.rutEnvia().trim()
                : props.rutEmisor();
        String fchResol = (props.fchResol() != null && !props.fchResol().isBlank())
                ? props.fchResol().trim()
                : "2026-01-01";
        int nroResol = props.nroResol() != null ? props.nroResol() : 0;

        // Strip XML prolog from inner DTE before embedding in SetDTE
        String innerDte = signedDteXml.replaceFirst("^<\\?xml[^>]*\\?>\\s*", "").trim();

        String envioUnsigned = "<?xml version=\"1.0\" encoding=\"ISO-8859-1\"?>\n"
                + "<EnvioDTE xmlns=\"http://www.sii.cl/SiiDte\" version=\"1.0\">\n"
                + "  <SetDTE ID=\"SetDoc\">\n"
                + "    <Caratula version=\"1.0\">\n"
                + "      <RutEmisor>" + escapeXml(props.rutEmisor()) + "</RutEmisor>\n"
                + "      <RutEnvia>" + escapeXml(rutEnvia) + "</RutEnvia>\n"
                + "      <RutReceptor>" + escapeXml(rutReceptor) + "</RutReceptor>\n"
                + "      <FchResol>" + escapeXml(fchResol) + "</FchResol>\n"
                + "      <NroResol>" + nroResol + "</NroResol>\n"
                + "      <TmstFirmaEnv>" + timestamp + "</TmstFirmaEnv>\n"
                + "      <SubTotDTE>\n"
                + "        <TpoDTE>" + dteType + "</TpoDTE>\n"
                + "        <NroDTE>1</NroDTE>\n"
                + "      </SubTotDTE>\n"
                + "    </Caratula>\n"
                + "    " + innerDte + "\n"
                + "  </SetDTE>\n"
                + "</EnvioDTE>\n";

        return signElementById(envioUnsigned, "SetDTE", "SetDoc", cert.privateKey(), cert.certificate());
    }

    /**
     * Firma un elemento XML identificado por su atributo ID usando Enveloped XMLDSig (RSA-SHA1 + KeyInfo X509).
     */
    public String signElementById(
            String xmlContent,
            String targetTagName,
            String targetId,
            PrivateKey privateKey,
            X509Certificate certificate
    ) {
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            dbf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);

            Document doc = dbf.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xmlContent.getBytes(StandardCharsets.ISO_8859_1)));

            NodeList nodes = doc.getElementsByTagNameNS("*", targetTagName);
            if (nodes.getLength() == 0) {
                nodes = doc.getElementsByTagName(targetTagName);
            }
            if (nodes.getLength() == 0) {
                throw new IllegalArgumentException("No se encontró el elemento <" + targetTagName + "> para firmar");
            }

            Element targetElement = (Element) nodes.item(0);
            targetElement.setIdAttribute("ID", true);

            XMLSignatureFactory sigFactory = XMLSignatureFactory.getInstance("DOM");
            Reference ref = sigFactory.newReference(
                    "#" + targetId,
                    sigFactory.newDigestMethod(DigestMethod.SHA1, null),
                    Collections.singletonList(
                            sigFactory.newTransform(Transform.ENVELOPED, (TransformParameterSpec) null)
                    ),
                    null,
                    null
            );

            SignedInfo signedInfo = sigFactory.newSignedInfo(
                    sigFactory.newCanonicalizationMethod(
                            CanonicalizationMethod.INCLUSIVE, (C14NMethodParameterSpec) null),
                    sigFactory.newSignatureMethod(SignatureMethod.RSA_SHA1, null),
                    Collections.singletonList(ref)
            );

            KeyInfoFactory kif = sigFactory.getKeyInfoFactory();
            KeyValue kv = kif.newKeyValue(certificate.getPublicKey());
            X509Data x509Data = kif.newX509Data(Collections.singletonList(certificate));
            KeyInfo keyInfo = kif.newKeyInfo(List.of(kv, x509Data));

            // Insert Signature as sibling of <Documento>/<SetDTE> inside parent (<DTE> or <EnvioDTE>)
            DOMSignContext signContext = new DOMSignContext(privateKey, targetElement.getParentNode());
            XMLSignature signature = sigFactory.newXMLSignature(signedInfo, keyInfo);
            signature.sign(signContext);

            TransformerFactory tf = TransformerFactory.newInstance();
            tf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            Transformer transformer = tf.newTransformer();
            transformer.setOutputProperty(OutputKeys.ENCODING, "ISO-8859-1");
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");

            StringWriter writer = new StringWriter();
            transformer.transform(new DOMSource(doc), new StreamResult(writer));
            return writer.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("Error aplicando firma digital XMLDSig SII: " + ex.getMessage(), ex);
        }
    }

    public CertificateStatus inspectCertificate(SiiProperties props) {
        if (props == null || !props.hasCertificateConfigured()) {
            return new CertificateStatus(false, null, null, null, false);
        }
        try {
            LoadedCertificate loaded = loadCertificate(props);
            X509Certificate cert = loaded.certificate();
            Date now = new Date();
            boolean validNow = !now.before(cert.getNotBefore()) && !now.after(cert.getNotAfter());
            return new CertificateStatus(
                    true,
                    cert.getSubjectX500Principal().getName(),
                    cert.getIssuerX500Principal().getName(),
                    cert.getNotAfter().toInstant().toString(),
                    validNow
            );
        } catch (Exception ex) {
            log.warn("No se pudo inspeccionar el certificado PKCS#12 configurado en {}: {}",
                    props.certPath(), ex.getMessage());
            return new CertificateStatus(true, "Error cargando certificado: " + ex.getMessage(), null, null, false);
        }
    }

    public LoadedCertificate loadCertificate(SiiProperties props) {
        if (props == null || !props.hasCertificateConfigured()) {
            throw new IllegalStateException("Certificado digital (.pfx/.p12) no configurado en sii.cert-path");
        }
        try {
            char[] password = props.certPassword() != null ? props.certPassword().toCharArray() : new char[0];
            KeyStore ks = KeyStore.getInstance("PKCS12");
            try (InputStream is = openCertStream(props.certPath())) {
                ks.load(is, password);
            }

            String alias = props.certAlias();
            if (alias == null || alias.isBlank()) {
                Enumeration<String> aliases = ks.aliases();
                while (aliases.hasMoreElements()) {
                    String candidate = aliases.nextElement();
                    if (ks.isKeyEntry(candidate)) {
                        alias = candidate;
                        break;
                    }
                }
            }
            if (alias == null || !ks.isKeyEntry(alias)) {
                throw new IllegalStateException("No se encontró una clave privada válida en el archivo PKCS#12");
            }

            PrivateKey privateKey = (PrivateKey) ks.getKey(alias, password);
            X509Certificate certificate = (X509Certificate) ks.getCertificate(alias);
            return new LoadedCertificate(privateKey, certificate);
        } catch (Exception ex) {
            throw new IllegalStateException("Error cargando certificado digital PKCS#12: " + ex.getMessage(), ex);
        }
    }

    private InputStream openCertStream(String certPath) throws Exception {
        if (certPath.startsWith("classpath:")) {
            String resource = certPath.substring("classpath:".length());
            InputStream is = getClass().getClassLoader().getResourceAsStream(resource);
            if (is == null) {
                throw new IllegalArgumentException("Recurso classpath no encontrado: " + certPath);
            }
            return is;
        }
        return Files.newInputStream(Path.of(certPath));
    }

    /**
     * Envuelve bytes PKCS#1 RSAPrivateKey DER dentro de una estructura PKCS#8 PrivateKeyInfo DER estándar.
     */
    private byte[] wrapPkcs1InPkcs8(byte[] pkcs1Bytes) {
        byte[] version = new byte[]{0x02, 0x01, 0x00};
        byte[] privateKeyOctet = derTagAndLength(0x04, pkcs1Bytes);

        ByteArrayOutputStream inner = new ByteArrayOutputStream();
        inner.writeBytes(version);
        inner.writeBytes(PKCS8_RSA_ALGO_ID);
        inner.writeBytes(privateKeyOctet);

        return derTagAndLength(0x30, inner.toByteArray());
    }

    private byte[] derTagAndLength(int tag, byte[] content) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(tag);
        int len = content.length;
        if (len < 128) {
            out.write(len);
        } else if (len < 256) {
            out.write(0x81);
            out.write(len);
        } else {
            out.write(0x82);
            out.write((len >> 8) & 0xFF);
            out.write(len & 0xFF);
        }
        out.writeBytes(content);
        return out.toByteArray();
    }

    private String escapeXml(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    public record LoadedCertificate(PrivateKey privateKey, X509Certificate certificate) {
    }

    public record CertificateStatus(
            boolean configured,
            String subject,
            String issuer,
            String validUntil,
            boolean validNow
    ) {
    }
}
