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
package org.fao.geonet.kernel.harvest.harvester.geonet.v20;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;

import com.google.common.base.Predicates;
import java.util.concurrent.atomic.AtomicBoolean;

import jeeves.server.context.ServiceContext;
import org.fao.geonet.Logger;
import org.fao.geonet.constants.Edit;
import org.fao.geonet.domain.ISODate;
import org.fao.geonet.domain.Metadata;
import org.fao.geonet.kernel.DataManager;
import org.fao.geonet.kernel.HarvestValidationEnum;
import org.fao.geonet.kernel.datamanager.IMetadataManager;
import org.fao.geonet.kernel.datamanager.IMetadataUtils;
import org.fao.geonet.kernel.datamanager.IMetadataValidator;
import org.fao.geonet.kernel.harvest.harvester.CategoryMapper;
import org.fao.geonet.kernel.harvest.harvester.HarvestResult;
import org.fao.geonet.repository.SimpleMetadata;
import org.fao.geonet.utils.MockXmlRequest;
import org.jdom.Element;
import org.junit.Test;

/**
 * GeoNetwork 2.0 harvester: an update rejected by the validation leaves the local record unchanged.
 */
public class AlignerTest {

    private static final String SITE_ID = "site-1";
    private static final String UUID = "uuid-1";
    private static final String LOCAL_ID = "5";

    @Test
    public void rejectedUpdateIsNotStoredNorReindexed() throws Exception {
        ServiceContext context = mock(ServiceContext.class);
        IMetadataUtils metadataUtils = mock(IMetadataUtils.class);
        when(metadataUtils.findAllSimple(SITE_ID)).thenReturn(Collections.singletonList(
            new SimpleMetadata(Integer.valueOf(LOCAL_ID), UUID, new ISODate("2020-01-01T00:00:00"), 'n')));
        when(context.getBean(IMetadataUtils.class)).thenReturn(metadataUtils);
        IMetadataValidator validator = mock(IMetadataValidator.class);
        when(validator.validateExternalMetadataStatus(any(), any(), any(), any()))
            .thenThrow(new IllegalStateException("invalid metadata"));
        when(context.getBean(IMetadataValidator.class)).thenReturn(validator);

        DataManager dataMan = mock(DataManager.class);
        when(dataMan.existsSchema("iso19139")).thenReturn(true);
        when(dataMan.getMetadataId(UUID)).thenReturn(LOCAL_ID);
        when(dataMan.getMetadataSchema(LOCAL_ID)).thenReturn("iso19139");

        MockXmlRequest req = new MockXmlRequest("localhost", 8080, "http");
        req.when(Predicates.alwaysTrue()).thenReturn(new Element("MD_Metadata"));

        GeonetParams params = new GeonetParams(mock(DataManager.class));
        params.setValidate(HarvestValidationEnum.SCHEMATRONVALIDATION);
        IMetadataManager metadataManager = mock(IMetadataManager.class);

        Aligner aligner = new Aligner(new AtomicBoolean(false), mock(Logger.class), req, params, dataMan,
            metadataManager, context, mock(CategoryMapper.class));
        HarvestResult result = aligner.align(remoteRecord("2026-01-01T00:00:00"), SITE_ID);

        assertEquals(1, result.doesNotValidate);
        assertEquals(0, result.updatedMetadata);
        verify(metadataManager, never()).updateMetadata(any(), anyString(), any(Element.class), anyBoolean(),
            anyBoolean(), any(), any(), anyBoolean(), any());
        verify(dataMan, never()).getCategories(anyString());
        verify(dataMan, never()).indexMetadata(anyString(), any());
    }

    @Test
    public void acceptAllUpdateDoesNotDetectTheSchema() throws Exception {
        ServiceContext context = mock(ServiceContext.class);
        IMetadataUtils metadataUtils = mock(IMetadataUtils.class);
        when(metadataUtils.findAllSimple(SITE_ID)).thenReturn(Collections.singletonList(
            new SimpleMetadata(Integer.valueOf(LOCAL_ID), UUID, new ISODate("2020-01-01T00:00:00"), 'n')));
        when(context.getBean(IMetadataUtils.class)).thenReturn(metadataUtils);

        DataManager dataMan = mock(DataManager.class);
        when(dataMan.existsSchema("iso19139")).thenReturn(true);
        when(dataMan.getMetadataId(UUID)).thenReturn(LOCAL_ID);
        when(dataMan.getMetadataSchema(LOCAL_ID)).thenReturn("iso19139");
        when(dataMan.autodetectSchema(any(Element.class))).thenThrow(new IllegalStateException("no schema matches"));

        MockXmlRequest req = new MockXmlRequest("localhost", 8080, "http");
        req.when(Predicates.alwaysTrue()).thenReturn(new Element("MD_Metadata"));

        GeonetParams params = new GeonetParams(mock(DataManager.class));
        params.setValidate(HarvestValidationEnum.NOVALIDATION);
        IMetadataManager metadataManager = mock(IMetadataManager.class);
        when(metadataManager.updateMetadata(any(), anyString(), any(Element.class), anyBoolean(), anyBoolean(), any(),
            any(), anyBoolean(), any())).thenReturn(new Metadata());

        Aligner aligner = new Aligner(new AtomicBoolean(false), mock(Logger.class), req, params, dataMan,
            metadataManager, context, mock(CategoryMapper.class));
        HarvestResult result = aligner.align(remoteRecord("2026-01-01T00:00:00"), SITE_ID);

        assertEquals(1, result.updatedMetadata);
        verify(dataMan).indexMetadata(anyString(), any());
    }

    private static Element remoteRecord(String changeDate) {
        Element info = new Element("info", Edit.NAMESPACE)
            .addContent(new Element("id").setText("1"))
            .addContent(new Element("uuid").setText(UUID))
            .addContent(new Element("schema").setText("iso19139"))
            .addContent(new Element("changeDate").setText(changeDate));
        return new Element("response").addContent(new Element("metadata").addContent(info));
    }
}
