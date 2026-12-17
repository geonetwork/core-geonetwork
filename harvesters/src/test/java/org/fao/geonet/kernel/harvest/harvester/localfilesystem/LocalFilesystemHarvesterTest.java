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

import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jeeves.server.context.ServiceContext;
import org.fao.geonet.domain.Metadata;
import org.fao.geonet.kernel.DataManager;
import org.fao.geonet.kernel.HarvestValidationEnum;
import org.fao.geonet.kernel.datamanager.IMetadataManager;
import org.fao.geonet.kernel.harvest.BaseAligner;
import org.fao.geonet.kernel.harvest.harvester.HarvestResult;
import org.jdom.Element;
import org.junit.Test;

public class LocalFilesystemHarvesterTest {
    private static final String LOCAL_ID = "5";

    @Test
    public void acceptAllUpdateDoesNotDetectTheSchema() throws Exception {
        ServiceContext serviceContext = mock(ServiceContext.class);
        DataManager dataMan = mock(DataManager.class);
        when(dataMan.getMetadataSchema(LOCAL_ID)).thenReturn("iso19139");
        when(dataMan.autodetectSchema(any(Element.class), any())).thenThrow(new IllegalStateException("no schema matches"));
        IMetadataManager metadataManager = mock(IMetadataManager.class);
        when(metadataManager.updateMetadata(any(), anyString(), any(Element.class), anyBoolean(), anyBoolean(), any(),
            any(), anyBoolean(), any())).thenReturn(new Metadata());
        when(serviceContext.getBean(DataManager.class)).thenReturn(dataMan);
        when(serviceContext.getBean(IMetadataManager.class)).thenReturn(metadataManager);

        LocalFilesystemParams localParams = new LocalFilesystemParams(mock(DataManager.class));
        localParams.setValidate(HarvestValidationEnum.NOVALIDATION);
        LocalFilesystemHarvester harvester = new LocalFilesystemHarvester() {
            {
                setContext(serviceContext);
                params = localParams;
                result = new HarvestResult();
            }
        };

        boolean updated = harvester.updateMetadata(new Element("MD_Metadata"), LOCAL_ID, null, null,
            "2026-01-01T00:00:00", mock(BaseAligner.class), false);

        assertTrue(updated);
        verify(dataMan).indexMetadata(eq(LOCAL_ID), any());
    }
}
