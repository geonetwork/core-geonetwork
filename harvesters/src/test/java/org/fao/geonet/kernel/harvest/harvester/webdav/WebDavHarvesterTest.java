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
package org.fao.geonet.kernel.harvest.harvester.webdav;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import jeeves.server.context.ServiceContext;
import org.fao.geonet.GeonetContext;
import org.fao.geonet.Logger;
import org.fao.geonet.constants.Geonet;
import org.fao.geonet.domain.ISODate;
import org.fao.geonet.domain.Metadata;
import org.fao.geonet.domain.MetadataType;
import org.fao.geonet.kernel.DataManager;
import org.fao.geonet.kernel.HarvestValidationEnum;
import org.fao.geonet.kernel.SchemaManager;
import org.fao.geonet.kernel.datamanager.IMetadataValidator;
import org.fao.geonet.kernel.datamanager.IMetadataManager;
import org.fao.geonet.kernel.harvest.harvester.AbstractParams;
import org.fao.geonet.kernel.harvest.harvester.CategoryMapper;
import org.fao.geonet.kernel.harvest.harvester.GroupMapper;
import org.fao.geonet.kernel.harvest.harvester.HarvestResult;
import org.fao.geonet.kernel.harvest.harvester.RecordInfo;
import org.fao.geonet.repository.MetadataCategoryRepository;
import org.fao.geonet.repository.MetadataRepository;
import org.fao.geonet.repository.OperationAllowedRepository;
import org.jdom.Element;
import org.junit.Before;
import org.junit.Test;

/**
 * Counters of the WebDAV / WAF harvester when a remote record has the UUID of an existing record.
 */
public class WebDavHarvesterTest {

    private static final String SCHEMA = "iso19139";
    private static final String UUID = "uuid-1";

    private ServiceContext context;
    private IMetadataManager metadataManager;
    private DataManager dataMan;
    private WebDavParams params;
    private Harvester harvester;
    private RemoteFile rf;
    private Element md;

    @Before
    public void setUp() throws Exception {
        context = mock(ServiceContext.class);
        GeonetContext gc = mock(GeonetContext.class);
        dataMan = mock(DataManager.class);
        metadataManager = mock(IMetadataManager.class);
        MetadataRepository metadataRepository = mock(MetadataRepository.class);
        when(context.getHandlerContext(Geonet.CONTEXT_NAME)).thenReturn(gc);
        when(gc.getBean(DataManager.class)).thenReturn(dataMan);
        when(gc.getBean(IMetadataManager.class)).thenReturn(metadataManager);
        when(gc.getBean(SchemaManager.class)).thenReturn(mock(SchemaManager.class));
        when(gc.getBean(MetadataRepository.class)).thenReturn(metadataRepository);
        when(context.getBean(OperationAllowedRepository.class)).thenReturn(mock(OperationAllowedRepository.class));
        when(context.getBean(DataManager.class)).thenReturn(dataMan);
        when(context.getBean(IMetadataManager.class)).thenReturn(metadataManager);
        when(context.getBean(MetadataCategoryRepository.class)).thenReturn(mock(MetadataCategoryRepository.class));

        // A remote record whose UUID already exists in the catalogue, from another source.
        md = new Element("MD_Metadata");
        when(dataMan.autodetectSchema(md)).thenReturn(SCHEMA);
        when(dataMan.extractUUID(SCHEMA, md)).thenReturn(UUID);
        when(dataMan.existsMetadataUuid(UUID)).thenReturn(true);
        when(dataMan.setUUID(eq(SCHEMA), anyString(), eq(md))).thenReturn(md);
        Metadata existing = new Metadata();
        existing.setId(5);
        existing.setUuid(UUID);
        existing.getDataInfo().setType(MetadataType.METADATA).setSchemaId(SCHEMA).setChangeDate(new ISODate());
        when(metadataRepository.findOneByUuid(UUID)).thenReturn(existing);
        rf = mock(RemoteFile.class);
        when(rf.getPath()).thenReturn("/records/record.xml");

        params = new WebDavParams(mock(DataManager.class));
        params.setValidate(HarvestValidationEnum.NOVALIDATION);
        params.setOwnerId("1");
        harvester = new Harvester(new AtomicBoolean(false), mock(Logger.class), context, params, new ArrayList<>());
    }

