package cl.minimarket.pos.inventory.service;

import cl.minimarket.pos.inventory.dto.ParsedSupplierInvoice;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Parser seguro (protegido contra XXE) para Facturas Electrónicas XML de proveedores SII Chile
 * (DTE Tipo 33 / 34, tanto en formato EnvioDTE como DTE individual).
 */
@Component
public class SupplierXmlParser {

    public ParsedSupplierInvoice parse(byte[] xmlBytes) {
        if (xmlBytes == null || xmlBytes.length == 0) {
            throw new IllegalArgumentException("El archivo XML de la factura está vacío");
        }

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
            Document doc = builder.parse(new ByteArrayInputStream(xmlBytes));
            doc.getDocumentElement().normalize();

            Element documento = findFirstElement(doc, "Documento");
            if (documento == null) {
                throw new IllegalArgumentException("XML inválido: no se encontró el nodo <Documento> del DTE SII");
            }

            Element idDoc = findFirstElement(documento, "IdDoc");
            Element emisor = findFirstElement(documento, "Emisor");
            Element totales = findFirstElement(documento, "Totales");

            if (idDoc == null || emisor == null) {
                throw new IllegalArgumentException("XML inválido: faltan secciones obligatorias <IdDoc> o <Emisor>");
            }

            int dteType = parseIntOrDefault(getText(idDoc, "TipoDTE"), 33);
            long folio = parseLongRequired(getText(idDoc, "Folio"), "Folio");
            LocalDate issueDate = parseDate(getText(idDoc, "FchEmis"));

            String supplierRut = requireText(emisor, "RUTEmisor");
            String supplierName = requireText(emisor, "RznSoc");

            BigDecimal netAmount = parseDecimalOrZero(totales != null ? getText(totales, "MntNeto") : null);
            BigDecimal taxAmount = parseDecimalOrZero(totales != null ? getText(totales, "IVA") : null);
            BigDecimal totalAmount = parseDecimalOrZero(totales != null ? getText(totales, "MntTotal") : null);

            NodeList detalleNodes = documento.getElementsByTagNameNS("*", "Detalle");
            if (detalleNodes.getLength() == 0) {
                throw new IllegalArgumentException("La factura XML no contiene ítems en <Detalle>");
            }

            List<ParsedSupplierInvoice.ParsedLine> lines = new ArrayList<>();
            for (int i = 0; i < detalleNodes.getLength(); i++) {
                Element detalle = (Element) detalleNodes.item(i);
                int lineNumber = parseIntOrDefault(getText(detalle, "NroLinDet"), i + 1);
                String itemName = requireText(detalle, "NmbItem");
                String itemCode = getText(detalle, "VlrCodigo");
                BigDecimal quantity = parseDecimalOrDefault(getText(detalle, "QtyItem"), BigDecimal.ONE);
                BigDecimal unitCost = parseDecimalOrZero(getText(detalle, "PrcItem"));
                BigDecimal lineTotal = parseDecimalOrZero(getText(detalle, "MontoItem"));
                if (unitCost.compareTo(BigDecimal.ZERO) == 0 && quantity.compareTo(BigDecimal.ZERO) > 0) {
                    unitCost = lineTotal.divide(quantity, 2, java.math.RoundingMode.HALF_UP);
                }
                lines.add(new ParsedSupplierInvoice.ParsedLine(lineNumber, itemCode, itemName, quantity, unitCost, lineTotal));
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
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Error al procesar el XML de factura SII: " + ex.getMessage(), ex);
        }
    }

    public ParsedSupplierInvoice parse(String xmlContent) {
        if (xmlContent == null || xmlContent.isBlank()) {
            throw new IllegalArgumentException("El contenido XML de la factura está vacío");
        }
        return parse(xmlContent.getBytes(StandardCharsets.UTF_8));
    }

    private Element findFirstElement(Document doc, String localName) {
        NodeList list = doc.getElementsByTagNameNS("*", localName);
        return list.getLength() > 0 ? (Element) list.item(0) : null;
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
        return value == null ? defaultValue : Integer.parseInt(value);
    }

    private long parseLongRequired(String value, String fieldName) {
        if (value == null) {
            throw new IllegalArgumentException("XML inválido: falta campo obligatorio <" + fieldName + ">");
        }
        return Long.parseLong(value);
    }

    private LocalDate parseDate(String value) {
        return value == null ? LocalDate.now() : LocalDate.parse(value);
    }

    private BigDecimal parseDecimalOrZero(String value) {
        return parseDecimalOrDefault(value, BigDecimal.ZERO);
    }

    private BigDecimal parseDecimalOrDefault(String value, BigDecimal defaultValue) {
        return value == null ? defaultValue : new BigDecimal(value);
    }
}
