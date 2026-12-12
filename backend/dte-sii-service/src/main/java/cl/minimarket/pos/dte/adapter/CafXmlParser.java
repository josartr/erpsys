package cl.minimarket.pos.dte.adapter;

import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.ByteArrayInputStream;
import java.io.StringWriter;
import java.time.LocalDate;
import java.util.Set;

/**
 * Parser XXE-safe para archivos oficiales CAF (.xml) emitidos por el SII de Chile
 * (<AUTORIZACION><CAF version="1.0">...</CAF><RSASK>...</RSASK></AUTORIZACION>).
 */
@Component
public class CafXmlParser {

    private static final Set<Integer> SUPPORTED_TYPES = Set.of(33, 39, 61);

    public ParsedCaf parse(byte[] xmlBytes) {
        if (xmlBytes == null || xmlBytes.length == 0) {
            throw new IllegalArgumentException("El archivo CAF XML está vacío");
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setNamespaceAware(false);

            Document doc = factory.newDocumentBuilder().parse(new ByteArrayInputStream(xmlBytes));
            doc.getDocumentElement().normalize();

            NodeList cafNodes = doc.getElementsByTagName("CAF");
            if (cafNodes.getLength() == 0) {
                throw new IllegalArgumentException("El XML no contiene un nodo <CAF> válido del SII");
            }
            Element cafElement = (Element) cafNodes.item(0);

            String rutEmisor = requireTag(cafElement, "RE");
            String razonSocial = getOptionalTag(cafElement, "RS");
            int dteType = Integer.parseInt(requireTag(cafElement, "TD"));
            if (!SUPPORTED_TYPES.contains(dteType)) {
                throw new IllegalArgumentException("Tipo de DTE en CAF no soportado: " + dteType + " (use 39, 33 o 61)");
            }

            Element rng = findFirstElement(cafElement, "RNG");
            if (rng == null) {
                throw new IllegalArgumentException("El nodo <CAF> no contiene el rango autorizado <RNG>");
            }
            long rangeStart = Long.parseLong(requireTag(rng, "D"));
            long rangeEnd = Long.parseLong(requireTag(rng, "H"));
            if (rangeStart <= 0 || rangeEnd < rangeStart) {
                throw new IllegalArgumentException("Rango de folios CAF inválido: " + rangeStart + " - " + rangeEnd);
            }

            String faText = getOptionalTag(cafElement, "FA");
            LocalDate authorizationDate = (faText != null && !faText.isBlank()) ? LocalDate.parse(faText.trim()) : null;

            String privateKeyPem = getOptionalTag(doc.getDocumentElement(), "RSASK");
            if (privateKeyPem == null || privateKeyPem.isBlank()) {
                throw new IllegalArgumentException("El archivo CAF XML no contiene la clave privada <RSASK> necesaria para firmar el TED");
            }

            String cafNodeXml = serializeNode(cafElement);

            return new ParsedCaf(
                    rutEmisor.trim().toUpperCase(),
                    razonSocial != null ? razonSocial.trim() : "",
                    dteType,
                    rangeStart,
                    rangeEnd,
                    authorizationDate,
                    cafNodeXml,
                    privateKeyPem.trim()
            );
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Error parseando archivo CAF XML del SII: " + ex.getMessage(), ex);
        }
    }

    private Element findFirstElement(Element parent, String tag) {
        NodeList list = parent.getElementsByTagName(tag);
        if (list.getLength() == 0) return null;
        return (Element) list.item(0);
    }

    private String requireTag(Element parent, String tag) {
        String value = getOptionalTag(parent, tag);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Falta el nodo obligatorio <" + tag + "> en el archivo CAF XML");
        }
        return value.trim();
    }

    private String getOptionalTag(Element parent, String tag) {
        NodeList list = parent.getElementsByTagName(tag);
        if (list.getLength() == 0) return null;
        return list.item(0).getTextContent();
    }

    private String serializeNode(Node node) throws Exception {
        TransformerFactory tf = TransformerFactory.newInstance();
        tf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        Transformer transformer = tf.newTransformer();
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
        transformer.setOutputProperty(OutputKeys.INDENT, "no");
        StringWriter writer = new StringWriter();
        transformer.transform(new DOMSource(node), new StreamResult(writer));
        return writer.toString().trim();
    }

    public record ParsedCaf(
            String rutEmisor,
            String razonSocial,
            int dteType,
            long rangeStart,
            long rangeEnd,
            LocalDate authorizationDate,
            String cafNodeXml,
            String privateKeyPem
    ) {
    }
}