    /** Under the RANDOM policy the record is inserted with a new UUID and counted once. */
    @Test
    public void recordWithRandomUuidIsCountedOnceAsAdded() throws Exception {
        params.setOverrideUuid(AbstractParams.OverrideUuid.RANDOM);
        when(rf.getMetadata(any())).thenReturn(md);
        Metadata inserted = new Metadata();
        inserted.setId(6);
        when(metadataManager.insertMetadata(any(), any(), any(), any(), anyBoolean(), any(), anyBoolean(), any()))
            .thenReturn(inserted);

        HarvestResult result = addMetadata();

        assertEquals(1, result.addedMetadata);
    }

    /** Under the OVERRIDE policy a record that cannot be retrieved again for the update is not counted as updated. */
    @Test
    public void overrideThatFailsIsNotCountedAsUpdated() throws Exception {
        params.setOverrideUuid(AbstractParams.OverrideUuid.OVERRIDE);
        // First retrieval (add) works, the second one (update) fails.
        when(rf.getMetadata(any())).thenReturn(md).thenThrow(new RuntimeException("gone"));

        HarvestResult result = addMetadata();

        assertEquals(0, result.updatedMetadata);
        assertEquals(1, result.unretrievable);
    }

    /** An update of a record of this harvester is counted once as updated. */
    @Test
    public void updateOfOwnRecordIsCountedAsUpdated() throws Exception {
        givenUpdatableRecord();
        when(rf.isMoreRecentThan(anyString())).thenReturn(true);
        when(rf.getMetadata(any())).thenReturn(md);

        assertTrue(updateMetadata(rf, false));

        assertEquals(1, result().updatedMetadata);
        assertEquals(0, result().unchangedMetadata);
    }

    @Test
    public void unchangedOwnRecordIsNotCountedAsUpdated() throws Exception {
        givenUpdatableRecord();
        when(rf.isMoreRecentThan(anyString())).thenReturn(false);

        assertFalse(updateMetadata(rf, false));

        assertEquals(0, result().updatedMetadata);
        assertEquals(1, result().unchangedMetadata);
    }

    @Test
    public void ownRecordThatCannotBeRetrievedIsNotCountedAsUpdated() throws Exception {
        givenUpdatableRecord();
        when(rf.isMoreRecentThan(anyString())).thenReturn(true);
        when(rf.getMetadata(any())).thenThrow(new RuntimeException("gone"));

        assertFalse(updateMetadata(rf, false));

        assertEquals(0, result().updatedMetadata);
        assertEquals(1, result().unretrievable);
    }

    /** WAF: the record is retrieved first to get its change date, then compared with the local one. */
    @Test
    public void newerWafRecordIsCountedAsUpdated() throws Exception {
        givenUpdatableRecord();
        when(dataMan.extractDateModified(SCHEMA, md)).thenReturn("2022-01-01T00:00:00");
        WAFRemoteFile waf = spy(new WAFRemoteFile("http://localhost/record.xml"));
        doReturn(md).when(waf).getMetadata(any());

        assertTrue(updateMetadata(waf, false));

        assertEquals(1, result().updatedMetadata);
        assertEquals(0, result().unchangedMetadata);
    }

