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

package org.fao.geonet.api.records;

import jeeves.server.context.ServiceContext;
import org.fao.geonet.ApplicationContextHolder;
import org.fao.geonet.domain.AbstractMetadata;
import org.fao.geonet.domain.Profile;
import org.fao.geonet.domain.ReservedGroup;
import org.fao.geonet.domain.ReservedOperation;
import org.fao.geonet.domain.User;
import org.fao.geonet.events.md.MetadataPreRemove;
import org.fao.geonet.kernel.datamanager.IMetadataOperations;
import org.fao.geonet.kernel.setting.SettingManager;
import org.fao.geonet.kernel.setting.Settings;
import org.fao.geonet.repository.MetadataRepository;
import org.fao.geonet.services.AbstractServiceIntegrationTest;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ApplicationEventMulticaster;
import org.springframework.context.support.AbstractApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class MetadataInsertDeleteApiTest extends AbstractServiceIntegrationTest {

    private static final String BLOCKED_MESSAGE = "Record has an external publication";

    @Autowired
    private WebApplicationContext wac;
    @Autowired
    private MetadataRepository metadataRepository;
    @Autowired
    private IMetadataOperations metadataOperations;
    @Autowired
    private SettingManager settingManager;

    private ServiceContext context;
    private MockMvc mockMvc;
    private ApplicationEventMulticaster multicaster;
    // This Listener is introduced to cover github issue nr 9718
    private final BlockingPreRemoveListener blockingListener = new BlockingPreRemoveListener();

    @Before
    public void setUp() throws Exception {
        context = createServiceContext();
        loginAsAdmin(context);
        mockMvc = MockMvcBuilders.webAppContextSetup(wac).build();

        // Registered at runtime so it doesn't leak into other tests
        multicaster = ApplicationContextHolder.get().getBean(
            AbstractApplicationContext.APPLICATION_EVENT_MULTICASTER_BEAN_NAME, ApplicationEventMulticaster.class);
        multicaster.addApplicationListener(blockingListener);
    }

    @After
    public void removeBlockingListener() {
        multicaster.removeApplicationListener(blockingListener);
    }

    @Test
    public void deleteRecords() throws Exception {
        AbstractMetadata md1 = injectMetadataInDb(getSampleMetadataXml(), context);
        AbstractMetadata md2 = injectMetadataInDb(getSampleMetadataXml(), context);

        deleteRecords(loginAsAdmin(), md1.getUuid(), md2.getUuid())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.numberOfRecords").value(2))
            .andExpect(jsonPath("$.numberOfRecordsProcessed").value(2))
            .andExpect(jsonPath("$.numberOfRecordsWithErrors").value(0));

        assertNull(metadataRepository.findOneByUuid(md1.getUuid()));
        assertNull(metadataRepository.findOneByUuid(md2.getUuid()));
    }

    @Test
    public void deleteRecordsReportsRecordBlockedByListener() throws Exception {
        AbstractMetadata blocked = injectMetadataInDb(getSampleMetadataXml(), context);
        AbstractMetadata deletable = injectMetadataInDb(getSampleMetadataXml(), context);
        blockingListener.blockedUuid = blocked.getUuid();

        deleteRecords(loginAsAdmin(), blocked.getUuid(), deletable.getUuid())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.numberOfRecords").value(2))
            .andExpect(jsonPath("$.numberOfRecordsProcessed").value(1))
            .andExpect(jsonPath("$.numberOfRecordsWithErrors").value(1))
            .andExpect(jsonPath("$.metadataErrors['" + blocked.getId() + "'][0].message").value(BLOCKED_MESSAGE));

        // The blocked record doesn't stop the others from being deleted
        assertNotNull(metadataRepository.findOneByUuid(blocked.getUuid()));
        assertNull(metadataRepository.findOneByUuid(deletable.getUuid()));
    }

    @Test
    public void deleteRecordsReportsPublishedRecordTheEditorCannotDelete() throws Exception {
        User editor = createEditor("editor-batch-delete");
        AbstractMetadata published = injectMetadataInDb(getSampleMetadataXml(), context);
        metadataRepository.update(published.getId(), md -> md.getSourceInfo().setOwner(editor.getId()));
        metadataOperations.setOperation(context, String.valueOf(published.getId()),
            String.valueOf(ReservedGroup.all.getId()), ReservedOperation.view);
        settingManager.setValue(Settings.METADATA_PUBLISHED_DELETE_USERPROFILE, Profile.Administrator.name());

        deleteRecords(loginAs(editor), published.getUuid())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.numberOfRecords").value(1))
            .andExpect(jsonPath("$.numberOfRecordsProcessed").value(0))
            .andExpect(jsonPath("$.numberOfRecordsWithErrors").value(1))
            .andExpect(jsonPath("$.metadataErrors['" + published.getId() + "']").exists())
            .andExpect(jsonPath("$.metadataInfos").isEmpty());

        assertNotNull(metadataRepository.findOneByUuid(published.getUuid()));
    }

    private ResultActions deleteRecords(MockHttpSession session, String... uuids) throws Exception {
        return mockMvc.perform(delete("/srv/api/records")
            .param("uuids", uuids)
            .param("withBackup", "false")
            .session(session)
            .accept(MediaType.APPLICATION_JSON));
    }

    private User createEditor(String username) {
        User user = new User();
        user.setUsername(username);
        user.setProfile(Profile.Editor);
        user.setEnabled(true);
        user.getEmailAddresses().add(username + "@example.com");
        return _userRepo.save(user);
    }

    private static class BlockingPreRemoveListener implements ApplicationListener<MetadataPreRemove> {
        private String blockedUuid;

        @Override
        public void onApplicationEvent(MetadataPreRemove event) {
            if (event.getMd().getUuid().equals(blockedUuid)) {
                throw new IllegalStateException(BLOCKED_MESSAGE);
            }
        }
    }
}
