/*
 * Copyright (C) 2001-2026 Food and Agriculture Organization of the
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

package org.fao.geonet.schemas;

import org.fao.geonet.schema.iso19139.ISO19139Namespaces;
import org.fao.geonet.schema.iso19139.ISO19139SchemaPlugin;
import org.fao.geonet.utils.Xml;
import org.jdom.Element;
import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.hamcrest.CoreMatchers.equalTo;
import static org.junit.Assert.assertThat;
import static org.xmlunit.matchers.EvaluateXPathMatcher.hasXPath;

public class FcatsRemoveProcessTest extends XslProcessTest {

    public FcatsRemoveProcessTest() {
        super();
        this.setXslFilename("process/fcats-remove.xsl");
        this.setXmlFilename("schemas/xsl/process/input_with_fcats.xml");
        this.setNs(ISO19139SchemaPlugin.allNamespaces);
        this.getNs().put("xlink", ISO19139Namespaces.XLINK.getURI());
    }

    @Test
    public void mustNotAlterARecordWhenNoParameterProvided() throws Exception {
        super.testMustNotAlterARecordWhenNoParameterProvided();
    }

    @Test
    public void removesContentInfoWhenLastFeatureCatalogueIsRemoved() throws Exception {
        String result = runProcess("fcat-single");

        // The empty gmd:MD_FeatureCatalogueDescription is not valid, so the gmd:contentInfo must go.
        assertThat(result, hasXPath("count(//gmd:contentInfo)", equalTo("1")).withNamespaceContext(ns));
        assertThat(result, hasXPath("count(//gmd:featureCatalogueCitation[@uuidref = 'fcat-single'])", equalTo("0")).withNamespaceContext(ns));
        assertThat(result, hasXPath("count(//gmd:featureCatalogueCitation)", equalTo("2")).withNamespaceContext(ns));

        // Elements describing the removed catalogue go with it.
        assertThat(result, hasXPath("count(//gmd:complianceCode)", equalTo("0")).withNamespaceContext(ns));
    }

    @Test
    public void keepsContentInfoWhenOtherFeatureCataloguesRemain() throws Exception {
        String result = runProcess("fcat-first");

        assertThat(result, hasXPath("count(//gmd:contentInfo)", equalTo("2")).withNamespaceContext(ns));
        assertThat(result, hasXPath("count(//gmd:featureCatalogueCitation[@uuidref = 'fcat-first'])", equalTo("0")).withNamespaceContext(ns));
        assertThat(result, hasXPath("count(//gmd:featureCatalogueCitation[@uuidref = 'fcat-second'])", equalTo("1")).withNamespaceContext(ns));
        assertThat(result, hasXPath("count(//gmd:featureCatalogueCitation[@uuidref = 'fcat-single'])", equalTo("1")).withNamespaceContext(ns));
        assertThat(result, hasXPath("count(//gmd:complianceCode)", equalTo("1")).withNamespaceContext(ns));
    }

    private String runProcess(String uuidref) throws Exception {
        Element input = Xml.loadFile(xmlFile);
        Map<String, Object> params = new HashMap<>();
        params.put("uuidref", uuidref);
        return Xml.getString(Xml.transform(input, xslFile, params));
    }
}
