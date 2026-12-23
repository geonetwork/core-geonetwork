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
package org.fao.geonet.kernel.mef;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import jeeves.server.context.ServiceContext;
import org.fao.geonet.GeonetContext;
import org.fao.geonet.constants.Geonet;
import org.fao.geonet.domain.MetadataType;
import org.fao.geonet.domain.MetadataValidation;
import org.fao.geonet.domain.Source;
import org.fao.geonet.domain.SourceType;
import org.fao.geonet.kernel.AccessManager;
import org.fao.geonet.kernel.datamanager.IMetadataManager;
import org.fao.geonet.kernel.datamanager.IMetadataStatus;
import org.fao.geonet.kernel.datamanager.IMetadataUtils;
import org.fao.geonet.kernel.search.IndexingMode;
import org.fao.geonet.kernel.setting.SettingManager;
import org.fao.geonet.repository.MetadataValidationRepository;
import org.fao.geonet.repository.SourceRepository;
import org.jdom.Element;
import org.junit.Before;
import org.junit.Test;

/**
 * Overwriting a record that has a validation status: the importer validates it again, unless the caller
 * validates the record itself (harvesters), so that a harvested record is not validated twice.
 */
public class ImporterImportRecordTest {

    private static final String UUID = "uuid-1";
    private static final String SOURCE = "harvester-uuid";
    private static final String EXISTING_ID = "5";

    private ServiceContext context;
    private IMetadataManager metadataManager;

    @Before
    public void setUp() throws Exception {
        context = mock(ServiceContext.class);
        GeonetContext gc = mock(GeonetContext.class);
        when(context.getHandlerContext(Geonet.CONTEXT_NAME)).thenReturn(gc);
        when(context.getLanguage()).thenReturn("eng");

        IMetadataUtils metadataUtils = mock(IMetadataUtils.class);
        when(metadataUtils.existsMetadataUuid(UUID)).thenReturn(true);
        when(metadataUtils.getMetadataId(UUID)).thenReturn(EXISTING_ID);
        AccessManager accessManager = mock(AccessManager.class);
        when(accessManager.canEdit(context, EXISTING_ID)).thenReturn(true);
        metadataManager = mock(IMetadataManager.class);

        when(gc.getBean(IMetadataUtils.class)).thenReturn(metadataUtils);
        when(gc.getBean(AccessManager.class)).thenReturn(accessManager);
        when(gc.getBean(IMetadataStatus.class)).thenReturn(mock(IMetadataStatus.class));
        when(gc.getBean(IMetadataManager.class)).thenReturn(metadataManager);
        when(gc.getBean(SettingManager.class)).thenReturn(mock(SettingManager.class));

        SourceRepository sourceRepository = mock(SourceRepository.class);
        Source source = mock(Source.class);
        when(source.getType()).thenReturn(SourceType.harvester);
        when(sourceRepository.findOneByUuid(SOURCE)).thenReturn(source);
        when(context.getBean(SourceRepository.class)).thenReturn(sourceRepository);

        // The existing record has a validation status
        MetadataValidationRepository validationRepository = mock(MetadataValidationRepository.class);
        when(validationRepository.findAllById_MetadataId(Integer.parseInt(EXISTING_ID)))
            .thenReturn(Collections.singletonList(new MetadataValidation()));
        when(context.getBean(MetadataValidationRepository.class)).thenReturn(validationRepository);
    }

    @Test
    public void overwrittenRecordWithStatusIsValidatedAgain() throws Exception {
        Importer.importRecord(UUID, MEFLib.UuidAction.OVERWRITE, records(), "iso19139", 0, SOURCE, "harvester", null,
            context, new ArrayList<>(), null, null, null, MetadataType.METADATA);

        verifyUpdateWithValidate(true);
    }

    @Test
    public void overwrittenRecordIsNotValidatedWhenTheCallerValidatesIt() throws Exception {
        Importer.importRecord(UUID, MEFLib.UuidAction.OVERWRITE, records(), "iso19139", 0, SOURCE, "harvester", null,
            context, new ArrayList<>(), null, null, null, MetadataType.METADATA, false);

        verifyUpdateWithValidate(false);
    }

    private void verifyUpdateWithValidate(boolean validate) throws Exception {
        verify(metadataManager).updateMetadata(eq(context), eq(EXISTING_ID), any(Element.class), eq(validate),
            anyBoolean(), anyString(), isNull(), anyBoolean(), any(IndexingMode.class));
    }

    private static List<Element> records() {
        List<Element> md = new ArrayList<>();
        md.add(new Element("MD_Metadata"));
        return md;
    }
}
