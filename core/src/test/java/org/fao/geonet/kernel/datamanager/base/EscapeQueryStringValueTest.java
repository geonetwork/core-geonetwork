/*
 * Copyright (C) 2026 Food and Agriculture Organization of the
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

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class EscapeQueryStringValueTest {

    @Test
    public void valueWithoutReservedCharactersIsUnchanged() {
        assertEquals("a1b2c3d4", BaseMetadataManager.escapeQueryStringValue("a1b2c3d4"));
    }

    @Test
    public void standardUuidHasOnlyItsHyphensEscaped() {
        assertEquals("71292e05\\-0946\\-4b26\\-aeba\\-dde2fda6fde6",
            BaseMetadataManager.escapeQueryStringValue("71292e05-0946-4b26-aeba-dde2fda6fde6"));
    }

    @Test
    public void reservedCharactersAreEscaped() {
        assertEquals("urn\\:example\\:license\\:cc\\-by\\-4",
            BaseMetadataManager.escapeQueryStringValue("urn:example:license:cc-by-4"));
        assertEquals("a\\/b\\ c\\*\\?\\\\",
            BaseMetadataManager.escapeQueryStringValue("a/b c*?\\"));
    }
}
