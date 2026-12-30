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

package org.fao.geonet.listener.metadata.draft;

import org.fao.geonet.domain.MetadataDraft;
import org.fao.geonet.kernel.XmlSerializer;
import org.fao.geonet.kernel.datamanager.IMetadataOperations;
import org.fao.geonet.kernel.search.EsSearchManager;
import org.fao.geonet.kernel.search.submission.DirectDeletionSubmitter;
import org.fao.geonet.repository.MetadataDraftRepository;
import org.fao.geonet.repository.MetadataRatingByIpRepository;
import org.fao.geonet.repository.MetadataStatusRepository;
import org.fao.geonet.repository.MetadataValidationRepository;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@RunWith(MockitoJUnitRunner.class)
public class DraftUtilitiesTest {

    @Mock private EsSearchManager searchManager;
    @Mock private MetadataDraftRepository metadataDraftRepository;
    @Mock private IMetadataOperations metadataOperations;
    @Mock private MetadataRatingByIpRepository metadataRatingByIpRepository;
    @Mock private MetadataValidationRepository metadataValidationRepository;
    @Mock private MetadataStatusRepository metadataStatusRepository;
    @Mock private XmlSerializer xmlSerializer;

    @InjectMocks private DraftUtilities draftUtilities;

    /**
     * The working copy is indexed as "{uuid}-draft": removing it (e.g. when it is
     * merged into the approved record) must delete that document, not "{uuid}".
     */
    @Test
    public void removeDraftDeletesTheWorkingCopyIndexDocument() throws Exception {
        MetadataDraft draft = new MetadataDraft();
        draft.setId(42);
        draft.setUuid("record-uuid");
        when(metadataDraftRepository.existsById(42)).thenReturn(true);

        draftUtilities.removeDraft(draft);

        verify(searchManager).deleteByUuid("record-uuid-draft", DirectDeletionSubmitter.INSTANCE);
        verify(searchManager, never()).deleteByQuery(anyString(), any());
    }
}
