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

package org.fao.geonet.kernel.harvest.harvester.simpleurl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.fao.geonet.utils.Log;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class HarvesterTest {

    @Test
    public void test_buildPagesUrl() {
        final SimpleUrlParams params = new SimpleUrlParams(null);
        params.url = "http://dados.gov.br/api/3/action/package_search?q=&rows=10&start=1";
        params.pageFromParam = "start";
        params.pageSizeParam = "rows";

        int numberOfResult = 21;

        final Harvester harvester = new Harvester(null, Log.createLogger("TEST"), null, params, new ArrayList<>());
        List<String> list = harvester.buildListOfUrl(params, numberOfResult);
        assertEquals(3, list.size());
        assertEquals("http://dados.gov.br/api/3/action/package_search?q=&rows=10&start=1", list.get(0));
        assertEquals("http://dados.gov.br/api/3/action/package_search?q=&rows=10&start=11", list.get(1));
        assertEquals("http://dados.gov.br/api/3/action/package_search?q=&rows=1&start=21", list.get(2));


        params.url = "http://dados.gov.br/api/3/action/package_search?q=&rows=10&start=0";
        list = harvester.buildListOfUrl(params, numberOfResult);
        assertEquals(3, list.size());
        assertEquals("http://dados.gov.br/api/3/action/package_search?q=&rows=10&start=0", list.get(0));
        assertEquals("http://dados.gov.br/api/3/action/package_search?q=&rows=10&start=10", list.get(1));
        assertEquals("http://dados.gov.br/api/3/action/package_search?q=&rows=1&start=20", list.get(2));

        params.url = "http://dados.gov.br/api/3/action/package_search?q=&rows=DADA&start=1";
        list = harvester.buildListOfUrl(params, numberOfResult);
        assertEquals(1, list.size());

        params.url = "http://dados.gov.br/api/3/action/package_search?q=&rows=11&start=DADA";
        list = harvester.buildListOfUrl(params, numberOfResult);
        assertEquals(1, list.size());

        params.url = "http://dados.gov.br/api/3/action/package_search?q=&&start=1";
        list = harvester.buildListOfUrl(params, numberOfResult);
        assertEquals(1, list.size());

        params.url = "http://dados.gov.br/api/3/action/package_search?q=&rows=11&";
        list = harvester.buildListOfUrl(params, numberOfResult);
        assertEquals(1, list.size());


        params.url = "http://dados.gov.br/api/3/action/package_search?q=&rows=2&start=0";
        list = harvester.buildListOfUrl(params, 8);
        assertEquals(4, list.size());
    }

    @Test
    public void test_isSameOrigin() {
        String source = "https://example.org/pygeoapi/processes?f=json";
        assertTrue(Harvester.isSameOrigin(source, "https://example.org/pygeoapi/processes/p1?f=json"));
        assertTrue(Harvester.isSameOrigin(source, "https://EXAMPLE.org:443/other"));
        assertFalse(Harvester.isSameOrigin(source, "http://example.org/pygeoapi/processes/p1"));
        assertFalse(Harvester.isSameOrigin(source, "https://example.org:8443/pygeoapi/processes/p1"));
        assertFalse(Harvester.isSameOrigin(source, "https://example.org.evil.com/collect"));
        assertFalse(Harvester.isSameOrigin(source, "https://evil.com/?u=https://example.org"));
        assertFalse(Harvester.isSameOrigin(source, "http://169.254.169.254/latest/meta-data"));
        assertFalse(Harvester.isSameOrigin(source, "not a url"));
    }

    @Test
    public void test_determineJsonPathMode() {
        final SimpleUrlParams params = new SimpleUrlParams(null);
        final Harvester harvester = new Harvester(null, Log.createLogger("TEST"), null, params, new ArrayList<>());

        assertEquals(SimpleUrlPathMode.JSONPOINTER, harvester.determineJsonPathMode("/records/0/id"));
        assertEquals(SimpleUrlPathMode.JSONPATH, harvester.determineJsonPathMode("$.records[0].id"));
    }

    @Test
    public void test_selectJsonRecords_supportsJsonPointerAndJsonPath() throws Exception {
        final SimpleUrlParams params = new SimpleUrlParams(null);
        final Harvester harvester = new Harvester(null, Log.createLogger("TEST"), null, params, new ArrayList<>());
        final ObjectMapper objectMapper = new ObjectMapper();

        JsonNode json = objectMapper.readTree("{\"records\":[{\"id\":\"a\"},{\"id\":\"b\"}]}");

        List<JsonNode> pointerNodes = harvester.selectJsonRecords(json, SimpleUrlPathMode.JSONPOINTER, "/records");
        assertEquals(2, pointerNodes.size());

        List<JsonNode> pathNodes = harvester.selectJsonRecords(json, SimpleUrlPathMode.JSONPATH, "$.records[*]");
        assertEquals(2, pathNodes.size());
    }

    @Test
    public void test_findAllUrlsInJson_collectsProcessSelfLinks() throws Exception {
        final SimpleUrlParams params = new SimpleUrlParams(null);
        final Harvester harvester = new Harvester(null, Log.createLogger("TEST"), null, params, new ArrayList<>());
        final ObjectMapper objectMapper = new ObjectMapper();

        // Shape of an OGC API Processes list (eg. pygeoapi /processes?f=json)
        JsonNode json = objectMapper.readTree("{\"processes\":["
            + "{\"id\":\"hello-world\",\"links\":["
            + "{\"rel\":\"self\",\"href\":\"https://example.org/processes/hello-world?f=json\"},"
            + "{\"rel\":\"alternate\",\"href\":\"https://example.org/processes/hello-world?f=html\"}]},"
            + "{\"id\":\"check-names\",\"links\":["
            + "{\"rel\":\"alternate\",\"href\":\"https://example.org/processes/check-names?f=html\"},"
            + "{\"rel\":\"self\",\"href\":\"https://example.org/processes/check-names?f=json\"}]}"
            + "]}");

        List<String> urls = harvester.findAllUrlsInJson("$.processes[*].links[?(@.rel=='self')].href", json);
        assertEquals(List.of(
            "https://example.org/processes/hello-world?f=json",
            "https://example.org/processes/check-names?f=json"), urls);

        assertTrue(harvester.findAllUrlsInJson("$.processes[*].links[?(@.rel=='execute')].href", json).isEmpty());
    }

    @Test
    public void test_resolveCrawledUrl() {
        String doc = "https://ogc.example.org/api/processes?f=json";
        assertEquals("https://ogc.example.org/api/processes/buffer?f=json",
            Harvester.resolveCrawledUrl(doc, "processes/buffer?f=json"));
        assertEquals("https://ogc.example.org/api/processes/clip?f=json",
            Harvester.resolveCrawledUrl(doc, "/api/processes/clip?f=json"));
        assertEquals("https://other.org/x",
            Harvester.resolveCrawledUrl(doc, "https://other.org/x"));
        assertNull(Harvester.resolveCrawledUrl(doc, "not a url {id}"));
    }

    @Test
    public void test_buildCrawledRecordUuid_differsPerServer() {
        String a = Harvester.buildCrawledRecordUuid("https://a.org/pygeoapi/processes/hello-world", "hello-world");
        String b = Harvester.buildCrawledRecordUuid("https://b.org/pygeoapi/processes/hello-world", "hello-world");
        assertNotEquals(a, b);
        assertEquals(a, Harvester.buildCrawledRecordUuid("https://a.org/pygeoapi/processes/hello-world", "hello-world"));
    }
}
