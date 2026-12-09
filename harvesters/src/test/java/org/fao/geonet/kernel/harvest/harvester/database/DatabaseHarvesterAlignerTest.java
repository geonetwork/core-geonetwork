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
package org.fao.geonet.kernel.harvest.harvester.database;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import jeeves.server.context.ServiceContext;
import org.fao.geonet.GeonetContext;
import org.fao.geonet.Logger;
import org.fao.geonet.constants.Geonet;
import org.fao.geonet.domain.Metadata;
import org.fao.geonet.kernel.DataManager;
import org.fao.geonet.kernel.HarvestValidationEnum;
import org.fao.geonet.kernel.datamanager.IMetadataIndexer;
import org.fao.geonet.kernel.datamanager.IMetadataManager;
import org.fao.geonet.kernel.datamanager.IMetadataSchemaUtils;
import org.fao.geonet.kernel.datamanager.IMetadataUtils;
import org.fao.geonet.kernel.harvest.harvester.AbstractParams;
import org.fao.geonet.kernel.harvest.harvester.HarvestResult;
import org.fao.geonet.kernel.harvest.harvester.UUIDMapper;
import org.fao.geonet.repository.MetadataCategoryRepository;
import org.fao.geonet.repository.MetadataRepository;
import org.fao.geonet.repository.OperationAllowedRepository;
import org.jdom.Element;
import org.junit.Before;
import org.junit.Test;

/**
 * Tests the id returned by the database harvester for the {@code RANDOM} UUID collision policy.
 */
public class DatabaseHarvesterAlignerTest {

    private static final String DETECTED_SCHEMA = "iso19139";
    private static final String UUID = "uuid-1";
    private static final String EXISTING_ID = "5";

    private ServiceContext context;
    private IMetadataSchemaUtils metadataSchemaUtils;
    private IMetadataUtils metadataUtils;
    private IMetadataManager metadataManager;
    private DatabaseHarvesterParams params;
    private DatabaseHarvesterAligner aligner;

    @Before
    public void setUp() {
        context = mock(ServiceContext.class);
        metadataSchemaUtils = mock(IMetadataSchemaUtils.class);
        metadataUtils = mock(IMetadataUtils.class);
        metadataManager = mock(IMetadataManager.class);

        GeonetContext gc = mock(GeonetContext.class);
        when(context.getHandlerContext(Geonet.CONTEXT_NAME)).thenReturn(gc);
        when(gc.getBean(DataManager.class)).thenReturn(mock(DataManager.class));
        when(gc.getBean(IMetadataManager.class)).thenReturn(metadataManager);
        when(gc.getBean(IMetadataSchemaUtils.class)).thenReturn(metadataSchemaUtils);
        when(gc.getBean(IMetadataUtils.class)).thenReturn(metadataUtils);
        when(gc.getBean(IMetadataIndexer.class)).thenReturn(mock(IMetadataIndexer.class));
        when(gc.getBean(MetadataRepository.class)).thenReturn(mock(MetadataRepository.class));

        params = new DatabaseHarvesterParams(mock(DataManager.class));
        params.setUuid("harvester-uuid");

        aligner = new DatabaseHarvesterAligner(new AtomicBoolean(false), mock(Logger.class),
            context, params, new ArrayList<>());
    }

    @Test
    public void collidingRecordWithRandomPolicyReturnsIdOfInsertedRecord() throws Exception {
        params.setOverrideUuid(AbstractParams.OverrideUuid.RANDOM);
        params.setValidate(HarvestValidationEnum.NOVALIDATION);
        params.setOwnerId("1");
        Element md = givenARecord();
        givenCollisionFromAnotherSource();

        // Beans used by addMetadata() (categories, privileges) and the inserted record.
        MetadataCategoryRepository metadataCategoryRepository = mock(MetadataCategoryRepository.class);
        when(metadataCategoryRepository.findAll()).thenReturn(new ArrayList<>());
        when(context.getBean(MetadataCategoryRepository.class)).thenReturn(metadataCategoryRepository);
        when(context.getBean(OperationAllowedRepository.class)).thenReturn(mock(OperationAllowedRepository.class));
        when(context.getBean(DataManager.class)).thenReturn(mock(DataManager.class));
        Metadata inserted = new Metadata();
        inserted.setId(42);
        when(metadataManager.insertMetadata(eq(context), any(), any(), any(), anyBoolean(), any(), anyBoolean(), anyBoolean()))
            .thenReturn(inserted);

        String id = aligner.processMetadata(md);

        assertEquals("The id of the record inserted with a random UUID must be returned", "42", id);
        HarvestResult result = harvestResult();
        assertEquals(1, result.datasetUuidExist);
        assertEquals(1, result.addedMetadata);
    }

    private Element givenARecord() throws Exception {
        Element md = new Element("root");
        when(metadataSchemaUtils.autodetectSchema(eq(md), any())).thenReturn(DETECTED_SCHEMA);
        when(metadataUtils.extractUUID(DETECTED_SCHEMA, md)).thenReturn(UUID);
        return md;
    }

    private void givenCollisionFromAnotherSource() throws Exception {
        // Record exists in the catalogue (EXISTING_ID) but does not belong to this harvester.
        when(metadataUtils.getMetadataId(UUID)).thenReturn(EXISTING_ID);
        setLocalUuids(uuidMapperReturning(UUID, null));
    }

    private void setLocalUuids(UUIDMapper mapper) throws Exception {
        Field field = DatabaseHarvesterAligner.class.getDeclaredField("localUuids");
        field.setAccessible(true);
        field.set(aligner, mapper);
    }

    private HarvestResult harvestResult() throws Exception {
        Field field = DatabaseHarvesterAligner.class.getDeclaredField("result");
        field.setAccessible(true);
        return (HarvestResult) field.get(aligner);
    }

    private UUIDMapper uuidMapperReturning(String uuid, String id) {
        UUIDMapper mapper = mock(UUIDMapper.class);
        when(mapper.getID(uuid)).thenReturn(id);
        return mapper;
    }
}
