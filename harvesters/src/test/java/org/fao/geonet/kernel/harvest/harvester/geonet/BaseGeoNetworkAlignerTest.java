//=============================================================================
//===    Copyright (C) 2001-2026 Food and Agriculture Organization of the
//===    United Nations (FAO-UN), United Nations World Food Programme (WFP)
//===    and United Nations Environment Programme (UNEP)
//===
//===    This program is free software; you can redistribute it and/or modify
//===    it under the terms of the GNU General Public License as published by
//===    the Free Software Foundation; either version 2 of the License, or (at
//===    your option) any later version.
//===
//===    This program is distributed in the hope that it will be useful, but
//===    WITHOUT ANY WARRANTY; without even the implied warranty of
//===    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
//===    General Public License for more details.
//===
//===    You should have received a copy of the GNU General Public License
//===    along with this program; if not, write to the Free Software
//===    Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA 02110-1301, USA
//===
//===    Contact: Jeroen Ticheler - FAO - Viale delle Terme di Caracalla 2,
//===    Rome - Italy. email: geonetwork@osgeo.org
//==============================================================================

package org.fao.geonet.kernel.harvest.harvester.geonet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import jeeves.server.ServiceConfig;
import jeeves.server.context.ServiceContext;
import org.fao.geonet.GeonetContext;
import org.fao.geonet.Logger;
import org.fao.geonet.api.records.attachments.Store;
import org.fao.geonet.constants.Geonet;
import org.fao.geonet.domain.Metadata;
import org.fao.geonet.domain.MetadataResourceVisibility;
import org.fao.geonet.domain.userfeedback.RatingsSetting;
import org.fao.geonet.kernel.AccessManager;
import org.fao.geonet.kernel.DataManager;
import org.fao.geonet.kernel.HarvestValidationEnum;
import org.fao.geonet.kernel.datamanager.IMetadataValidator;
import org.fao.geonet.kernel.datamanager.IMetadataIndexer;
import org.fao.geonet.kernel.datamanager.IMetadataManager;
import org.fao.geonet.kernel.datamanager.IMetadataOperations;
import org.fao.geonet.kernel.datamanager.IMetadataUtils;
import org.fao.geonet.kernel.datamanager.IMetadataSchemaUtils;
import org.fao.geonet.kernel.harvest.harvester.AbstractParams;
import org.fao.geonet.kernel.harvest.harvester.HarvestResult;
import org.fao.geonet.kernel.harvest.harvester.RecordInfo;
import org.fao.geonet.kernel.harvest.harvester.UUIDMapper;
import org.fao.geonet.kernel.harvest.harvester.geonet.v4.GeonetParams;
import org.fao.geonet.kernel.setting.SettingManager;
import org.fao.geonet.kernel.setting.Settings;
import org.fao.geonet.repository.GroupRepository;
import org.fao.geonet.repository.MetadataCategoryRepository;
import org.fao.geonet.repository.MetadataRepository;
import org.fao.geonet.repository.OperationAllowedRepository;
import org.jdom.Element;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * Regression tests for {@link BaseGeoNetworkAligner#updateMetadata}: the NullPointerException when a
 * {@link RecordInfo} coming from the local catalog has a {@code null} schema (see #9351), the
 * {@code updatedMetadata} counter with the UUID collision policy OVERRIDE, no MEF resources
 * written / no reindex when the update of an existing record is rejected because it doesn't validate,
 * and privileges handling of the OVERRIDE policy with "append privileges".
 */
public class BaseGeoNetworkAlignerTest {

    private static final String DETECTED_SCHEMA = "iso19139";
    private static final String UUID = "uuid-1";
    private static final String EXISTING_ID = "5";

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private ServiceContext context;
    private DataManager dataMan;
    private IMetadataManager metadataManager;
    private IMetadataIndexer metadataIndexer;
    private MetadataRepository metadataRepository;
    private IMetadataUtils metadataUtils;
    private IMetadataSchemaUtils metadataSchemaUtils;
    private SettingManager settingManager;
    private Store store;
    private GeonetParams params;
    private BaseGeoNetworkAligner<GeonetParams> aligner;
    /** MEF returned by retrieveMEF(); null simulates a retrieval failure. */
    private Path mefFile;

    @Before
    public void setUp() throws Exception {
        GeonetContext geonetContext = mock(GeonetContext.class);
        context = mock(ServiceContext.class);
        when(context.getHandlerContext(Geonet.CONTEXT_NAME)).thenReturn(geonetContext);

        dataMan = mock(DataManager.class);
        metadataManager = mock(IMetadataManager.class);
        metadataIndexer = mock(IMetadataIndexer.class);
        metadataRepository = mock(MetadataRepository.class);
        metadataUtils = mock(IMetadataUtils.class);
        when(metadataUtils.findAllSimple(anyString())).thenReturn(new ArrayList<>());
        metadataSchemaUtils = mock(IMetadataSchemaUtils.class);
        settingManager = mock(SettingManager.class);

        when(geonetContext.getBean(IMetadataIndexer.class)).thenReturn(metadataIndexer);
        when(geonetContext.getBean(IMetadataManager.class)).thenReturn(metadataManager);
        when(geonetContext.getBean(IMetadataOperations.class)).thenReturn(mock(IMetadataOperations.class));
        when(geonetContext.getBean(IMetadataUtils.class)).thenReturn(metadataUtils);
        when(geonetContext.getBean(IMetadataSchemaUtils.class)).thenReturn(metadataSchemaUtils);
        when(geonetContext.getBean(MetadataRepository.class)).thenReturn(metadataRepository);
        when(geonetContext.getBean(SettingManager.class)).thenReturn(settingManager);
        when(geonetContext.getBean(AccessManager.class)).thenReturn(mock(AccessManager.class));
        when(geonetContext.getBean(DataManager.class)).thenReturn(dataMan);

        // Beans looked up directly on the ServiceContext by addPrivileges()/addCategories(),
        // invoked further down in updateMetadata() after the schema comparison being tested.
        when(context.getBean(DataManager.class)).thenReturn(dataMan);
        when(context.getBean(IMetadataManager.class)).thenReturn(metadataManager);
        when(context.getBean(OperationAllowedRepository.class)).thenReturn(mock(OperationAllowedRepository.class));
        MetadataCategoryRepository metadataCategoryRepository = mock(MetadataCategoryRepository.class);
        when(metadataCategoryRepository.findAll()).thenReturn(new ArrayList<>());
        when(context.getBean(MetadataCategoryRepository.class)).thenReturn(metadataCategoryRepository);
        when(context.getLanguage()).thenReturn("eng");

        // Beans used by align() and by the MEF resources handling
        when(context.getBean(IMetadataUtils.class)).thenReturn(metadataUtils);
        GroupRepository groupRepository = mock(GroupRepository.class);
        when(groupRepository.findAll()).thenReturn(new ArrayList<>());
        when(context.getBean(GroupRepository.class)).thenReturn(groupRepository);
        when(context.getBean(ServiceConfig.class)).thenReturn(mock(ServiceConfig.class));
        store = mock(Store.class);
        when(context.getBean("resourceStore", Store.class)).thenReturn(store);

        params = new GeonetParams(mock(DataManager.class));
        params.xslfilter = "";
        params.setValidate(HarvestValidationEnum.NOVALIDATION);

        aligner = new BaseGeoNetworkAligner<GeonetParams>(new AtomicBoolean(false), mock(Logger.class), context, params) {
            @Override
            protected Path retrieveMEF(String uuid) throws IOException {
                if (mefFile == null) {
                    throw new IOException("remote record not retrievable");
                }
                return mefFile;
            }
        };
        // Populated by align() in production code; updateMetadata() is exercised directly here.
        aligner.localUuids = new UUIDMapper(metadataUtils, params.getUuid());
    }

    private Element newInfoElement() {
        Element info = new Element("info");
        info.addContent(new Element(BaseGeoNetworkAligner.GENERAL));
        return info;
    }

    /**
     * Reproduces #9351: a RecordInfo built with the 2-arg constructor (as used when the local
     * catalog entry doesn't carry the schema) has a null {@code schema} field. Comparing it with
     * {@code ri.schema.equals(schema)} throws an NPE; the fix compares the other way around.
     */
    @Test
    public void updateMetadataDoesNotThrowWhenCatalogSchemaIsNull() throws Throwable {
        Metadata metadata = new Metadata();
        when(dataMan.autodetectSchema(any(Element.class), any())).thenReturn(DETECTED_SCHEMA);
        when(metadataRepository.findOneById(1)).thenReturn(metadata);

        RecordInfo ri = new RecordInfo("uuid-1", "2020-01-01T00:00:00");

        invokeUpdateMetadata(ri, "1", new Element("root"), newInfoElement(), true, true);

        assertEquals("Schema mismatch (null vs detected) must be detected and applied",
            DETECTED_SCHEMA, metadata.getDataInfo().getSchemaId());
    }

    @Test
    public void updateMetadataDoesNotFlagSchemaChangeWhenSchemasMatch() throws Throwable {
        Metadata metadata = new Metadata();
        when(dataMan.autodetectSchema(any(Element.class), any())).thenReturn(DETECTED_SCHEMA);
        when(metadataRepository.findOneById(1)).thenReturn(metadata);

        RecordInfo ri = new RecordInfo("uuid-1", "2020-01-01T00:00:00", DETECTED_SCHEMA, null);

        invokeUpdateMetadata(ri, "1", new Element("root"), newInfoElement(), true, true);

        assertNull("Schema already matches, setSchemaId() should not have been called",
            metadata.getDataInfo().getSchemaId());
    }

    @Test
    public void overriddenRecordIsCountedOnceAsUpdated() throws Throwable {
        givenACollidingRecordWithOverridePolicy();
        givenARetrievableMef();
        when(metadataRepository.findOneById(Integer.parseInt(EXISTING_ID))).thenReturn(new Metadata());

        aligner.align(remoteRecords(), new ArrayList<>());

        assertEquals(1, result().datasetUuidExist);
        assertEquals("An overridden record must be counted exactly once as updated",
            1, result().updatedMetadata);
        verify(store).putResource(eq(context), eq(UUID), eq("a.txt"), any(InputStream.class), any(Date.class),
            eq(MetadataResourceVisibility.PUBLIC), eq(true));
    }

    @Test
    public void overriddenRecordThatCannotBeRetrievedIsNotCountedAsUpdated() throws Throwable {
        givenACollidingRecordWithOverridePolicy();
        mefFile = null;

        aligner.align(remoteRecords(), new ArrayList<>());

        assertEquals(1, result().unretrievable);
        assertEquals("A record that was not updated must not be counted as updated",
            0, result().updatedMetadata);
    }

    @Test
    public void recordThatDoesNotValidateIsNotUpdatedNorIndexedNorGetsResources() throws Throwable {
        givenACollidingRecordWithOverridePolicy();
        givenARetrievableMef();
        params.setValidate(HarvestValidationEnum.SCHEMATRONVALIDATION);
        givenAValidationThatFails();

        aligner.align(remoteRecords(), new ArrayList<>());

        assertEquals(1, result().doesNotValidate);
        assertEquals(0, result().updatedMetadata);
        verify(store, never()).putResource(any(), anyString(), anyString(), any(InputStream.class), any(Date.class),
            any(), anyBoolean());
        verify(metadataIndexer, never()).indexMetadata(anyString(), any(), any());
    }

    @Test
    public void newRecordThatDoesNotValidateIsNotIndexed() throws Throwable {
        givenARetrievableMef();
        when(metadataSchemaUtils.existsSchema(DETECTED_SCHEMA)).thenReturn(true);
        when(settingManager.getValue(Settings.SYSTEM_LOCALRATING_ENABLE)).thenReturn(RatingsSetting.BASIC);
        when(metadataUtils.getMetadataId(UUID)).thenReturn(null);
        params.setValidate(HarvestValidationEnum.SCHEMATRONVALIDATION);
        givenAValidationThatFails();

        aligner.align(remoteRecords(), new ArrayList<>());

        assertEquals(1, result().doesNotValidate);
        assertEquals(0, result().addedMetadata);
        verify(store, never()).putResource(any(), anyString(), anyString(), any(InputStream.class), any(Date.class),
            any(), anyBoolean());
        verify(metadataIndexer, never()).indexMetadata(any(), any(), any());
    }

    @Test
    public void overrideAppendsPrivilegesWhenRecordIsOverridden() throws Throwable {
        givenACollidingRecordWithOverridePolicy();
        params.setIfRecordExistAppendPrivileges(true);
        givenARetrievableMef();
        when(metadataRepository.findOneById(Integer.parseInt(EXISTING_ID))).thenReturn(new Metadata());

        aligner.align(remoteRecords(), new ArrayList<>());

        assertEquals(1, result().updatedMetadata);
        assertEquals(1, result().privilegesAppendedOnExistingRecord);
    }

    /**
     * With the OVERRIDE collision policy, a record from another source that is rejected by validation is
     * not overridden, so its privileges must not be changed either.
     */
    @Test
    public void overrideDoesNotAppendPrivilegesWhenRecordIsRejectedByValidation() throws Throwable {
        givenACollidingRecordWithOverridePolicy();
        params.setIfRecordExistAppendPrivileges(true);
        givenARetrievableMef();
        params.setValidate(HarvestValidationEnum.SCHEMATRONVALIDATION);
        givenAValidationThatFails();

        aligner.align(remoteRecords(), new ArrayList<>());

        assertEquals(1, result().doesNotValidate);
        assertEquals("Privileges must not change on a record that was not overridden",
            0, result().privilegesAppendedOnExistingRecord);
    }

    @Test
    public void overrideDoesNotAppendPrivilegesWhenRecordCannotBeRetrieved() throws Throwable {
        givenACollidingRecordWithOverridePolicy();
        params.setIfRecordExistAppendPrivileges(true);
        mefFile = null;

        aligner.align(remoteRecords(), new ArrayList<>());

        assertEquals(1, result().unretrievable);
        assertEquals("Privileges must not change on a record that was not overridden",
            0, result().privilegesAppendedOnExistingRecord);
    }

    @Test
    public void unchangedRecordKeepsItsSavedValidationStatus() throws Throwable {
        params.setSaveValidationStatus(true);
        IMetadataValidator metadataValidator = mock(IMetadataValidator.class);
        when(context.getBean(IMetadataValidator.class)).thenReturn(metadataValidator);
        aligner.localUuids = mock(UUIDMapper.class);
        when(aligner.localUuids.getChangeDate(UUID)).thenReturn("2026-01-01T00:00:00");
        when(metadataRepository.findOneById(Integer.parseInt(EXISTING_ID))).thenReturn(new Metadata());

        RecordInfo ri = new RecordInfo(UUID, "2026-01-01T00:00:00", DETECTED_SCHEMA, null);
        invokeUpdateMetadata(ri, EXISTING_ID, new Element("root"), newInfoElement(), true, false);

        assertEquals(1, result().unchangedMetadata);
        verify(metadataValidator, never()).saveValidationStatus(anyInt(), any());
    }

    private void givenACollidingRecordWithOverridePolicy() throws Exception {
        params.setOverrideUuid(AbstractParams.OverrideUuid.OVERRIDE);
        when(metadataSchemaUtils.existsSchema(DETECTED_SCHEMA)).thenReturn(true);
        when(settingManager.getValue(Settings.SYSTEM_LOCALRATING_ENABLE)).thenReturn(RatingsSetting.BASIC);
        // Record exists in the catalogue but does not belong to this harvester.
        when(metadataUtils.getMetadataId(UUID)).thenReturn(EXISTING_ID);
    }

    /**
     * Writes a MEF v1 containing the record, its info.xml and one public attachment.
     */
    private void givenARetrievableMef() throws Exception {
        when(dataMan.autodetectSchema(any(Element.class), any())).thenReturn(DETECTED_SCHEMA);
        when(metadataUtils.getMetadataUuid(EXISTING_ID)).thenReturn(UUID);

        mefFile = tmp.newFolder().toPath().resolve("record.mef");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(mefFile))) {
            addZipEntry(zip, "metadata.xml", "<root/>");
            addZipEntry(zip, "info.xml", "<info version=\"1.1\">"
                + "<general><schema>" + DETECTED_SCHEMA + "</schema></general>"
                + "<public><file name=\"a.txt\" changeDate=\"2026-01-01T00:00:00\"/></public>"
                + "<private/></info>");
            addZipEntry(zip, "public/a.txt", "attachment");
        }
    }

    private static void addZipEntry(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private SortedSet<RecordInfo> remoteRecords() {
        SortedSet<RecordInfo> records = new TreeSet<>(Comparator.comparing(RecordInfo::getUuid));
        records.add(new RecordInfo(UUID, "2026-01-01T00:00:00", DETECTED_SCHEMA, null));
        return records;
    }

    private HarvestResult result() {
        return aligner.result;
    }

    private void invokeUpdateMetadata(RecordInfo ri, String id, Element md, Element info,
                                      boolean localRating, boolean force) throws Throwable {
        Method method = BaseGeoNetworkAligner.class.getDeclaredMethod("updateMetadata",
            RecordInfo.class, String.class, Element.class, Element.class, boolean.class, boolean.class);
        method.setAccessible(true);
        try {
            method.invoke(aligner, ri, id, md, info, localRating, force);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    private void givenAValidationThatFails() {
        IMetadataValidator metadataValidator = mock(IMetadataValidator.class);
        when(metadataValidator.validateExternalMetadataStatus(any(), any(), any(), any()))
            .thenThrow(new IllegalStateException("invalid metadata"));
        when(context.getBean(IMetadataValidator.class)).thenReturn(metadataValidator);
    }
}
