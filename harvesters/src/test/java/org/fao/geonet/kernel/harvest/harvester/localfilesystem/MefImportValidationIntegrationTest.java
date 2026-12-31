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

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import jeeves.server.context.ServiceContext;
import org.fao.geonet.Logger;
import org.fao.geonet.domain.AbstractMetadata;
import org.fao.geonet.domain.MetadataType;
import org.fao.geonet.domain.MetadataValidation;
import org.fao.geonet.exceptions.UnAuthorizedException;
import org.fao.geonet.kernel.DataManager;
import org.fao.geonet.kernel.GeonetworkDataDirectory;
import org.fao.geonet.kernel.HarvestValidationEnum;
import org.fao.geonet.kernel.datamanager.IMetadataManager;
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
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ContextConfiguration;

/**
 * The local filesystem harvester imports MEF files with the MEF importer: records are validated by the
 * harvester before the importer stores them, so a rejected record never overwrites an existing one.
 */
@ContextConfiguration(inheritLocations = true, locations = "classpath:harvesters-repository-test-context.xml")
public class MefImportValidationIntegrationTest extends AbstractHarvesterServiceIntegrationTest {

    private static final String SAMPLES = "/org/fao/geonet/kernel/harvest/harvester/webdav/";
    private static final String FEATURE_CATALOGUE =
        "<gfc:FC_FeatureCatalogue xmlns:gfc=\"http://www.isotc211.org/2005/gfc\"/>";
    private static final String HARVESTER_UUID = "mef-harvester-uuid";

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Autowired
    private IMetadataManager metadataManager;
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

    @Test
    public void existingRecordsOfARejectedMefAreKept() throws Exception {
        HarvestResult harvestResult = visitMef2WithExistingRecords(AbstractParams.OverrideUuid.OVERRIDE, true);

        assertEquals(1, harvestResult.doesNotValidate);
    }

    @Test
    public void existingRecordsOfASkippedMefAreKept() throws Exception {
        HarvestResult harvestResult = visitMef2WithExistingRecords(AbstractParams.OverrideUuid.SKIP, true);

        assertEquals(1, harvestResult.uuidSkipped);
        assertEquals(0, harvestResult.doesNotValidate);
    }

    /** info.xml is optional in MEF 2: the UUID is read from the metadata. */
    @Test
    public void existingRecordsOfARejectedMefWithoutInfoAreKept() throws Exception {
        HarvestResult harvestResult = visitMef2WithExistingRecords(AbstractParams.OverrideUuid.OVERRIDE, false);

        assertEquals(1, harvestResult.doesNotValidate);
    }

    /** The importer ignores the files with an unknown schema, and doesn't check the file extension. */
    @Test
    public void existingRecordBesidesFilesWithUnknownSchemaIsKept() throws Exception {
        AbstractMetadata existing = harvestedRecord();

        LocalFsHarvesterFileVisitor visitor = visit(params(AbstractParams.OverrideUuid.OVERRIDE), mef(
            "record/metadata/a.xml", "<foo/>",
            "record/metadata/metadata.XML", invalidRecord(existing.getUuid()),
            "record/metadata/z.xml", "<foo/>"));

        assertEquals(1, visitor.getResult().doesNotValidate);
        assertEquals(Collections.singleton(existing.getId()), visitor.getListOfRecords());
    }

    @Test
    public void existingRecordOfAMef2WithBrokenInfoIsKept() throws Exception {
        AbstractMetadata existing = harvestedRecord();

        LocalFsHarvesterFileVisitor visitor = visit(params(AbstractParams.OverrideUuid.OVERRIDE), mef(
            "record/metadata/metadata.xml", invalidRecord(existing.getUuid()),
            "record/info.xml", "<info><general>"));

        assertEquals(1, visitor.getResult().unretrievable);
        assertEquals(Collections.singleton(existing.getId()), visitor.getListOfRecords());
    }

    @Test
    public void existingRecordOfARejectedMef1IsKept() throws Exception {
        AbstractMetadata existing = harvestedRecord();

        LocalFsHarvesterFileVisitor visitor = visit(params(AbstractParams.OverrideUuid.OVERRIDE), mef(
            "metadata.xml", invalidRecord(existing.getUuid()),
            "info.xml", info(existing.getUuid())));

        assertEquals(1, visitor.getResult().doesNotValidate);
        assertEquals(Collections.singleton(existing.getId()), visitor.getListOfRecords());
    }

