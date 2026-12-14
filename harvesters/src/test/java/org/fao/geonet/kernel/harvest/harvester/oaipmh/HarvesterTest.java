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

package org.fao.geonet.kernel.harvest.harvester.oaipmh;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import com.yammer.metrics.core.Counter;
import jeeves.monitor.MonitorManager;
import jeeves.server.context.ServiceContext;
import org.fao.geonet.GeonetContext;
import org.fao.geonet.Logger;
import org.fao.geonet.constants.Geonet;
import org.fao.geonet.domain.ISODate;
import org.fao.geonet.domain.Metadata;
import org.fao.geonet.kernel.DataManager;
import org.fao.geonet.kernel.datamanager.IMetadataIndexer;
import org.fao.geonet.kernel.datamanager.IMetadataManager;
import org.fao.geonet.kernel.datamanager.IMetadataUtils;
import org.fao.geonet.kernel.harvest.harvester.AbstractParams;
import org.fao.geonet.kernel.harvest.harvester.HarvestResult;
import org.fao.geonet.repository.GroupRepository;
import org.fao.geonet.repository.MetadataCategoryRepository;
import org.fao.geonet.utils.XmlRequest;
import org.fao.oaipmh.responses.Header;
import org.junit.Before;
import org.junit.Test;

/**
 * The {@code updatedMetadata} counter of the OAI-PMH harvester must only be incremented by
 * {@code updateMetadata()} when the local record was actually updated, never by the caller.
 */
public class HarvesterTest {

    private static final String UUID = "uuid-1";

    private ServiceContext context;
    private IMetadataUtils metadataUtils;
    private OaiPmhParams params;
    private Harvester harvester;

    @Before
    public void setUp() {
        context = mock(ServiceContext.class);
        metadataUtils = mock(IMetadataUtils.class);

        GeonetContext gc = mock(GeonetContext.class);
        when(context.getHandlerContext(Geonet.CONTEXT_NAME)).thenReturn(gc);
        when(gc.getBean(DataManager.class)).thenReturn(mock(DataManager.class));
        when(gc.getBean(IMetadataManager.class)).thenReturn(mock(IMetadataManager.class));
        when(gc.getBean(IMetadataIndexer.class)).thenReturn(mock(IMetadataIndexer.class));
        when(gc.getBean(IMetadataUtils.class)).thenReturn(metadataUtils);

        // Beans used by align() (mappers) and by HarvestError (monitoring counter)
        when(context.getBean(IMetadataUtils.class)).thenReturn(metadataUtils);
        GroupRepository groupRepository = mock(GroupRepository.class);
        when(groupRepository.findAll()).thenReturn(new ArrayList<>());
        when(context.getBean(GroupRepository.class)).thenReturn(groupRepository);
        MetadataCategoryRepository categoryRepository = mock(MetadataCategoryRepository.class);
        when(categoryRepository.findAll()).thenReturn(new ArrayList<>());
        when(context.getBean(MetadataCategoryRepository.class)).thenReturn(categoryRepository);
        MonitorManager monitorManager = mock(MonitorManager.class);
        when(monitorManager.getCounter(any())).thenReturn(mock(Counter.class));
        when(context.getBean(MonitorManager.class)).thenReturn(monitorManager);

        params = new OaiPmhParams(mock(DataManager.class));
        params.xslfilter = "";

        harvester = new Harvester(new AtomicBoolean(false), mock(Logger.class), context, params, new ArrayList<>());
    }

    @Test
    public void overriddenRecordThatCannotBeRetrievedIsNotCountedAsUpdated() throws Throwable {
        params.setOverrideUuid(AbstractParams.OverrideUuid.OVERRIDE);
        // Record exists in the catalogue but belongs to another harvester.
        when(metadataUtils.getMetadataId(UUID)).thenReturn("5");
        when(metadataUtils.findOneByUuid(UUID)).thenReturn(new Metadata().setId(5));
        // Make the GetRecord request fail before reaching the remote server.
        when(context.getAppPath()).thenThrow(new IllegalStateException("remote not reachable"));

        invokeAlign(Collections.singleton(remoteRecord()));

        HarvestResult result = harvestResult();
        assertEquals(1, result.datasetUuidExist);
        assertEquals(1, result.unretrievable);
        assertEquals("A record that was not updated must not be counted as updated",
            0, result.updatedMetadata);
    }

    private RecordInfo remoteRecord() {
        Header header = new Header();
        header.setIdentifier(UUID);
        header.setDateStamp(new ISODate("2026-01-01T00:00:00"));
        return new RecordInfo(header, "oai_dc");
    }

    private void invokeAlign(Set<RecordInfo> records) throws Throwable {
        Method method = Harvester.class.getDeclaredMethod("align", XmlRequest.class, Set.class);
        method.setAccessible(true);
        try {
            method.invoke(harvester, null, records);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    private HarvestResult harvestResult() throws Exception {
        Field field = Harvester.class.getDeclaredField("result");
        field.setAccessible(true);
        return (HarvestResult) field.get(harvester);
    }
}
