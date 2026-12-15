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
package org.fao.geonet.kernel.harvest.harvester.localfilesystem;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import jeeves.server.context.ServiceContext;
import org.fao.geonet.domain.AbstractMetadata;
import org.fao.geonet.domain.MetadataType;
import org.fao.geonet.domain.MetadataValidation;
import org.fao.geonet.exceptions.UnAuthorizedException;
import org.fao.geonet.kernel.HarvestValidationEnum;
import org.fao.geonet.kernel.datamanager.IMetadataUtils;
import org.fao.geonet.kernel.datamanager.base.BaseMetadataValidator;
import org.fao.geonet.kernel.harvest.AbstractHarvesterServiceIntegrationTest;
import org.fao.geonet.kernel.harvest.harvester.AbstractParams;
import org.fao.geonet.kernel.harvest.harvester.HarvestResult;
import org.fao.geonet.kernel.harvest.harvester.HarvesterUtil;
import org.fao.geonet.kernel.mef.Importer;
import org.fao.geonet.kernel.mef.MEFLib;
import org.fao.geonet.repository.MetadataValidationRepository;
import org.fao.geonet.schema.iso19139.ISO19139Namespaces;
import org.fao.geonet.utils.Xml;
import org.jdom.Element;
import org.junit.Before;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ContextConfiguration;

/**
 * The local filesystem harvester imports MEF files with the MEF importer: records are validated by the
 * harvester before the importer stores them, so a rejected record never overwrites an existing one.
 */
@ContextConfiguration(inheritLocations = true, locations = "classpath:harvesters-repository-test-context.xml")
public class MefImportValidationIntegrationTest extends AbstractHarvesterServiceIntegrationTest {

    private static final String SAMPLES = "/org/fao/geonet/kernel/harvest/harvester/webdav/";

    @Autowired
    private IMetadataUtils metadataUtils;
    @Autowired
    private MetadataValidationRepository validationRepository;

    private ServiceContext context;
    private HarvestResult result;
    private final List<List<MetadataValidation>> validated = new ArrayList<>();

    @Before
    public void setUpContext() throws Exception {
        context = createServiceContext();
        loginAsAdmin(context);
        result = new HarvestResult();
    }

    @Test
    public void rejectedRecordDoesNotOverwriteTheExistingOne() throws Exception {
        AbstractMetadata existing = injectMetadataInDb(sample("validMd.xml"), context);
        String before = existing.getData();

        try {
            importFile(withUuid(sample("invalidMd.xml"), existing.getUuid()), MEFLib.UuidAction.OVERWRITE,
                HarvestValidationEnum.XSDVALIDATION, false);
            fail("The XSD-invalid record must be rejected");
        } catch (IllegalStateException e) {
            // rejected
        }

        assertEquals(1, result.doesNotValidate);
        assertEquals(before, metadataUtils.findOne(existing.getId()).getData());
    }

    @Test
    public void validationRowsAreSavedForTheImportedRecord() throws Exception {
        Element md = withUuid(sample("invalidMd.xml"), "mef-import-validation-test");

        List<String> ids = importFile(md, MEFLib.UuidAction.GENERATEUUID, HarvestValidationEnum.NOVALIDATION, true);

        assertEquals(1, ids.size());
        List<MetadataValidation> rows = validationRepository.findAllById_MetadataId(Integer.parseInt(ids.get(0)));
        assertTrue("Validation rows must be saved with the imported record id",
            rows.stream().anyMatch(v -> "xsd".equals(v.getId().getValidationType())));
        // The visitor counts imported records whose stored status is invalid: the importer sets the record id
        // on the rows it stores.
        assertTrue(BaseMetadataValidator.hasRequiredFailure(rows));
        assertEquals(Integer.parseInt(ids.get(0)), validated.get(0).get(0).getId().getMetadataId());
    }

    @Test
    public void existingRecordWithSkipPolicyIsNotValidated() throws Exception {
        AbstractMetadata existing = injectMetadataInDb(sample("validMd.xml"), context);

        try {
            importFile(withUuid(sample("invalidMd.xml"), existing.getUuid()), MEFLib.UuidAction.NOTHING,
                HarvestValidationEnum.XSDVALIDATION, false);
            fail("An existing record must not be imported with the NOTHING action");
        } catch (UnAuthorizedException e) {
            // skipped before validation
        }

        assertEquals("The existing record must not be validated (#9432)", 0, result.doesNotValidate);
    }

    /** Same validator as {@code LocalFsHarvesterFileVisitor#processMef}. */
    private List<String> importFile(Element md, MEFLib.UuidAction uuidAction, HarvestValidationEnum mode,
                                    boolean saveStatus) throws Exception {
        AbstractParams params = mock(AbstractParams.class);
        when(params.getValidate()).thenReturn(mode);
        when(params.isSaveValidationStatus()).thenReturn(saveStatus);
        Path file = Files.createTempFile("mef-import", ".xml");
        try {
            Files.write(file, Xml.getString(md).getBytes("UTF-8"));
            return Importer.doImport("single", uuidAction, "_none_", "harvester-uuid", MetadataType.METADATA,
                new String[0], null, false, false, context, file, new ArrayList<>(),
                (schema, xml) -> {
                    List<MetadataValidation> rows = HarvesterUtil.validateOrRejectMetadata(context, xml, schema, params, result);
                    if (rows == null) {
                        throw new IllegalStateException("rejected");
                    }
                    validated.add(rows);
                    return rows;
                });
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private static Element withUuid(Element md, String uuid) throws Exception {
        Xml.selectElement(md, "gmd:fileIdentifier/gco:CharacterString",
            java.util.Arrays.asList(ISO19139Namespaces.GMD, ISO19139Namespaces.GCO)).setText(uuid);
        return md;
    }

    private Element sample(String fileName) throws Exception {
        return Xml.loadStream(MefImportValidationIntegrationTest.class.getResourceAsStream(SAMPLES + fileName));
    }
}
