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

import com.google.common.base.Optional;
import jeeves.server.UserSession;
import jeeves.server.context.ServiceContext;
import org.fao.geonet.kernel.SchemaManager;
import org.fao.geonet.kernel.ThesaurusManager;
import org.fao.geonet.kernel.UpdateDatestamp;
import org.fao.geonet.kernel.setting.SettingManager;
import org.jdom.Attribute;
import org.jdom.Element;
import org.junit.Before;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Tests the update-fixed-info environment extension point of {@link BaseMetadataManager}.
 */
public class BaseMetadataManagerEnvTest {

    private static final List<String> EXPECTED_CHILDREN = Arrays.asList(
        "id", "uuid", "thesaurus", "schemaLocation", "newRecord", "changeDate", "createDate",
        "siteURL", "nodeURL", "node", "system");

    private ServiceContext context;

    @Before
    public void setUp() throws Exception {
        context = mock(ServiceContext.class);
        when(context.getNodeId()).thenReturn("srv");

        UserSession session = mock(UserSession.class);
        when(session.isAuthenticated()).thenReturn(false);
        when(context.getUserSession()).thenReturn(session);
    }

    private void wire(BaseMetadataManager manager) throws Exception {
        ThesaurusManager thesaurusManager = mock(ThesaurusManager.class);
        when(thesaurusManager.buildResultfromThTable(context)).thenReturn(new Element("thesaurus"));

        SchemaManager schemaManager = mock(SchemaManager.class);
        when(schemaManager.getSchemaLocation("iso19139", context))
            .thenReturn(new Attribute("schemaLocation", "http://example.org/iso19139.xsd"));

        SettingManager settingManager = mock(SettingManager.class);
        when(settingManager.getSiteURL(context)).thenReturn("http://localhost:8080/geonetwork/srv/eng/");
        when(settingManager.getNodeURL()).thenReturn("http://localhost:8080/geonetwork/srv/");
        when(settingManager.getAllAsXML(true)).thenReturn(new Element("config").addContent(new Element("system")));

        ReflectionTestUtils.setField(manager, "thesaurusManager", thesaurusManager);
        ReflectionTestUtils.setField(manager, "schemaManager", schemaManager);
        ReflectionTestUtils.setField(manager, "settingManager", settingManager);
    }

    private Element buildEnv(BaseMetadataManager manager) throws Exception {
        wire(manager);
        return manager.buildUpdateFixedInfoEnv("iso19139", Optional.absent(), "test-uuid", null,
            UpdateDatestamp.YES, null, context);
    }

    private static List<String> childNames(Element env) {
        List<?> children = env.getChildren();
        return children.stream()
            .map(c -> ((Element) c).getName())
            .collect(Collectors.toList());
    }

    @Test
    public void environmentKeepsItsChildrenAndTheirOrder() throws Exception {
        Element env = buildEnv(new BaseMetadataManager());

        assertEquals("env", env.getName());
        assertEquals(EXPECTED_CHILDREN, childNames(env));
        assertEquals("test-uuid", env.getChildText("uuid"));
        assertEquals("true", env.getChildText("newRecord"));
    }

    @Test
    public void aSchemaPluginCanAddToTheEnvironment() throws Exception {
        BaseMetadataManager plugin = new BaseMetadataManager() {
            @Override
            protected Element buildUpdateFixedInfoEnv(String schema, Optional<Integer> metadataId, String uuid,
                                                      String parentUuid, UpdateDatestamp updateDatestamp,
                                                      org.fao.geonet.domain.AbstractMetadata metadata,
                                                      ServiceContext context) throws Exception {
                Element env = super.buildUpdateFixedInfoEnv(schema, metadataId, uuid, parentUuid,
                    updateDatestamp, metadata, context);
                env.addContent(new Element("group").addContent(new Element("description").setText("iPA:c_d612:")));
                return env;
            }
        };

        Element env = buildEnv(plugin);

        assertEquals("iPA:c_d612:", env.getChild("group").getChildText("description"));
        // the core children are untouched, the plugin only appends
        assertEquals(EXPECTED_CHILDREN, childNames(env).subList(0, EXPECTED_CHILDREN.size()));
    }
}
