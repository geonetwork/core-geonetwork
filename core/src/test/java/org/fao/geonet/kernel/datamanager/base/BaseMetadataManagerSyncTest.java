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

import jeeves.server.context.ServiceContext;
import org.fao.geonet.domain.AbstractMetadata;
import org.fao.geonet.domain.AbstractMetadata_;
import org.fao.geonet.domain.ISODate;
import org.fao.geonet.domain.Pair;
import org.fao.geonet.kernel.datamanager.IMetadataUtils;
import org.fao.geonet.kernel.search.EsSearchManager;
import org.fao.geonet.kernel.search.index.BatchOpsMetadataReindexer;
import org.fao.geonet.kernel.setting.SettingManager;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.mockito.MockedConstruction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import javax.persistence.metamodel.SingularAttribute;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests the orphan cleanup of {@link BaseMetadataManager#synchronizeDbWithIndex(ServiceContext)}.
 */
public class BaseMetadataManagerSyncTest {

    private static final ISODate CHANGE_DATE = new ISODate("2026-01-01T10:00:00");

    private static SingularAttribute<AbstractMetadata, Integer> previousIdAttribute;

    private EsSearchManager searchManager;

    @BeforeClass
    @SuppressWarnings("unchecked")
    public static void stubMetamodel() {
        // the JPA metamodel is only populated by Hibernate, and the sort needs it
        previousIdAttribute = AbstractMetadata_.id;
        SingularAttribute<AbstractMetadata, Integer> idAttribute = mock(SingularAttribute.class);
        when(idAttribute.getName()).thenReturn("id");
        AbstractMetadata_.id = idAttribute;
    }

    @AfterClass
    public static void restoreMetamodel() {
        AbstractMetadata_.id = previousIdAttribute;
    }

    /**
     * Wires a manager whose database holds the given records and whose index holds the
     * given change dates, keyed by the record internal identifier.
     */
    private BaseMetadataManager managerWith(List<Pair<Integer, ISODate>> dbRecords,
                                            Map<String, String> indexedChangeDates) throws Exception {
        searchManager = mock(EsSearchManager.class);
        when(searchManager.getDocsChangeDate()).thenReturn(new HashMap<>(indexedChangeDates));

        IMetadataUtils metadataUtils = mock(IMetadataUtils.class);
        when(metadataUtils.findAllIdsAndChangeDates(any(Pageable.class)))
            .thenAnswer(invocation -> {
                Pageable pageable = invocation.getArgument(0);
                return pageable.getPageNumber() == 0
                    ? new PageImpl<>(dbRecords)
                    : new PageImpl<>(Collections.<Pair<Integer, ISODate>>emptyList());
            });

        SettingManager settingManager = mock(SettingManager.class);
        when(settingManager.getSiteId()).thenReturn("test-site");

        BaseMetadataManager manager = new BaseMetadataManager();
        ReflectionTestUtils.setField(manager, "searchManager", searchManager);
        ReflectionTestUtils.setField(manager, "metadataUtils", metadataUtils);
        ReflectionTestUtils.setField(manager, "settingManager", settingManager);
        return manager;
    }

    private void synchronize(BaseMetadataManager manager) throws Exception {
        // the reindexer is built with new(), so it is stubbed rather than injected
        try (MockedConstruction<BatchOpsMetadataReindexer> ignored =
                 mockConstruction(BatchOpsMetadataReindexer.class)) {
            manager.synchronizeDbWithIndex(mock(ServiceContext.class));
        }
    }

    @Test
    public void aRecordWhoseIndexedDocumentHasNoChangeDateIsNotDeleted() throws Exception {
        // an indexing error placeholder carries the record id but no change date
        Map<String, String> index = new HashMap<>();
        index.put("123", null);

        BaseMetadataManager manager = managerWith(
            Collections.singletonList(Pair.read(123, CHANGE_DATE)), index);
        synchronize(manager);

        verify(searchManager, never()).deleteByQuery(anyString(), any());
    }

    @Test
    public void aDocumentWithNoRecordInTheDatabaseIsDeleted() throws Exception {
        Map<String, String> index = new HashMap<>();
        index.put("123", CHANGE_DATE.toString());
        index.put("999", CHANGE_DATE.toString());

        BaseMetadataManager manager = managerWith(
            Collections.singletonList(Pair.read(123, CHANGE_DATE)), index);
        synchronize(manager);

        verify(searchManager, times(1)).deleteByQuery(eq("+id:999"), any());
    }
}
