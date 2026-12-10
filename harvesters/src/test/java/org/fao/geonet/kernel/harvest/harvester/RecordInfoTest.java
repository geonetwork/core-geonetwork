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
package org.fao.geonet.kernel.harvest.harvester;

import static org.junit.Assert.assertEquals;

import org.fao.geonet.domain.ISODate;
import org.fao.geonet.domain.Metadata;
import org.fao.geonet.domain.MetadataType;
import org.jdom.Element;
import org.junit.Test;

public class RecordInfoTest {

    @Test
    public void constructorFromMetadataSetsSchema() {
        Metadata metadata = new Metadata();
        metadata.setId(42);
        metadata.setUuid("test-uuid");
        metadata.getDataInfo()
            .setSchemaId("iso19139")
            .setType(MetadataType.METADATA)
            .setChangeDate(new ISODate("2026-01-01T00:00:00"));

        RecordInfo recordInfo = new RecordInfo(metadata);

        assertEquals("42", recordInfo.id);
        assertEquals("test-uuid", recordInfo.uuid);
        assertEquals("iso19139", recordInfo.schema);
    }

    @Test
    public void constructorFromElementSetsSchema() {
        Element element = new Element("record")
            .addContent(new Element("id").setText("42"))
            .addContent(new Element("uuid").setText("test-uuid"))
            .addContent(new Element("istemplate").setText("n"))
            .addContent(new Element("changedate").setText("2026-01-01T00:00:00"))
            .addContent(new Element("schema").setText("iso19139"));

        RecordInfo recordInfo = new RecordInfo(element);

        assertEquals("42", recordInfo.id);
        assertEquals("test-uuid", recordInfo.uuid);
        assertEquals("iso19139", recordInfo.schema);
    }
}
