/*
 * Copyright (C) 2001-2016 Food and Agriculture Organization of the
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

package org.fao.geonet.kernel.mef;

import jeeves.server.context.ServiceContext;

import org.fao.geonet.AbstractCoreIntegrationTest;
import org.fao.geonet.ZipUtil;
import org.fao.geonet.constants.Params;
import org.fao.geonet.domain.AbstractMetadata;
import org.fao.geonet.domain.Metadata;
import org.fao.geonet.domain.MetadataType;
import org.fao.geonet.domain.User;
import org.fao.geonet.kernel.setting.SettingManager;
import org.fao.geonet.repository.MetadataRepository;
import org.fao.geonet.repository.Updater;
import org.fao.geonet.utils.IO;
import org.jdom.Element;
import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import javax.annotation.Nonnull;

import static junit.framework.Assert.assertNotNull;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Test MEF.
 *
 * User: Jesse Date: 10/15/13 Time: 8:53 PM
 */
public class MEFLibIntegrationTest extends AbstractCoreIntegrationTest {
    @Autowired
    MetadataRepository _metadataRepo;

    @Test
    public void testDoImportMefVersion1() throws Exception {
        ServiceContext context = createServiceContext();
        User admin = loginAsAdmin(context);
        ImportMetadata importMetadata = new ImportMetadata(this, context).invoke();
        List<String> metadataIds = importMetadata.getMetadataIds();

        assertEquals(1, metadataIds.size());

        final AbstractMetadata metadata = _metadataRepo.findById(Integer.parseInt(metadataIds.get(0))).get();

        assertNotNull(metadata);
        assertEquals(admin.getId(), metadata.getSourceInfo().getOwner().intValue());
    }

    @Test
    public void testDoImportMefVersion2() throws Exception {
        ServiceContext context = createServiceContext();

        final Path resource = IO.toPath(MEFLibIntegrationTest.class.getResource("mef2-example-2md.zip").toURI());

        final User admin = loginAsAdmin(context);

        Element params = new Element("request");
        final List<String> metadataIds = MEFLib.doImport(params, context, resource, getStyleSheets());
        assertEquals(2, metadataIds.size());

        for (String metadataId : metadataIds) {

            final AbstractMetadata metadata = _metadataRepo.findById(Integer.parseInt(metadataId)).get();

            assertNotNull(metadata);
            assertEquals(admin.getId(), metadata.getSourceInfo().getOwner().intValue());
        }
    }

    /**
     * When a record of a MEF2 file fails, the ids of the records stored before it are still available to the caller.
     */
    @Test
    public void testDoImportMefVersion2KeepsIdsStoredBeforeFailure() throws Exception {
        ServiceContext context = createServiceContext();
        final Path resource = IO.toPath(MEFLibIntegrationTest.class.getResource("mef2-example-2md.zip").toURI());
        loginAsAdmin(context);

        final List<String> firstImport = MEFLib.doImport(new Element("request"), context, resource, getStyleSheets());
        assertEquals(2, firstImport.size());

        // Free the uuid of the first visited record so that it imports again, while the second one
        // still exists and fails with "Record already exists" (UuidAction.NOTHING).
        final String firstUuid = _metadataRepo.findById(Integer.parseInt(firstImport.get(0))).get().getUuid();
        final String secondUuid = _metadataRepo.findById(Integer.parseInt(firstImport.get(1))).get().getUuid();
        _metadataRepo.update(Integer.parseInt(firstImport.get(0)), new Updater<Metadata>() {
            @Override
            public void apply(@Nonnull Metadata metadata) {
                metadata.setUuid(UUID.randomUUID().toString());
            }
        });

        final List<String> importedIds = new ArrayList<>();
        try {
            Importer.doImport("mef2", MEFLib.UuidAction.NOTHING, "_none_",
                context.getBean(SettingManager.class).getSiteId(), null,
                new String[]{""}, "", false, false, context, resource, importedIds);
            fail("Import of the second record should fail because it already exists");
        } catch (Exception e) {
            assertTrue(e.getMessage(), e.getMessage().contains(secondUuid));
        }

        assertEquals(1, importedIds.size());
        final AbstractMetadata metadata = _metadataRepo.findById(Integer.parseInt(importedIds.get(0))).get();
        assertEquals(firstUuid, metadata.getUuid());
    }