    @Test
    public void existingRecordOfAMef1WithoutInfoIsKept() throws Exception {
        AbstractMetadata existing = harvestedRecord();

        LocalFsHarvesterFileVisitor visitor = visit(params(AbstractParams.OverrideUuid.OVERRIDE), mef(
            "metadata.xml", invalidRecord(existing.getUuid())));

        assertEquals(1, visitor.getResult().unretrievable);
        assertEquals(Collections.singleton(existing.getId()), visitor.getListOfRecords());
    }

    /** Without info.xml the importer reads the UUID after the XSL transformation. */
    @Test
    public void existingRecordIsFoundWithTheUuidSetByTheXslTransformation() throws Exception {
        AbstractMetadata existing = harvestedRecord();
        String xslt = "schema:iso19139:convert/mef-test-set-uuid";
        Path xsltFile = context.getBean(GeonetworkDataDirectory.class).getXsltConversion(xslt);
        Files.createDirectories(xsltFile.getParent());
        Files.write(xsltFile, ("<xsl:stylesheet version=\"2.0\" xmlns:xsl=\"http://www.w3.org/1999/XSL/Transform\""
            + " xmlns:gmd=\"" + ISO19139Namespaces.GMD.getURI() + "\" xmlns:gco=\"" + ISO19139Namespaces.GCO.getURI() + "\">"
            + "<xsl:template match=\"@*|node()\"><xsl:copy><xsl:apply-templates select=\"@*|node()\"/></xsl:copy></xsl:template>"
            + "<xsl:template match=\"gmd:fileIdentifier/gco:CharacterString\"><xsl:copy>" + existing.getUuid()
            + "</xsl:copy></xsl:template></xsl:stylesheet>").getBytes(StandardCharsets.UTF_8));
        try {
            LocalFilesystemParams params = params(AbstractParams.OverrideUuid.OVERRIDE);
            params.setImportXslt(xslt);

            LocalFsHarvesterFileVisitor visitor = visit(params, mef(
                "record/metadata/metadata.xml", invalidRecord("uuid-before-the-transformation")));

            assertEquals(1, visitor.getResult().doesNotValidate);
            assertEquals(Collections.singleton(existing.getId()), visitor.getListOfRecords());
        } finally {
            Files.deleteIfExists(xsltFile);
        }
    }

    /** The feature catalogue is stored as another record, with a generated UUID that is not in the file. */
    @Test
    public void featureCatalogueOfASkippedMefIsKept() throws Exception {
        String uuid = "mef-with-feature-catalogue";
        LocalFilesystemParams params = params(AbstractParams.OverrideUuid.SKIP);
        Path mefFile = mef(
            "record/metadata/metadata.xml", validRecord(uuid),
            "record/applschema/metadata.xml", FEATURE_CATALOGUE,
            "record/info.xml", info(uuid));

        LocalFsHarvesterFileVisitor firstHarvest = visit(params, mefFile);
        assertEquals("The record and its feature catalogue must be imported", 2, firstHarvest.getListOfRecords().size());

        LocalFsHarvesterFileVisitor secondHarvest = visit(params, mefFile);
        assertEquals(1, secondHarvest.getResult().uuidSkipped);
        assertEquals(firstHarvest.getListOfRecords(), secondHarvest.getListOfRecords());
    }

    /** The record is updated, but the import fails before its new feature catalogue is stored. */
    @Test
    public void featureCatalogueIsKeptWhenTheNewOneFailsToImport() throws Exception {
        String uuid = "mef-with-wrong-feature-catalogue";
        LocalFilesystemParams params = params(AbstractParams.OverrideUuid.OVERRIDE);

        LocalFsHarvesterFileVisitor firstHarvest = visit(params, mef(
            "record/metadata/metadata.xml", validRecord(uuid),
            "record/applschema/metadata.xml", FEATURE_CATALOGUE,
            "record/info.xml", info(uuid)));
        assertEquals("The record and its feature catalogue must be imported", 2, firstHarvest.getListOfRecords().size());

        LocalFsHarvesterFileVisitor secondHarvest = visit(params, mef(
            "record/metadata/metadata.xml", validRecord(uuid),
            "record/applschema/metadata.xml", "<foo/>",
            "record/info.xml", info(uuid)));
        assertEquals(1, secondHarvest.getResult().unretrievable);
        assertEquals(firstHarvest.getListOfRecords(), secondHarvest.getListOfRecords());
    }

