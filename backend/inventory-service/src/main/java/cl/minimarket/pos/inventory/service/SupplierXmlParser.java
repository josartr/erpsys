package cl.minimarket.pos.inventory.service;

import cl.minimarket.pos.inventory.dto.ParsedSupplierInvoice;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser seguro (protegido contra XXE) para Facturas Electrónicas XML de proveedores SII Chile
 * (DTE Tipo 33 / 34, tanto en formato EnvioDTE con 1..N documentos como DTE individual).
 *
 * Soporta codificación ISO-8859-1 (estándar SII), Windows-1252 y UTF-8 (con o sin BOM),
 * prioriza códigos EAN13 dentro de <CdgItem>, calcula costo unitario neto real
 * (MontoItem / QtyItem considerando descuentos de línea) y detecta ítems exentos (<IndExe>).
 */
@Component
public class SupplierXmlParser {

    private static final Pattern XML_ENCODING_PATTERN = Pattern.compile(
            "<\\?xml[^>]*encoding\\s*=\\s*[\"']([^\"']+)[\"'][^>]*\\?>",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern XML_DECLARATION_STRIP = Pattern.compile(
            "^\\s*<\\?xml[^?]*\\?>\\s*",
            Pattern.CASE_INSENSITIVE
    );

    public ParsedSupplierInvoice parse(byte[] xmlBytes) {
        return parseAll(xmlBytes).get(0);
    }

    public ParsedSupplierInvoice parse(String xmlContent) {
        return parseAll(xmlContent).get(0);
    }

    /**
     * Parsea uno o múltiples documentos <Documento> contenidos en un <EnvioDTE><SetDTE><DTE><Documento>
     * o en un <DTE><Documento> individual.
     */
    public List<ParsedSupplierInvoice> parseAll(byte[] xmlBytes) {
        if (xmlBytes == null || xmlBytes.length == 0) {
            throw new IllegalArgumentException("El archivo XML de la factura está vacío");
        }
        String xmlText = decodeXmlBytes(xmlBytes);
        return parseDecodedXml(xmlText);
    }

    public List<ParsedSupplierInvoice> parseAll(String xmlContent) {
        if (xmlContent == null || xmlContent.isBlank()) {
            throw new IllegalArgumentException("El contenido XML de la factura está vacío");
        }
        String sanitized = XML_DECLARATION_STRIP.matcher(stripBom(xmlContent)).replaceFirst("");
        return parseDecodedXml(sanitized);
    }

    private List<ParsedSupplierInvoice> parseDecodedXml(String xmlText) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setNamespaceAware(true);

            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(new InputSource(new StringReader(xmlText)));
            doc.getDocumentElement().normalize();

            NodeList documentoNodes = doc.getElementsByTagNameNS("*", "Documento");
            if (documentoNodes.getLength() == 0) {
                throw new IllegalArgumentException("XML inválido: no se encontró ningún nodo <Documento> del DTE SII");
            }

            List<ParsedSupplierInvoice> results = new ArrayList<>(documentoNodes.getLength());
            for (int i = 0; i < documentoNodes.getLength(); i++) {
                Element documento = (Element) documentoNodes.item(i);
                results.add(parseDocumento(documento));
            }
            return results;
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Error al procesar el XML de factura SII: " + ex.getMessage(), ex);
        }
    }

    private ParsedSupplierInvoice parseDocumento(Element documento) {
        Element idDoc = findFirstElement(documento, "IdDoc");
        Element emisor = findFirstElement(documento, "Emisor");
        Element totales = findFirstElement(documento, "Totales");

        if (idDoc == null || emisor == null) {
            throw new IllegalArgumentException("XML inválido: faltan secciones obligatorias <IdDoc> o <Emisor>");
        }

        int dteType = parseIntOrDefault(getText(idDoc, "TipoDTE"), 33);
        long folio = parseLongRequired(getText(idDoc, "Folio"), "Folio");
        LocalDate issueDate = parseDate(getText(idDoc, "FchEmis"));

        String supplierRut = requireText(emisor, "RUTEmisor").toUpperCase(Locale.ROOT);
        String supplierName = requireText(emisor, "RznSoc");

        BigDecimal netAmount = parseDecimalOrZero(totales != null ? getText(totales, "MntNeto") : null);
        BigDecimal taxAmount = parseDecimalOrZero(totales != null ? getText(totales, "IVA") : null);
        BigDecimal totalAmount = parseDecimalOrZero(totales != null ? getText(totales, "MntTotal") : null);

        NodeList detalleNodes = documento.getElementsByTagNameNS("*", "Detalle");
        if (detalleNodes.getLength() == 0) {
            throw new IllegalArgumentException("La factura XML folio " + folio + " no contiene ítems en <Detalle>");
        }

        List<ParsedSupplierInvoice.ParsedLine> lines = new ArrayList<>(detalleNodes.getLength());
        for (int i = 0; i < detalleNodes.getLength(); i++) {
            Element detalle = (Element) detalleNodes.item(i);
            int lineNumber = parseIntOrDefault(getText(detalle, "NroLinDet"), i + 1);
            String itemName = requireText(detalle, "NmbItem");

            CodeSelection selectedCode = extractPrimaryCode(detalle);

            BigDecimal rawQty = parseDecimalNullable(getText(detalle, "QtyItem"));
            BigDecimal quantity = (rawQty != null && rawQty.compareTo(BigDecimal.ZERO) > 0)
                    ? rawQty
                    : BigDecimal.ONE;

            BigDecimal listPrice = parseDecimalNullable(getText(detalle, "PrcItem"));
            BigDecimal discountPct = parseDecimalNullable(getText(detalle, "DescuentoPct"));
            BigDecimal discountAmount = parseDecimalNullable(getText(detalle, "DescuentoMonto"));
            BigDecimal lineTotal = parseDecimalOrZero(getText(detalle, "MontoItem"));

            // Costo unitario neto real: MontoItem / QtyItem (contempla DescuentoMonto y DescuentoPct).
            // Solo usa PrcItem como respaldo cuando MontoItem viene en cero/ausente.
            BigDecimal realUnitCost;
            if (lineTotal.compareTo(BigDecimal.ZERO) > 0 && quantity.compareTo(BigDecimal.ZERO) > 0) {
                realUnitCost = lineTotal.divide(quantity, 2, RoundingMode.HALF_UP);
            } else if (listPrice != null && listPrice.compareTo(BigDecimal.ZERO) > 0) {
                realUnitCost = listPrice.setScale(2, RoundingMode.HALF_UP);
            } else {
                realUnitCost = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            }

            Integer indExe = parseIntNullable(getText(detalle, "IndExe"));
            boolean exempt = (indExe != null && indExe == 1) || dteType == 34;

            lines.add(new ParsedSupplierInvoice.ParsedLine(
                    lineNumber,
                    selectedCode.value(),
                    selectedCode.type(),
                    itemName,
                    quantity,
                    listPrice,
                    discountPct,
                    discountAmount,
                    realUnitCost,
                    lineTotal,
                    exempt
            ));
        }

        return new ParsedSupplierInvoice(
                supplierRut,
                supplierName,
                dteType,
                folio,
                issueDate,
                netAmount,
                taxAmount,
                totalAmount,
                lines
        );
    }

    /**
     * Decodifica bytes XML soportando ISO-8859-1 (estándar SII), Windows-1252 y UTF-8 (con o sin BOM),
     * incluso si la cabecera XML declara un encoding distinto a los bytes reales.
     */
    private String decodeXmlBytes(byte[] raw) {
        int offset = 0;
        boolean hasUtf8Bom = raw.length >= 3
                && (raw[0] & 0xFF) == 0xEF
                && (raw[1] & 0xFF) == 0xBB
                && (raw[2] & 0xFF) == 0xBF;
        if (hasUtf8Bom) {
            offset = 3;
        }

        String headerProbe = new String(
                raw, offset, Math.min(raw.length - offset, 256), StandardCharsets.ISO_8859_1
        );
        Matcher m = XML_ENCODING_PATTERN.matcher(headerProbe);
        String declared = m.find() ? m.group(1).trim().toLowerCase(Locale.ROOT) : "";

        String decoded;
        if (hasUtf8Bom || declared.equals("utf-8") || declared.equals("utf8")) {
            decoded = tryDecodeStrict(raw, offset, StandardCharsets.UTF_8);
            if (decoded == null) {
                decoded = new String(raw, offset, raw.length - offset, StandardCharsets.ISO_8859_1);
            }
        } else if (declared.equals("iso-8859-1") || declared.equals("latin1") || declared.equals("latin-1")) {
            decoded = new String(raw, offset, raw.length - offset, StandardCharsets.ISO_8859_1);
        } else if (declared.equals("windows-1252") || declared.equals("cp1252")) {
            decoded = new String(raw, offset, raw.length - offset, Charset.forName("windows-1252"));
        } else {
            // Sin declaración explícita: intentar UTF-8 estricto primero; si falla por bytes Latin-1 (ñ/tildes), usar ISO-8859-1
            decoded = tryDecodeStrict(raw, offset, StandardCharsets.UTF_8);
            if (decoded == null) {
                decoded = new String(raw, offset, raw.length - offset, StandardCharsets.ISO_8859_1);
            }
        }

        return XML_DECLARATION_STRIP.matcher(stripBom(decoded)).replaceFirst("");
    }

    private String tryDecodeStrict(byte[] bytes, int offset, Charset charset) {
        CharsetDecoder decoder = charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        try {
            return decoder.decode(ByteBuffer.wrap(bytes, offset, bytes.length - offset)).toString();
        } catch (CharacterCodingException ex) {
            return null;
        }
    }

    private String stripBom(String text) {
        return (!text.isEmpty() && text.charAt(0) == '\uFEFF') ? text.substring(1) : text;
    }

    /**
     * Extrae el código principal desde los nodos <CdgItem> del detalle:
     * prioriza <TpoCodigo> igual a 'EAN13' y, si no existe, usa el primer código válido disponible.
     */
    private CodeSelection extractPrimaryCode(Element detalle) {
        NodeList cdgNodes = detalle.getElementsByTagNameNS("*", "CdgItem");
        CodeSelection firstAvailable = null;

        for (int i = 0; i < cdgNodes.getLength(); i++) {
            Element cdg = (Element) cdgNodes.item(i);
            String type = getText(cdg, "TpoCodigo");
            String value = getText(cdg, "VlrCodigo");
            if (value == null) {
                continue;
            }
            String normalizedType = type != null ? type.trim().toUpperCase(Locale.ROOT) : null;
            CodeSelection candidate = new CodeSelection(normalizedType, value);
            if ("EAN13".equals(normalizedType)) {
                return candidate;
            }
            if (firstAvailable == null) {
                firstAvailable = candidate;
            }
        }

        if (firstAvailable != null) {
            return firstAvailable;
        }
        // Fallback por si un XML legacy pusiera <VlrCodigo> directo sin <CdgItem>
        String fallbackCode = getText(detalle, "VlrCodigo");
        return new CodeSelection(null, fallbackCode);
    }

    private record CodeSelection(String type, String value) {
    }

    private Element findFirstElement(Element parent, String localName) {
        NodeList list = parent.getElementsByTagNameNS("*", localName);
        return list.getLength() > 0 ? (Element) list.item(0) : null;
    }

    private String getText(Element parent, String localName) {
        Element el = findFirstElement(parent, localName);
        if (el == null || el.getTextContent() == null) {
            return null;
        }
        String trimmed = el.getTextContent().trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String requireText(Element parent, String localName) {
        String value = getText(parent, localName);
        if (value == null) {
            throw new IllegalArgumentException("XML inválido: falta campo obligatorio <" + localName + ">");
        }
        return value;
    }

    private int parseIntOrDefault(String value, int defaultValue) {
        Integer parsed = parseIntNullable(value);
        return parsed != null ? parsed : defaultValue;
    }

    private Integer parseIntNullable(String value) {
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(value.replace(',', '.')).intValue();
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private long parseLongRequired(String value, String fieldName) {
        if (value == null) {
            throw new IllegalArgumentException("XML inválido: falta campo obligatorio <" + fieldName + ">");
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("XML inválido: valor numérico inválido en <" + fieldName + ">: " + value);
        }
    }

    private LocalDate parseDate(String value) {
        if (value == null) {
            return LocalDate.now();
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException ex) {
            return LocalDate.now();
        }
    }

    private BigDecimal parseDecimalOrZero(String value) {
        BigDecimal parsed = parseDecimalNullable(value);
        return parsed != null ? parsed : BigDecimal.ZERO;
    }

    private BigDecimal parseDecimalNullable(String value) {
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(value.replace(',', '.'));
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
