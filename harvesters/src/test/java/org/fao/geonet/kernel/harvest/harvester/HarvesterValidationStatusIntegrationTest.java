//=============================================================================
//===	Copyright (C) 2001-2026 Food and Agriculture Organization of the
//===	United Nations (FAO-UN), United Nations World Food Programme (WFP)
//===	and United Nations Environment Programme (UNEP)
//===
//===	This program is free software; you can redistribute it and/or modify
//===	it under the terms of the GNU General Public License as published by
//===	the Free Software Foundation; either version 2 of the License, or (at
//===	your option) any later version.
//===
//===	This program is distributed in the hope that it will be useful, but
//===	WITHOUT ANY WARRANTY; without even the implied warranty of
//===	MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
//===	General Public License for more details.
//===
//===	You should have received a copy of the GNU General Public License
//===	along with this program; if not, write to the Free Software
//===	Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA 02110-1301, USA
//===
//===	Contact: Jeroen Ticheler - FAO - Viale delle Terme di Caracalla 2,
//===	Rome - Italy. email: geonetwork@osgeo.org
//==============================================================================
package org.fao.geonet.kernel.harvest.harvester;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import jeeves.server.context.ServiceContext;
import org.fao.geonet.domain.AbstractMetadata;
import org.fao.geonet.domain.MetadataValidation;
import org.fao.geonet.domain.MetadataValidationStatus;
import org.fao.geonet.kernel.HarvestValidationEnum;
import org.fao.geonet.kernel.harvest.AbstractHarvesterServiceIntegrationTest;
import org.fao.geonet.repository.MetadataValidationRepository;
import org.fao.geonet.schema.iso19139.ISO19139Namespaces;
import org.fao.geonet.utils.Xml;
import org.jdom.Element;
import org.jdom.Namespace;
import org.junit.Before;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ContextConfiguration;

/**
 * Validates harvested records before they are stored and saves the status afterwards, with the real
 * validator and database: an XSD-valid and an XSD-invalid ISO 19139 record get their {@code xsd} row
 * in the Validation table, and the invalid one is counted in {@link HarvestResult#invalidMetadata}.
 */
@ContextConfiguration(inheritLocations = true, locations = "classpath:harvesters-repository-test-context.xml")
public class HarvesterValidationStatusIntegrationTest extends AbstractHarvesterServiceIntegrationTest {

    private static final String SAMPLES = "/org/fao/geonet/kernel/harvest/harvester/webdav/";

    @Autowired
    private MetadataValidationRepository validationRepository;

    private ServiceContext context;
    private HarvestResult result;

    @Before
    public void setUpContext() throws Exception {
        context = createServiceContext();
        loginAsAdmin(context);
        result = new HarvestResult();
    }

    @Test
    public void storesValidAndInvalidStatusAndCountsInvalidRecords() throws Exception {
        AbstractParams params = params(HarvestValidationEnum.NOVALIDATION, true);

        AbstractMetadata valid = validateAndStore(sample("validMd.xml"), params);
        AbstractMetadata invalid = validateAndStore(sample("invalidMd.xml"), params);

        assertEquals(MetadataValidationStatus.VALID, xsdStatus(valid));
        assertEquals(MetadataValidationStatus.INVALID, xsdStatus(invalid));
        assertTrue("The XSD-invalid record must be invalid overall", hasRequiredFailure(invalid));
        // validMd.xml has links and the URL checker applies to every record in the test database:
        // harvesters must not run it (it checks every link over HTTP).
        assertTrue("The URL checker must not run on harvested records: "
                + validationRepository.findAllById_MetadataId(valid.getId()),
            validationRepository.findAllById_MetadataId(valid.getId()).stream()
                .noneMatch(v -> "schematron-rules-url-check".equals(v.getId().getValidationType())));
        assertTrue("Other schematrons must still run",
            validationRepository.findAllById_MetadataId(valid.getId()).stream()
                .anyMatch(v -> "schematron-rules-iso".equals(v.getId().getValidationType())));
        // The counter follows the overall status (XSD + required schematrons), the same rule the
        // indexer uses for valid = 0.
        int expectedInvalid = (hasRequiredFailure(valid) ? 1 : 0) + 1;
        assertEquals("Stored validations: " + validationRepository.findAllById_MetadataId(valid.getId()),
            expectedInvalid, result.invalidMetadata);
        assertEquals(0, result.doesNotValidate);
    }

    @Test
    public void xsdModeRejectsTheXsdInvalidRecord() throws Exception {
        AbstractParams params = params(HarvestValidationEnum.XSDVALIDATION, false);

        assertNotNull(HarvesterUtil.validateOrRejectMetadata(context, sample("validMd.xml"), "iso19139", params, result));
        assertNull(HarvesterUtil.validateOrRejectMetadata(context, sample("invalidMd.xml"), "iso19139", params, result));
        assertEquals(1, result.doesNotValidate);
    }