    /**
     * The first record is imported with a new feature catalogue in each harvest, and the second one is rejected: the
     * feature catalogues of the previous harvests must not be kept.
     */
    @Test
    public void replacedFeatureCatalogueOfAPartiallyImportedMefIsNotKept() throws Exception {
        LocalFilesystemParams params = params(AbstractParams.OverrideUuid.OVERRIDE);
        // The zip file system lists the last folder first
        Path mefFile = mef(
            "invalid/metadata/metadata.xml", invalidRecord("partial-mef-invalid"),
            "invalid/info.xml", info("partial-mef-invalid"),
            "valid/metadata/metadata.xml", validRecord("partial-mef-valid"),
            "valid/applschema/metadata.xml", FEATURE_CATALOGUE,
            "valid/info.xml", info("partial-mef-valid"));

        for (int harvest = 1; harvest <= 3; harvest++) {
            LocalFsHarvesterFileVisitor visitor = visit(params, mefFile);

            assertEquals(1, visitor.getResult().doesNotValidate);
            assertEquals("The first record and its feature catalogue must be imported", 2, visitor.getResult().addedMetadata);
            assertEquals("Harvest " + harvest, 2, visitor.getListOfRecords().size());
        }
    }

    /**
     * Visits a MEF 2 file with two XSD-invalid records, both already in the catalogue. The import stops at the first
     * one, but both must be in the list of records that the harvester doesn't remove at the end of the harvest.
     */
    private HarvestResult visitMef2WithExistingRecords(AbstractParams.OverrideUuid policy, boolean withInfo) throws Exception {
        AbstractMetadata first = harvestedRecord();
        AbstractMetadata second = harvestedRecord();
        harvestedRecord(); // not in the file: must not be in the list

        List<String> entries = new ArrayList<>();
        for (AbstractMetadata record : Arrays.asList(first, second)) {
            String uuid = record.getUuid();
            entries.addAll(Arrays.asList(uuid + "/metadata/metadata.xml", invalidRecord(uuid)));
            if (withInfo) {
                entries.addAll(Arrays.asList(uuid + "/info.xml", info(uuid)));
            }
        }

        LocalFsHarvesterFileVisitor visitor = visit(params(policy), mef(entries.toArray(new String[0])));

        assertEquals(0, visitor.getResult().unretrievable);
        assertEquals(new HashSet<>(Arrays.asList(first.getId(), second.getId())), visitor.getListOfRecords());
        return visitor.getResult();
    }

    private LocalFsHarvesterFileVisitor visit(LocalFilesystemParams params, Path mefFile) throws Exception {
        LocalFilesystemHarvester harvester = mock(LocalFilesystemHarvester.class);
        when(harvester.getLogger()).thenReturn(mock(Logger.class));
        try (LocalFsHarvesterFileVisitor visitor =
                 new LocalFsHarvesterFileVisitor(new AtomicBoolean(false), context, params, harvester)) {
            visitor.visitFile(mefFile, Files.readAttributes(mefFile, BasicFileAttributes.class));
            return visitor;
        }
    }

    private LocalFilesystemParams params(AbstractParams.OverrideUuid policy) {
        LocalFilesystemParams params = new LocalFilesystemParams(context.getBean(DataManager.class));
        params.setUuid(HARVESTER_UUID);
        params.setImportXslt("none");
        params.setOwnerId("1");
        params.setOwnerIdGroup("2");
        params.setOverrideUuid(policy);
        params.setValidate(HarvestValidationEnum.XSDVALIDATION);
        params.recordType = "n";
        return params;
    }

    /** @param entries the path and the content of each file of the MEF, alternated. */
    private Path mef(String... entries) throws Exception {
        Path mefFile = folder.newFolder().toPath().resolve("records.zip");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(mefFile))) {
            for (int i = 0; i < entries.length; i += 2) {
                zip.putNextEntry(new ZipEntry(entries[i]));
                zip.write(entries[i + 1].getBytes(StandardCharsets.UTF_8));
            }
        }
        return mefFile;
    }

    private static String info(String uuid) {
        return "<info version=\"1.1\"><general><uuid>" + uuid + "</uuid><schema>iso19139</schema></general>"
            + "<categories/><privileges/><public/><private/></info>";
    }

    private String validRecord(String uuid) throws Exception {
        return Xml.getString(withUuid(sample("validMd.xml"), uuid));
    }

    private String invalidRecord(String uuid) throws Exception {
        return Xml.getString(withUuid(sample("invalidMd.xml"), uuid));
    }

    private AbstractMetadata harvestedRecord() throws Exception {
        AbstractMetadata metadata = injectMetadataInDb(sample("validMd.xml"), context);
        metadata.getHarvestInfo().setHarvested(true).setUuid(HARVESTER_UUID);
        return metadataManager.save(metadata);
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
            Arrays.asList(ISO19139Namespaces.GMD, ISO19139Namespaces.GCO)).setText(uuid);
        return md;
    }

    private Element sample(String fileName) throws Exception {
        return Xml.loadStream(MefImportValidationIntegrationTest.class.getResourceAsStream(SAMPLES + fileName));
    }
}
