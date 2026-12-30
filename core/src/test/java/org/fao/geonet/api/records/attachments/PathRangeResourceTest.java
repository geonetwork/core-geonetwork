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
package org.fao.geonet.api.records.attachments;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public class PathRangeResourceTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void readsOnlyTheBytesOfTheRange() throws Exception {
        byte[] content = new byte[100_000];
        for (int i = 0; i < content.length; i++) {
            content[i] = (byte) (i * 31);
        }
        Path file = folder.newFile("data.tif").toPath();
        Files.write(file, content);

        assertRange(file, content, 0, 9);
        assertRange(file, content, 65_536, 90_000);
        assertRange(file, content, 99_999, 99_999);
    }

    private void assertRange(Path file, byte[] content, long start, long end) throws Exception {
        FilesystemStore.PathRangeResource resource = new FilesystemStore.PathRangeResource(file, start, end);
        assertEquals(end - start + 1, resource.contentLength());
        try (InputStream in = resource.getInputStream()) {
            byte[] expected = Arrays.copyOfRange(content, (int) start, (int) end + 1);
            assertArrayEquals(expected, in.readAllBytes());
        }
    }
}
