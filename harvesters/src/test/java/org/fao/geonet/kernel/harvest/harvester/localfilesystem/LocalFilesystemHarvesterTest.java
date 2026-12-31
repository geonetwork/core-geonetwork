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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import jeeves.server.context.ServiceContext;
import org.fao.geonet.Logger;
import org.fao.geonet.domain.ISODate;
import org.fao.geonet.domain.Metadata;
import org.fao.geonet.domain.MetadataValidation;
import org.fao.geonet.domain.MetadataValidationId;
import org.fao.geonet.domain.MetadataValidationStatus;
import org.fao.geonet.domain.Pair;
import org.fao.geonet.kernel.DataManager;
import org.fao.geonet.kernel.HarvestValidationEnum;
import org.fao.geonet.kernel.datamanager.IMetadataManager;
import org.fao.geonet.kernel.datamanager.IMetadataUtils;
import org.fao.geonet.kernel.datamanager.IMetadataValidator;
import org.fao.geonet.kernel.harvest.BaseAligner;
import org.fao.geonet.kernel.harvest.harvester.HarvestResult;
import org.fao.geonet.repository.GroupRepository;
import org.fao.geonet.repository.MetadataCategoryRepository;
import org.fao.geonet.repository.MetadataRelationRepository;
import org.fao.geonet.repository.MetadataRepository;
import org.fao.geonet.repository.OperationAllowedRepository;
import org.jdom.Element;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class LocalFilesystemHarvesterTest {
    private static final String LOCAL_ID = "5";
    private static final String HARVESTER_UUID = "harvester-uuid";

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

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

    @Test
    public void rejectedFileIsCountedAndKeepsTheExistingRecord() throws Exception {
        IMetadataManager metadataManager = mock(IMetadataManager.class);

        Element result = harvestFolderWithAnInvalidFile(metadataManager, HarvestValidationEnum.SCHEMATRONVALIDATION, false);

        assertEquals("1", result.getChildText("total"));
        assertEquals("1", result.getChildText("doesNotValidate"));
        assertEquals("0", result.getChildText("updated"));
        assertEquals("0", result.getChildText("removed"));
        verify(metadataManager, never()).deleteMetadata(any(), any(), any());
    }

    @Test
    public void invalidFileThatIsAcceptedIsCountedAsInvalid() throws Exception {
        IMetadataManager metadataManager = mock(IMetadataManager.class);

        Element result = harvestFolderWithAnInvalidFile(metadataManager, HarvestValidationEnum.NOVALIDATION, true);

        assertEquals("1", result.getChildText("updated"));
        assertEquals("1", result.getChildText("invalidMetadata"));
        assertEquals("0", result.getChildText("doesNotValidate"));
    }

    @Test
    public void mefFileThatFailsToImportKeepsTheExistingRecord() throws Exception {
        IMetadataManager metadataManager = mock(IMetadataManager.class);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(folder.newFile("record.mef").toPath()))) {
            zip.putNextEntry(new ZipEntry("metadata.xml"));
            zip.write("<MD_Metadata>".getBytes("UTF-8"));
            zip.putNextEntry(new ZipEntry("info.xml"));
            zip.write("<info><general><uuid>uuid-1</uuid></general></info>".getBytes("UTF-8"));
        }

        Element result = harvestFolder(metadataManager, HarvestValidationEnum.NOVALIDATION, false);

        assertEquals("1", result.getChildText("unretrievable"));
        assertEquals("0", result.getChildText("removed"));
        verify(metadataManager, never()).deleteMetadata(any(), any(), any());
    }

    private Element harvestFolderWithAnInvalidFile(IMetadataManager metadataManager, HarvestValidationEnum validation,
                                                         boolean saveValidationStatus) throws Exception {
        Files.write(folder.newFile("record.xml").toPath(), "<MD_Metadata/>".getBytes("UTF-8"));
        return harvestFolder(metadataManager, validation, saveValidationStatus);
    }

    /**
     * First run of the harvester (no previous result) on the folder, for a record that this harvester already has
     * in the catalogue and is invalid.
     */
    private Element harvestFolder(IMetadataManager metadataManager, HarvestValidationEnum validation,
                                  boolean saveValidationStatus) throws Exception {
        Metadata existing = new Metadata();
        existing.setId(Integer.parseInt(LOCAL_ID));
        existing.getHarvestInfo().setUuid(HARVESTER_UUID);
        existing.getDataInfo().setChangeDate(new ISODate("2020-01-01T00:00:00"));

        DataManager dataMan = mock(DataManager.class);
        when(dataMan.autodetectSchema(any(Element.class), any())).thenReturn("iso19139");
        when(dataMan.extractUUID(any(), any())).thenReturn("uuid-1");
        when(dataMan.getMetadataId("uuid-1")).thenReturn(LOCAL_ID);
        when(dataMan.getMetadataSchema(LOCAL_ID)).thenReturn("iso19139");
        IMetadataUtils metadataUtils = mock(IMetadataUtils.class);
        when(metadataUtils.findOne(LOCAL_ID)).thenReturn(existing);
        when(metadataManager.updateMetadata(any(), anyString(), any(Element.class), anyBoolean(), anyBoolean(), any(),
            any(), anyBoolean(), any())).thenReturn(existing);
        MetadataRepository metadataRepository = mock(MetadataRepository.class);
        when(metadataRepository.findIdsBy(any())).thenReturn(Collections.singletonList(existing.getId()));

        List<MetadataValidation> invalid = Arrays.asList(new MetadataValidation()
            .setId(new MetadataValidationId(existing.getId(), "xsd"))
            .setStatus(MetadataValidationStatus.INVALID));
        IMetadataValidator validator = mock(IMetadataValidator.class);
        when(validator.validateExternalMetadataStatus(any(), any(), any(), any())).thenReturn(Pair.read(invalid, false));

        ServiceContext serviceContext = mock(ServiceContext.class);
        when(serviceContext.getBean(DataManager.class)).thenReturn(dataMan);
        when(serviceContext.getBean(IMetadataUtils.class)).thenReturn(metadataUtils);
        when(serviceContext.getBean(IMetadataManager.class)).thenReturn(metadataManager);
        when(serviceContext.getBean(IMetadataValidator.class)).thenReturn(validator);
        when(serviceContext.getBean(MetadataRepository.class)).thenReturn(metadataRepository);
        MetadataRelationRepository relationRepository = mock(MetadataRelationRepository.class);
        when(serviceContext.getBean(MetadataRelationRepository.class)).thenReturn(relationRepository);
        MetadataCategoryRepository categoryRepository = mock(MetadataCategoryRepository.class);
        when(serviceContext.getBean(MetadataCategoryRepository.class)).thenReturn(categoryRepository);
        GroupRepository groupRepository = mock(GroupRepository.class);
        when(serviceContext.getBean(GroupRepository.class)).thenReturn(groupRepository);
        OperationAllowedRepository operationAllowedRepository = mock(OperationAllowedRepository.class);
        when(serviceContext.getBean(OperationAllowedRepository.class)).thenReturn(operationAllowedRepository);

        LocalFilesystemParams localParams = new LocalFilesystemParams(mock(DataManager.class));
        localParams.setUuid(HARVESTER_UUID);
        localParams.setImportXslt("none");
        localParams.setValidate(validation);
        localParams.setSaveValidationStatus(saveValidationStatus);
        localParams.directoryname = folder.getRoot().getPath();
        localParams.checkFileLastModifiedForUpdate = true;
        LocalFilesystemHarvester harvester = new LocalFilesystemHarvester() {
            {
                setContext(serviceContext);
                params = localParams;
            }
        };

        harvester.doHarvest(mock(Logger.class));

        return harvester.getResult();
    }
}
