/*
 * Copyright (C) 2001-2016 Food and Agriculture Organization of the
 * United Nations (FAO-UN), United Nations World Food Programme (WFP)
 * and United Nations Environment Programme (UNEP)
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or (at
 * your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA 02110-1301, USA
 *
 * Contact: Jeroen Ticheler - FAO - Viale delle Terme di Caracalla 2,
 * Rome - Italy. email: geonetwork@osgeo.org
 */

package org.fao.geonet.utils;

import com.google.common.jimfs.Configuration;
import com.google.common.jimfs.Jimfs;

import org.fao.geonet.ApplicationContextHolder;
import org.fao.geonet.Constants;
import org.fao.geonet.SystemInfo;
import org.fao.geonet.exceptions.XSDValidationErrorEx;
import org.fao.geonet.utils.debug.OpenResourceTracker;
import org.jdom.Attribute;
import org.jdom.Element;
import org.jdom.JDOMException;
import org.jdom.Namespace;
import org.jdom.Text;
import org.junit.BeforeClass;
import org.junit.Test;
import org.springframework.context.support.GenericApplicationContext;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.fail;


/**
 * Test methods in the {@link org.fao.geonet.utils.Xml} utility class Created by Jesse on 2/6/14.
 */
public class XmlTest {
    public static final Namespace GMD = Namespace.getNamespace("gmd", "http://www.isotc211.org/2005/gmd");
    public static final Namespace GCO = Namespace.getNamespace("gco", "http://www.isotc211.org/2005/gco");
    private static final List<Namespace> NAMESPACES = Arrays.asList(GMD, GCO);
    public static Element TEST_METADATA;

    @BeforeClass
    public static void setUp() throws Exception {
        TEST_METADATA = Xml.loadFile(XmlTest.class.getResource("xmltest/sampleXml.xml"));
    }

    @Test
    public void testLoadXml() throws Exception {
        Path path = Paths.get(XmlTest.class.getResource("xmltest/xml.xsd").toURI());
        Element element = Xml.loadFile(path);
        assertXsdFile(element);

        final Path test = setupMemoryFs(path);

        element = Xml.loadFile(test.resolve(path.getFileName().toString()));
        assertXsdFile(element);
    }

    @Test
    public void testLoadString() throws Exception {
        Path path = Paths.get(XmlTest.class.getResource("xmltest/sampleXml.xml").toURI());
        String data = new String(Files.readAllBytes(path), Constants.CHARSET);
        Element element = Xml.loadString(data, false);
        assertSampleXml(element);
    }

    private void assertSampleXml(Element element) {
        assertNotNull(element.getChild("fileIdentifier", GMD));
        assertNotNull(element.getChild("language", GMD));
        assertNotNull(element.getChild("characterSet", GMD));
        assertNotNull(element.getChild("contact", GMD));
        assertNotNull(element.getChild("dateStamp", GMD));
    }

    @Test
    public void testLoadStream() throws Exception {
        final InputStream resourceAsStream = XmlTest.class.getResourceAsStream("xmltest/sampleXml.xml");
        Element element = Xml.loadStream(resourceAsStream);
        assertSampleXml(element);
    }

    private static Element loadStream(String xml) throws Exception {
        return Xml.loadStream(new ByteArrayInputStream(xml.getBytes(Constants.CHARSET)));
    }

    private static Path createSecretFile() throws IOException {
        Path secret = Files.createTempFile("xmltest-secret", ".txt");
        secret.toFile().deleteOnExit();
        Files.write(secret, "SECRET".getBytes(Constants.CHARSET));
        return secret;
    }

    @Test
    public void testLoadStreamDoesNotResolveExternalGeneralEntity() throws Exception {
        String uri = createSecretFile().toUri().toString();
        Element element = loadStream("<!DOCTYPE r [<!ENTITY x SYSTEM \"" + uri + "\">]><r>&x;</r>");
        assertFalse(Xml.getString(element).contains("SECRET"));
    }

    @Test
    public void testLoadStreamDoesNotResolveExternalParameterEntity() throws Exception {
        String uri = createSecretFile().toUri().toString();
        Element element = loadStream("<!DOCTYPE r [<!ENTITY % p SYSTEM \"" + uri + "\"> %p;]><r/>");
        assertFalse(Xml.getString(element).contains("SECRET"));
    }

