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

package org.fao.geonet.kernel.datamanager.base;

import org.fao.geonet.domain.AbstractMetadata;
import org.fao.geonet.domain.Metadata;
import org.fao.geonet.domain.MetadataDraft;
import org.fao.geonet.kernel.datamanager.IMetadataUtils;
import org.fao.geonet.kernel.datamanager.draft.DraftMetadataManager;
import org.fao.geonet.kernel.search.EsSearchManager;
import org.fao.geonet.kernel.search.submission.DirectDeletionSubmitter;
import org.fao.geonet.repository.MetadataDraftRepository;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Lives in this package to stub the protected BaseMetadataManager methods.
 * A working copy is indexed as "{uuid}-draft", so deleting it must not remove
 * the approved record's "{uuid}" document (and must remove its own).
 */
public class DraftMetadataManagerDeleteTest {

    private void assertDeletesOwnIndexDocument(AbstractMetadata record, String expectedIndexKey) throws Exception {
        IMetadataUtils metadataUtils = mock(IMetadataUtils.class);
        when(metadataUtils.findOne("42")).thenReturn(record);
        EsSearchManager searchManager = mock(EsSearchManager.class);

        DraftMetadataManager manager = spy(new DraftMetadataManager());
        ReflectionTestUtils.setField(manager, "metadataUtils", metadataUtils);
        ReflectionTestUtils.setField(manager, "metadataDraftRepository", mock(MetadataDraftRepository.class));
        doNothing().when(manager).deleteMetadataFromDB(any(), anyString());
        doReturn(searchManager).when(manager).getSearchManager();

        manager.deleteMetadata(null, "42", DirectDeletionSubmitter.INSTANCE);

        verify(searchManager).deleteByUuid(expectedIndexKey, DirectDeletionSubmitter.INSTANCE);
        verify(searchManager, never()).deleteByQuery(anyString(), any());
    }

    @Test
    public void deletingAWorkingCopyRemovesOnlyItsOwnIndexDocument() throws Exception {
        MetadataDraft draft = new MetadataDraft();
        draft.setId(42);
        draft.setUuid("record-uuid");
        assertDeletesOwnIndexDocument(draft, "record-uuid-draft");
    }

    @Test
    public void deletingAnApprovedRecordRemovesItsIndexDocument() throws Exception {
        Metadata approved = new Metadata();
        approved.setId(42);
        approved.setUuid("record-uuid");
        assertDeletesOwnIndexDocument(approved, "record-uuid");
    }
}