    @Test
    public void olderWafRecordIsCountedAsUnchanged() throws Exception {
        givenUpdatableRecord();
        when(dataMan.extractDateModified(SCHEMA, md)).thenReturn("2019-01-01T00:00:00");
        WAFRemoteFile waf = spy(new WAFRemoteFile("http://localhost/record.xml"));
        doReturn(md).when(waf).getMetadata(any());

        assertFalse(updateMetadata(waf, false));

        verify(waf).getMetadata(any());
        assertEquals(0, result().updatedMetadata);
        assertEquals(1, result().unchangedMetadata);
    }

    /**
     * Under the RANDOM policy the record gets a random UUID; when it is then rejected, it must be
     * counted as doesNotValidate only, not as added.
     */
    @Test
    public void rejectedRecordWithRandomUuidIsNotCountedAsAdded() throws Exception {
        params.setOverrideUuid(AbstractParams.OverrideUuid.RANDOM);
        when(rf.getMetadata(any())).thenReturn(md);
        givenAValidationThatFails();

        HarvestResult result = addMetadata();

        assertEquals(1, result.doesNotValidate);
        assertEquals("A rejected record must not be counted as added", 0, result.addedMetadata);
        verify(metadataManager, never()).insertMetadata(any(), any(), any(), any(), anyBoolean(), any(), anyBoolean(), any());
    }

    /**
     * Under the OVERRIDE policy the existing record is updated; when the remote record is rejected,
     * the existing record is left unchanged and the record is not counted as updated.
     */
    @Test
    public void rejectedRecordWithOverridePolicyIsNotUpdated() throws Exception {
        params.setOverrideUuid(AbstractParams.OverrideUuid.OVERRIDE);
        when(rf.getMetadata(any())).thenReturn(md);
        givenAValidationThatFails();

        HarvestResult result = addMetadata();

        assertEquals(1, result.doesNotValidate);
        assertEquals("A rejected record must not be counted as updated", 0, result.updatedMetadata);
        verify(metadataManager, never()).updateMetadata(any(), any(), any(), anyBoolean(), anyBoolean(), any(), any(),
            anyBoolean(), any());
    }

    private void givenAValidationThatFails() {
        params.setValidate(HarvestValidationEnum.SCHEMATRONVALIDATION);
        IMetadataValidator validator = mock(IMetadataValidator.class);
        when(validator.validateExternalMetadataStatus(any(), any(), any(), any()))
            .thenThrow(new IllegalStateException("invalid metadata"));
        when(context.getBean(IMetadataValidator.class)).thenReturn(validator);
    }

    private void givenUpdatableRecord() throws Exception {
        // Populated by align() in production code.
        setHarvesterField("localGroups", mock(GroupMapper.class));
        setHarvesterField("localCateg", mock(CategoryMapper.class));
        when(dataMan.extractDateModified(SCHEMA, md)).thenReturn("2022-01-01T00:00:00");
        when(metadataManager.updateMetadata(any(), anyString(), any(), anyBoolean(), anyBoolean(), any(), any(),
            anyBoolean(), any())).thenReturn(new Metadata());
    }

    private void setHarvesterField(String name, Object value) throws Exception {
        Field f = Harvester.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(harvester, value);
    }

    private boolean updateMetadata(RemoteFile file, boolean force) throws Exception {
        RecordInfo recordInfo = new RecordInfo(UUID, "2020-01-01T00:00:00", SCHEMA, null);
        recordInfo.id = "5";
        Method m = Harvester.class.getDeclaredMethod("updateMetadata", RemoteFile.class, RecordInfo.class, boolean.class);
        m.setAccessible(true);
        return (boolean) m.invoke(harvester, file, recordInfo, force);
    }

    private HarvestResult addMetadata() throws Exception {
        Method addMetadata = Harvester.class.getDeclaredMethod("addMetadata", RemoteFile.class);
        addMetadata.setAccessible(true);
        addMetadata.invoke(harvester, rf);
        return result();
    }

    private HarvestResult result() throws Exception {
        Field field = Harvester.class.getDeclaredField("result");
        field.setAccessible(true);
        return (HarvestResult) field.get(harvester);
    }
}