    @Test
    public void testDoImportMefWithSubtemplate() throws Exception {
        ServiceContext context = createServiceContext();
        final Path resource = IO.toPath(MEFLibIntegrationTest.class.getResource("subtpl-format.mef").toURI());
        final User admin = loginAsAdmin(context);

        Element params = new Element("request");
        final List<String> metadataIds = MEFLib.doImport(params, context, resource, getStyleSheets());

        assertEquals(1, metadataIds.size());
        String metadataId = metadataIds.get(0);
        final AbstractMetadata metadata = _metadataRepo.findById(Integer.parseInt(metadataId)).get();
        assertNotNull(metadata);
        assertEquals(admin.getId(), metadata.getSourceInfo().getOwner().intValue());
        assertEquals(MetadataType.SUB_TEMPLATE, metadata.getDataInfo().getType());
    }

    public static class ImportMetadata {
        private final AbstractCoreIntegrationTest testClass;
        private ServiceContext context;
        private List<String> metadataIds = new ArrayList<>();
        private List<String> mefFilesToLoad = new ArrayList<>();
        private String uuidAction;

        public ImportMetadata(AbstractCoreIntegrationTest testClass, ServiceContext context) {
            this.context = context;
            this.testClass = testClass;
            mefFilesToLoad.add("mef1-example.mef");
            this.uuidAction = Params.NOTHING;

        }

        public void setUuidAction(String uuidAction) {
            this.uuidAction = uuidAction;
        }

        public List<String> getMetadataIds() {
            return metadataIds;
        }

        public ImportMetadata invoke() throws Exception {
            return invoke(1);
        }

        public ImportMetadata invoke(int iterations) throws Exception {
            assertTrue("iterations must be greater than 0 but was: " + iterations, iterations > 0);
            testClass.loginAsAdmin(context);

            int remainingFilesToImport = iterations * mefFilesToLoad.size();
            int numberOfImported = 0;

            for (String mefFile : mefFilesToLoad) {
                final Path mefTestFile = Files.createTempFile("mefTestFile", ".mef");
                URI uri = MEFLibIntegrationTest.class.getResource(mefFile).toURI();
                if (uri.toString().startsWith("jar:")) {
                    int exclamation = uri.toString().indexOf("!", 2);
                    URI zipFsUri = new URI(uri.toString().substring("jar:".length(), exclamation));
                    //noinspection UnusedDeclaration
                    try (FileSystem zipFS = ZipUtil.openZipFs(IO.toPath(zipFsUri))) {
                        final Path srcMefPath = IO.toPath(uri);
                        Files.write(mefTestFile, Files.readAllBytes(srcMefPath));
                    }
                } else {
                    final Path srcMefPath = IO.toPath(uri);
                    Files.write(mefTestFile, Files.readAllBytes(srcMefPath));
                }
                Element params = new Element("request");
                if (iterations > 1 && !uuidAction.equalsIgnoreCase(Params.GENERATE_UUID)) {
                    throw new AssertionError("If iterations (the number or times each mef file is imported) is greater than 1"
                        + " then uuidAction must be " + Params.GENERATE_UUID);
                }
                params.addContent(new Element(Params.UUID_ACTION).setText(uuidAction));

                long start = System.currentTimeMillis();
                for (int i = 0; i < iterations; i++) {
                    if (System.currentTimeMillis() - start > 30000) {
                        System.out.println("Imported " + numberOfImported + " mef files.  " + remainingFilesToImport + " remaining.");
                        start = System.currentTimeMillis();
                    }
                    metadataIds.addAll(MEFLib.doImport(params, context, mefTestFile, testClass.getStyleSheets()));

                    numberOfImported++;
                    remainingFilesToImport--;
                }
            }
            return this;
        }

        public List<String> getMefFilesToLoad() {
            return mefFilesToLoad;
        }
    }
}
