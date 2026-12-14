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
package org.fao.geonet.kernel.harvest.harvester.arcsde;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import jeeves.server.context.ServiceContext;
import org.fao.geonet.ApplicationContextHolder;
import org.fao.geonet.Logger;
import org.fao.geonet.kernel.DataManager;
import org.fao.geonet.kernel.GeonetworkDataDirectory;
import org.fao.geonet.kernel.datamanager.IMetadataManager;
import org.fao.geonet.kernel.harvest.harvester.AbstractHarvester;
import org.fao.geonet.repository.GroupRepository;
import org.fao.geonet.repository.MetadataCategoryRepository;
import org.fao.geonet.repository.MetadataRepository;
import org.junit.After;
import org.junit.Test;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * A record that is still in ArcSDE but fails to be processed in this run must not be removed
 * locally; only records no longer in the source are.
 */
public class ArcSDEHarvesterTest {

    @After
    public void tearDown() {
        ApplicationContextHolder.clear();
    }

    @Test
    public void failedRecordStillInSourceIsNotDeleted() throws Exception {
        ConfigurableApplicationContext appContext = mock(ConfigurableApplicationContext.class);
        when(appContext.getBean(GeonetworkDataDirectory.class)).thenReturn(mock(GeonetworkDataDirectory.class));
        ApplicationContextHolder.set(appContext);

        ServiceContext context = mock(ServiceContext.class);
        when(context.getBean(MetadataCategoryRepository.class)).thenReturn(mock(MetadataCategoryRepository.class));
        when(context.getBean(GroupRepository.class)).thenReturn(mock(GroupRepository.class));
        MetadataRepository metadataRepository = mock(MetadataRepository.class);
        when(context.getBean(MetadataRepository.class)).thenReturn(metadataRepository);
        // 5 is still in ArcSDE, 7 is not anymore
        when(metadataRepository.findIdsBy(any())).thenReturn(Arrays.asList(5, 7));

        DataManager dataMan = mock(DataManager.class);
        when(dataMan.getMetadataId("uuid-1")).thenReturn("5");
        when(dataMan.autodetectSchema(any(), any())).thenThrow(new IllegalStateException("processing fails"));

        IMetadataManager metadataManager = mock(IMetadataManager.class);

        ArcSDEParams params = new ArcSDEParams(dataMan);
        params.setUuid("harvester-uuid");

        ArcSDEHarvester harvester = new ArcSDEHarvester();
        set(harvester, "context", context);
        set(harvester, "dataMan", dataMan);
        set(harvester, "metadataManager", metadataManager);
        set(harvester, "params", params);
        set(harvester, "log", mock(Logger.class));

        Map<String, String> metadataList = Collections.singletonMap("uuid-1", "<record/>");
        Method align = ArcSDEHarvester.class.getDeclaredMethod("align", Map.class);
        align.setAccessible(true);
        align.invoke(harvester, metadataList);

        verify(metadataManager, never()).deleteMetadata(eq(context), eq("5"), any());
        verify(metadataManager).deleteMetadata(eq(context), eq("7"), any());
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field field = AbstractHarvester.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