    /**
     * Harvested records are validated as stored, not inflated: iso19139 inflate-metadata.xsl adds an empty
     * gco:Boolean to gmd:pass with gco:nilReason, which is not XSD valid.
     */
    @Test
    public void passWithNilReasonIsXsdValid() throws Exception {
        Element md = sample("validMd.xml");
        List<Namespace> ns = Arrays.asList(ISO19139Namespaces.GMD, ISO19139Namespaces.GCO);
        Element dataQuality = Xml.selectElement(md, "gmd:dataQualityInfo/gmd:DQ_DataQuality", ns);
        Element report = Xml.loadString("<gmd:report xmlns:gmd=\"" + ISO19139Namespaces.GMD.getURI()
            + "\" xmlns:gco=\"" + ISO19139Namespaces.GCO.getURI() + "\"><gmd:DQ_DomainConsistency><gmd:result>"
            + "<gmd:DQ_ConformanceResult><gmd:specification><gmd:CI_Citation>"
            + "<gmd:title><gco:CharacterString>Specification</gco:CharacterString></gmd:title>"
            + "<gmd:date><gmd:CI_Date><gmd:date><gco:Date>2010-12-08</gco:Date></gmd:date><gmd:dateType>"
            + "<gmd:CI_DateTypeCode codeList=\"http://standards.iso.org/ittf/PubliclyAvailableStandards/ISO_19139_Schemas/resources/codelist/ML_gmxCodelists.xml#CI_DateTypeCode\""
            + " codeListValue=\"publication\"/></gmd:dateType></gmd:CI_Date></gmd:date>"
            + "</gmd:CI_Citation></gmd:specification>"
            + "<gmd:explanation><gco:CharacterString>Not evaluated</gco:CharacterString></gmd:explanation>"
            + "<gmd:pass gco:nilReason=\"unknown\"/>"
            + "</gmd:DQ_ConformanceResult></gmd:result></gmd:DQ_DomainConsistency></gmd:report>", false);
        // gmd:report goes after gmd:scope
        dataQuality.addContent(dataQuality.indexOf(dataQuality.getChild("scope", ISO19139Namespaces.GMD)) + 1, report);

        AbstractMetadata metadata = validateAndStore(md, params(HarvestValidationEnum.XSDVALIDATION, true));

        assertEquals(MetadataValidationStatus.VALID, xsdStatus(metadata));
        assertEquals(0, result.doesNotValidate);
    }

    @Test
    public void storesNothingWithoutValidation() throws Exception {
        AbstractMetadata invalid = validateAndStore(sample("invalidMd.xml"), params(HarvestValidationEnum.NOVALIDATION, false));

        assertTrue(validationRepository.findAllById_MetadataId(invalid.getId()).isEmpty());
        assertEquals(0, result.invalidMetadata);
    }

    @Test
    public void updateWithoutSavingRemovesTheOutdatedStatus() throws Exception {
        AbstractMetadata metadata = validateAndStore(sample("invalidMd.xml"), params(HarvestValidationEnum.NOVALIDATION, true));
        assertTrue(hasRequiredFailure(metadata));

        List<MetadataValidation> validations = HarvesterUtil.validateOrRejectMetadata(context, sample("invalidMd.xml"),
            "iso19139", params(HarvestValidationEnum.NOVALIDATION, false), result);
        HarvesterUtil.storeValidationStatus(context, metadata.getId(), validations, result);

        assertTrue(validationRepository.findAllById_MetadataId(metadata.getId()).isEmpty());
    }

    /**
     * Same sequence as the harvesters: validate the final XML, insert the record, then save the rows.
     */
    private AbstractMetadata validateAndStore(Element xml, AbstractParams params) throws Exception {
        List<MetadataValidation> validations = HarvesterUtil.validateOrRejectMetadata(context, xml, "iso19139", params, result);
        assertNotNull("The record must be accepted", validations);
        AbstractMetadata metadata = injectMetadataInDb(xml, context);
        HarvesterUtil.storeValidationStatus(context, metadata.getId(), validations, result);
        return metadata;
    }

    private static AbstractParams params(HarvestValidationEnum mode, boolean saveStatus) {
        AbstractParams params = mock(AbstractParams.class);
        when(params.getValidate()).thenReturn(mode);
        when(params.isSaveValidationStatus()).thenReturn(saveStatus);
        return params;
    }

    private boolean hasRequiredFailure(AbstractMetadata metadata) {
        return validationRepository.findAllById_MetadataId(metadata.getId()).stream()
            .anyMatch(v -> v.isRequired() && v.getStatus() == MetadataValidationStatus.INVALID);
    }

    private MetadataValidationStatus xsdStatus(AbstractMetadata metadata) {
        List<MetadataValidation> validations = validationRepository.findAllById_MetadataId(metadata.getId());
        MetadataValidation xsd = validations.stream()
            .filter(v -> "xsd".equals(v.getId().getValidationType()))
            .findFirst().orElse(null);
        assertNotNull("No xsd validation stored for record " + metadata.getId() + ": " + validations, xsd);
        return xsd.getStatus();
    }

    private Element sample(String fileName) throws Exception {
        return Xml.loadStream(HarvesterValidationStatusIntegrationTest.class.getResourceAsStream(SAMPLES + fileName));
    }
}
