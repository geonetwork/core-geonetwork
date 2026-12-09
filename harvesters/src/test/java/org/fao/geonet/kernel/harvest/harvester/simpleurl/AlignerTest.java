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
package org.fao.geonet.kernel.harvest.harvester.simpleurl;

import com.yammer.metrics.core.Counter;
import jeeves.monitor.MonitorManager;
import jeeves.server.context.ServiceContext;
import org.fao.geonet.GeonetContext;
import org.fao.geonet.Logger;
import org.fao.geonet.constants.Geonet;
import org.fao.geonet.domain.Metadata;
import org.fao.geonet.kernel.DataManager;
import org.fao.geonet.kernel.datamanager.IMetadataIndexer;
import org.fao.geonet.kernel.datamanager.IMetadataManager;
import org.fao.geonet.kernel.datamanager.IMetadataUtils;
import org.fao.geonet.kernel.harvest.harvester.AbstractParams;
import org.fao.geonet.kernel.harvest.harvester.HarvestError;
import org.fao.geonet.kernel.harvest.harvester.HarvestResult;
import org.fao.geonet.kernel.harvest.harvester.UUIDMapper;
import org.fao.geonet.repository.MetadataCategoryRepository;
import org.fao.geonet.repository.OperationAllowedRepository;
import org.jdom.Element;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Counters of the Simple URL harvester aligner when a remote record has the UUID of an existing record.
 */
public class AlignerTest {

    private static final String SCHEMA = "iso19139";
    private static final String UUID = "uuid-1";

    private DataManager dataMan;
    private IMetadataUtils metadataUtils;
    private IMetadataManager metadataManager;
    private UUIDMapper localUuids;
    private SimpleUrlParams params;
    private Aligner aligner;
    private Map<String, Element> records;
    private Collection<HarvestError> errors;

    @Before
    public void setUp() throws Exception {
        ServiceContext context = mock(ServiceContext.class);
        GeonetContext gc = mock(GeonetContext.class);
        dataMan = mock(DataManager.class);
        metadataUtils = mock(IMetadataUtils.class);
        metadataManager = mock(IMetadataManager.class);
        when(context.getHandlerContext(Geonet.CONTEXT_NAME)).thenReturn(gc);
        when(gc.getBean(DataManager.class)).thenReturn(dataMan);
        when(gc.getBean(IMetadataUtils.class)).thenReturn(metadataUtils);
        when(gc.getBean(IMetadataManager.class)).thenReturn(metadataManager);
        when(gc.getBean(IMetadataIndexer.class)).thenReturn(mock(IMetadataIndexer.class));
        when(context.getBean(DataManager.class)).thenReturn(dataMan);
        when(context.getBean(IMetadataManager.class)).thenReturn(metadataManager);
        when(context.getBean(OperationAllowedRepository.class)).thenReturn(mock(OperationAllowedRepository.class));
        when(context.getBean(MetadataCategoryRepository.class)).thenReturn(mock(MetadataCategoryRepository.class));

        // Needed to report errors (HarvestError)
        MonitorManager monitorManager = mock(MonitorManager.class);
        when(monitorManager.getCounter(any())).thenReturn(mock(Counter.class));
        when(context.getBean(MonitorManager.class)).thenReturn(monitorManager);

        Element md = new Element("MD_Metadata");
        records = new LinkedHashMap<>();
        records.put(UUID, md);
        when(dataMan.autodetectSchema(any(), any())).thenReturn(SCHEMA);
        when(dataMan.extractDateModified(eq(SCHEMA), any())).thenReturn("2026-01-01T00:00:00");

        // The UUID exists in the catalogue (id 5) but belongs to another harvester / source.
        when(metadataUtils.getMetadataId(UUID)).thenReturn("5");
        Metadata existing = new Metadata();
        existing.setId(5);
        existing.setUuid(UUID);
        when(metadataUtils.findOneByUuid(UUID)).thenReturn(existing);
        when(metadataManager.updateMetadata(any(), anyString(), any(), anyBoolean(), anyBoolean(), any(), any(),
            anyBoolean(), any())).thenReturn(existing);

        Metadata inserted = new Metadata();
        inserted.setId(6);
        when(metadataManager.insertMetadata(any(), any(), any(), any(), anyBoolean(), any(), anyBoolean(), anyBoolean()))
            .thenReturn(inserted);
        when(dataMan.setUUID(eq(SCHEMA), anyString(), any())).thenReturn(md);

        params = new SimpleUrlParams(mock(DataManager.class));
        params.setOwnerId("1");
        params.setUuid("harvester-uuid");
        errors = new ArrayList<>();
        aligner = new Aligner(new AtomicBoolean(false), context, params, mock(Logger.class));

        // align() would build these from the database: the record is not owned by this harvester.
        localUuids = mock(UUIDMapper.class);
        setField("localUuids", localUuids);
    }

    /** Under the OVERRIDE policy the update is counted once, by updateMetadata. */
    @Test
    public void overriddenRecordIsCountedOnceAsUpdated() throws Exception {
        params.setOverrideUuid(AbstractParams.OverrideUuid.OVERRIDE);

        HarvestResult result = insertOrUpdate();

        assertTrue(errors.isEmpty());
        assertEquals(1, result.datasetUuidExist);
        assertEquals(1, result.updatedMetadata);
    }