    @Test
    public void testLoadStreamDoesNotLoadExternalDtd() throws Exception {
        Path dtd = Files.createTempFile("xmltest", ".dtd");
        dtd.toFile().deleteOnExit();
        Files.write(dtd, "<!ENTITY x \"SECRET\">".getBytes(Constants.CHARSET));
        Element element = loadStream("<!DOCTYPE r SYSTEM \"" + dtd.toUri() + "\"><r>&x;</r>");
        assertFalse(Xml.getString(element).contains("SECRET"));
    }

    @Test
    public void testLoadStreamAcceptsDoctype() throws Exception {
        // WMS 1.1.1 capabilities documents usually declare a DOCTYPE
        Element element = loadStream("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            + "<!DOCTYPE WMT_MS_Capabilities SYSTEM \"http://schemas.opengis.net/wms/1.1.1/WMS_MS_Capabilities.dtd\">"
            + "<WMT_MS_Capabilities version=\"1.1.1\"><Service><Name>OGC:WMS</Name></Service></WMT_MS_Capabilities>");
        assertEquals("WMT_MS_Capabilities", element.getName());
        assertEquals("OGC:WMS", element.getChild("Service").getChildText("Name"));
    }

    @Test(expected = JDOMException.class)
    public void testLoadStreamLimitsEntityExpansion() throws Exception {
        StringBuilder xml = new StringBuilder("<!DOCTYPE r [<!ENTITY a0 \"lol\">");
        for (int i = 1; i < 10; i++) {
            xml.append("<!ENTITY a").append(i).append(" \"");
            for (int j = 0; j < 10; j++) {
                xml.append("&a").append(i - 1).append(';');
            }
            xml.append("\">");
        }
        xml.append("]><r>&a9;</r>");
        loadStream(xml.toString());
    }

    protected void assertXsdFile(Element element) {
        assertNotNull(element);
        assertNotNull(element.getChild("annotation", Namespace.getNamespace("xs", "http://www.w3.org/2001/XMLSchema")));
    }

    protected Path setupMemoryFs(Path path) throws IOException {
        FileSystem fs = Jimfs.newFileSystem(Configuration.unix());
        final Path test = fs.getPath("test");
        IO.copyDirectoryOrFile(path.getParent(), test, false);
        return test;
    }

    @Test
    public void testTransformDefaultTransformer() throws Exception {
        TransformerFactoryFactory.init(null);
        doTestTransform();
    }

    protected void doTestTransform() throws Exception {
        final GenericApplicationContext applicationContext = new GenericApplicationContext();
        applicationContext.refresh();
        applicationContext.getBeanFactory().registerSingleton("systemInfo", SystemInfo.createForTesting(SystemInfo.STAGE_DEVELOPMENT));
        ApplicationContextHolder.set(applicationContext);

        Path path = Paths.get(XmlTest.class.getResource("xmltest/xsl/test.xsl").toURI());
        Element result = Xml.transform(new Element("el"), path);
        assertTransformedXml(result);

        final Path test = setupMemoryFs(path.getParent());
        result = Xml.transform(new Element("el"), test.resolve("xsl/test.xsl"));
        assertTransformedXml(result);
        final StringWriter openResources = new StringWriter();
        PrintWriter writer = new PrintWriter(openResources);
        OpenResourceTracker.printExceptions(writer, 100);
        assertEquals(openResources.toString(), 0, OpenResourceTracker.numberOfOpenResources());
    }

    @Test
    public void testTransformSaxonTransformer() throws Exception {
        TransformerFactoryFactory.init("net.sf.saxon.TransformerFactoryImpl");
        try {
            doTestTransform();
        } finally {
            TransformerFactoryFactory.init(null);
        }
    }

    protected void assertTransformedXml(Element result) {
        assertEquals("root", result.getName());
        assertEquals(3, result.getChildren().size());
        assertEquals("dep1", result.getChildText("dep1"));
        assertEquals("dep2", result.getChildText("dep2"));
        assertEquals("dep3", result.getChildText("dep3"));
    }


    @Test
    public void testGetXPathExpr() throws Exception {
        final Element charString = TEST_METADATA.getChild("fileIdentifier", GMD).getChild("CharacterString", GCO);
        String xpath = Xml.getXPathExpr(charString);

        assertEquals("gmd:fileIdentifier/gco:CharacterString[normalize-space(text())='fileIdentifier']", xpath.replaceAll("\\s+", ""));
        assertSame(charString, Xml.selectElement(TEST_METADATA, xpath, NAMESPACES));
    }

