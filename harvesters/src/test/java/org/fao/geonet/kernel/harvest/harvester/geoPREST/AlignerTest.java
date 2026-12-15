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
package org.fao.geonet.kernel.harvest.harvester.geoPREST;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import com.google.common.base.Predicates;
import jeeves.server.context.ServiceContext;
import org.fao.geonet.GeonetContext;
import org.fao.geonet.Logger;
import org.fao.geonet.constants.Geonet;
import org.fao.geonet.domain.ISODate;
import org.fao.geonet.domain.Metadata;
import org.fao.geonet.kernel.DataManager;
import org.fao.geonet.kernel.HarvestValidationEnum;
import org.fao.geonet.kernel.datamanager.IMetadataManager;
import org.fao.geonet.kernel.datamanager.IMetadataUtils;
import org.fao.geonet.kernel.harvest.harvester.HarvestError;
import org.fao.geonet.kernel.harvest.harvester.HarvestResult;
import org.fao.geonet.kernel.harvest.harvester.RecordInfo;
import org.fao.geonet.repository.GroupRepository;
import org.fao.geonet.repository.MetadataCategoryRepository;
import org.fao.geonet.repository.OperationAllowedRepository;
import org.fao.geonet.repository.SimpleMetadata;
import org.fao.geonet.utils.GeonetHttpRequestFactory;
import org.fao.geonet.utils.MockXmlRequest;
import org.jdom.Element;
import org.junit.Test;

public class AlignerTest {
    private static final String HARVESTER_UUID = "harvester-uuid";
    private static final String UUID = "uuid-1";
    private static final String LOCAL_ID = "5";

    @Test
    public void acceptAllUpdateDoesNotDetectTheSchema() throws Exception {
        ServiceContext context = mock(ServiceContext.class);
        GeonetContext gc = mock(GeonetContext.class);
        when(context.getHandlerContext(Geonet.CONTEXT_NAME)).thenReturn(gc);

        DataManager dataMan = mock(DataManager.class);
        when(dataMan.getMetadataId(UUID)).thenReturn(LOCAL_ID);
        when(dataMan.getMetadataSchema(LOCAL_ID)).thenReturn("iso19139");
        when(dataMan.autodetectSchema(any(Element.class), any())).thenThrow(new IllegalStateException("no schema matches"));
        IMetadataManager metadataManager = mock(IMetadataManager.class);
        when(metadataManager.updateMetadata(any(), anyString(), any(Element.class), anyBoolean(), anyBoolean(), any(),
            any(), anyBoolean(), any())).thenReturn(new Metadata());
        when(gc.getBean(DataManager.class)).thenReturn(dataMan);
        when(gc.getBean(IMetadataManager.class)).thenReturn(metadataManager);
        when(context.getBean(IMetadataManager.class)).thenReturn(metadataManager);

        IMetadataUtils metadataUtils = mock(IMetadataUtils.class);
        when(metadataUtils.findAllSimple(HARVESTER_UUID)).thenReturn(Collections.singletonList(
            new SimpleMetadata(Integer.valueOf(LOCAL_ID), UUID, new ISODate("2020-01-01T00:00:00"), 'n')));
        when(context.getBean(IMetadataUtils.class)).thenReturn(metadataUtils);
        when(context.getBean(MetadataCategoryRepository.class)).thenReturn(mock(MetadataCategoryRepository.class));
        when(context.getBean(GroupRepository.class)).thenReturn(mock(GroupRepository.class));
        when(context.getBean(OperationAllowedRepository.class)).thenReturn(mock(OperationAllowedRepository.class));

        MockXmlRequest req = new MockXmlRequest("localhost", 8080, "http");
        req.when(Predicates.alwaysTrue()).thenReturn(new Element("MD_Metadata"));
        GeonetHttpRequestFactory requestFactory = mock(GeonetHttpRequestFactory.class);
        when(requestFactory.createXmlRequest(anyString(), anyInt(), anyString())).thenReturn(req);
        when(context.getBean(GeonetHttpRequestFactory.class)).thenReturn(requestFactory);

        GeoPRESTParams params = new GeoPRESTParams(mock(DataManager.class));
        params.baseUrl = "http://localhost:8080";
        params.setUuid(HARVESTER_UUID);
        params.setImportXslt("none");
        params.setValidate(HarvestValidationEnum.NOVALIDATION);

        List<HarvestError> errors = new ArrayList<>();
        Aligner aligner = new Aligner(new AtomicBoolean(false), mock(Logger.class), context, params);
        HarvestResult result = aligner.align(Collections.singleton(new RecordInfo(UUID, "2026-01-01T00:00:00")), errors);

        assertTrue(errors.isEmpty());
        assertEquals(1, result.updatedMetadata);
        verify(dataMan).indexMetadata(any(String.class), any());
    }
}