    /** Under the SKIP policy the record is only counted as skipped. */
    @Test
    public void skippedRecordIsNotAddedNorUpdated() throws Exception {
        params.setOverrideUuid(AbstractParams.OverrideUuid.SKIP);

        HarvestResult result = insertOrUpdate();

        assertTrue(errors.isEmpty());
        assertEquals(1, result.datasetUuidExist);
        assertEquals(1, result.uuidSkipped);
        assertEquals(0, result.addedMetadata);
        assertEquals(0, result.updatedMetadata);
    }

    /** Under the RANDOM policy the record is inserted with a new UUID and counted once. */
    @Test
    public void recordWithRandomUuidIsCountedOnceAsAdded() throws Exception {
        params.setOverrideUuid(AbstractParams.OverrideUuid.RANDOM);

        HarvestResult result = insertOrUpdate();

        assertTrue(errors.isEmpty());
        assertEquals(1, result.addedMetadata);
        assertEquals(0, result.updatedMetadata);
    }

    @Test
    public void newRecordIsCountedOnceAsAdded() throws Exception {
        when(metadataUtils.getMetadataId(UUID)).thenReturn(null);

        HarvestResult result = insertOrUpdate();

        assertTrue(errors.isEmpty());
        assertEquals(0, result.datasetUuidExist);
        assertEquals(1, result.addedMetadata);
        assertEquals(0, result.updatedMetadata);
        assertEquals(1, result.totalMetadata);
    }

    @Test
    public void recordOfThisHarvesterIsCountedOnceAsUpdated() throws Exception {
        when(localUuids.getID(UUID)).thenReturn("5");

        HarvestResult result = insertOrUpdate();

        assertTrue(errors.isEmpty());
        assertEquals(0, result.datasetUuidExist);
        assertEquals(1, result.updatedMetadata);
        assertEquals(0, result.addedMetadata);
    }

    @Test
    public void emptyRemoteRecordOfThisHarvesterIsCountedAsUnchanged() throws Exception {
        when(localUuids.getID(UUID)).thenReturn("5");
        records.put(UUID, null);

        HarvestResult result = insertOrUpdate();

        assertEquals(1, result.unchangedMetadata);
        assertEquals(0, result.updatedMetadata);
    }

    @Test
    public void emptyRemoteRecordIsCountedAsUnretrievableWhenNew() throws Exception {
        when(metadataUtils.getMetadataId(UUID)).thenReturn(null);
        records.put(UUID, null);

        HarvestResult result = insertOrUpdate();

        assertEquals(1, result.unretrievable);
        assertEquals(0, result.addedMetadata);
    }

    /** A record with an unknown schema is not added. */
    @Test
    public void newRecordWithUnknownSchemaIsNotAdded() throws Exception {
        when(metadataUtils.getMetadataId(UUID)).thenReturn(null);
        when(dataMan.autodetectSchema(any(), any())).thenReturn(null);

        HarvestResult result = insertOrUpdate();

        assertEquals(1, result.unknownSchema);
        assertEquals(0, result.addedMetadata);
    }

    /** A failure while updating is reported as an error and the record is not counted as updated. */
    @Test
    public void failedUpdateIsReportedAndNotCountedAsUpdated() throws Exception {
        params.setOverrideUuid(AbstractParams.OverrideUuid.OVERRIDE);
        when(metadataManager.updateMetadata(any(), anyString(), any(), anyBoolean(), anyBoolean(), any(), any(),
            anyBoolean(), any())).thenThrow(new RuntimeException("boom"));

        HarvestResult result = insertOrUpdate();

        assertEquals(1, errors.size());
        assertEquals(0, result.updatedMetadata);
        assertEquals(0, result.totalMetadata);
        assertEquals(1, result.originalMetadata);
    }

    /** A failure on one record does not stop the next ones. */
    @Test
    public void failureOnOneRecordDoesNotStopTheOthers() throws Exception {
        when(metadataUtils.getMetadataId("uuid-2")).thenReturn(null);
        records.put("uuid-2", new Element("MD_Metadata"));
        params.setOverrideUuid(AbstractParams.OverrideUuid.OVERRIDE);
        when(metadataManager.updateMetadata(any(), anyString(), any(), anyBoolean(), anyBoolean(), any(), any(),
            anyBoolean(), any())).thenThrow(new RuntimeException("boom"));

        HarvestResult result = insertOrUpdate();

        assertEquals(1, errors.size());
        assertEquals(1, result.addedMetadata);
        assertEquals(2, result.originalMetadata);
    }

    private void setField(String name, Object value) throws Exception {
        Field f = Aligner.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(aligner, value);
    }

    private HarvestResult insertOrUpdate() throws Exception {
        Method m = Aligner.class.getDeclaredMethod("insertOrUpdate", Map.class, Collection.class);
        m.setAccessible(true);
        m.invoke(aligner, records, errors);
        return aligner.getResult();
    }
}