    @Test
    public void testGetXPathExprString() throws Exception {
        final Text charString = (Text) TEST_METADATA.getChild("fileIdentifier", GMD).getChild("CharacterString", GCO).getContent().get(0);
        String xpath = Xml.getXPathExpr(charString);

        assertEquals("gmd:fileIdentifier/gco:CharacterString[normalize-space(text())='fileIdentifier']/text()", xpath.replaceAll("\\s+", ""));

        final List<?> actual = Xml.selectNodes(TEST_METADATA, xpath, NAMESPACES);
        assertSame(1, actual.size());
        assertSame(charString, actual.get(0));
    }

    @Test
    public void testGetXPathExprAttribute() throws Exception {
        final Attribute attribute = TEST_METADATA.getChild("characterSet", GMD)
            .getChild("MD_CharacterSetCode", GMD)
            .getAttribute("codeListValue");
        String xpath = Xml.getXPathExpr(attribute);

        final List<?> actual = Xml.selectNodes(TEST_METADATA, xpath, NAMESPACES);
        assertSame(1, actual.size());
        assertSame(attribute, actual.get(0));
    }

    @Test
    public void testProcessBOMMarker_withBom_skipsBom() throws Exception {
        byte[] bom = new byte[] {(byte)0xEF, (byte)0xBB, (byte)0xBF};
        byte[] payload = "<a>data</a>".getBytes(Constants.CHARSET);
        byte[] input = new byte[bom.length + payload.length];
        System.arraycopy(bom, 0, input, 0, bom.length);
        System.arraycopy(payload, 0, input, bom.length, payload.length);
        try (InputStream in = new java.io.ByteArrayInputStream(input);
             java.io.PushbackInputStream processed = Xml.processBOMMarker(in, "test.xml")) {
            byte[] readAll = processed.readAllBytes();
            String s = new String(readAll, Constants.CHARSET);
            assertEquals("<a>data</a>", s);
        }
    }

    @Test
    public void testProcessBOMMarker_withoutBom_preservesContent() throws Exception {
        byte[] payload = "ABCDEF".getBytes(Constants.CHARSET);
        try (InputStream in = new java.io.ByteArrayInputStream(payload);
             java.io.PushbackInputStream processed = Xml.processBOMMarker(in, "")) {
            byte[] readAll = processed.readAllBytes();
            String s = new String(readAll, Constants.CHARSET);
            assertEquals("ABCDEF", s);
        }
    }

    @Test
    public void testProcessBOMMarker_shortInput_preserved() throws Exception {
        byte[] payload = new byte[] { 'X' }; // less than 3 bytes
        try (InputStream in = new java.io.ByteArrayInputStream(payload);
             java.io.PushbackInputStream processed = Xml.processBOMMarker(in, null)) {
            byte[] readAll = processed.readAllBytes();
            assertEquals(1, readAll.length);
            assertEquals('X', readAll[0]);
        }
    }

    @Test
    public void testIsXmlLike() {
        assertEquals(true,
            Xml.isXMLLike("<selfclosingtag attribute=\"\"/>"));
        assertEquals(true,
            Xml.isXMLLike("<tag attribute=\"\"></tag>"));
        assertEquals(true,
            Xml.isXMLLike("<?xml version='1.0' encoding='utf-8'?>\n<tag attribute=\"\"></tag>"));
        assertEquals(true,
            Xml.isRDFLike("<?xml version='1.0' encoding='utf-8'?>\n<rdf:RDF \n" +
                "    xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\"/>"));
        assertEquals(true,
            Xml.isRDFLike("<?xml version='1.0' encoding='utf-8'?>\n<rdf:RDF\n" +
                "    xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\"/>"));
    }

    @Test
    public void testValidateWithSchemaPathIgnoresSchemaLocationHints() throws Exception {
        Path envelopeXsd = Paths.get(XmlTest.class.getResource("xmltest/envelope.xsd").toURI());
        Path recordXsd = Paths.get(XmlTest.class.getResource("xmltest/record.xsd").toURI());
        // The embedded record is invalid against its hinted schema (missing <required>)
        Element xml = Xml.loadString(
            "<envelope xmlns=\"urn:envelope\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"" +
                " xsi:schemaLocation=\"urn:envelope " + envelopeXsd.toUri() + "\">" +
                "<record xmlns=\"urn:record\" xsi:schemaLocation=\"urn:record " + recordXsd.toUri() + "\"/>" +
                "</envelope>", false);

        try {
            Xml.validate(xml);
            fail("Validating with the schemaLocation hints should load record.xsd and fail");
        } catch (XSDValidationErrorEx expected) {
        }

        // With a local schema the record's hint is not loaded, so only the envelope is checked
        Xml.validate(envelopeXsd, xml);
    }


}
