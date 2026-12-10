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

import com.fasterxml.jackson.core.JsonPointer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ValueNode;
import com.google.common.annotations.VisibleForTesting;
import com.google.common.io.CharStreams;
import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.spi.json.JacksonJsonNodeJsonProvider;
import com.jayway.jsonpath.spi.mapper.JacksonMappingProvider;
import jeeves.server.context.ServiceContext;
import org.apache.commons.io.IOUtils;
import org.apache.commons.lang.StringUtils;
import org.apache.http.client.methods.HttpGet;
import org.fao.geonet.ApplicationContextHolder;
import org.fao.geonet.Logger;
import org.fao.geonet.exceptions.BadParameterEx;
import org.fao.geonet.kernel.GeonetworkDataDirectory;
import org.fao.geonet.kernel.harvest.harvester.HarvestError;
import org.fao.geonet.kernel.harvest.harvester.HarvestResult;
import org.fao.geonet.kernel.harvest.harvester.IHarvester;
import org.fao.geonet.lib.Lib;
import org.fao.geonet.util.Sha1Encoder;
import org.fao.geonet.utils.GeonetHttpRequestFactory;
import org.fao.geonet.utils.Log;
import org.fao.geonet.utils.Xml;
import org.jdom.Attribute;
import org.jdom.Element;
import org.jdom.JDOMException;
import org.jdom.Text;
import org.json.JSONObject;
import org.json.XML;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;
import java.io.InputStreamReader;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.fao.geonet.utils.Xml.isRDFLike;
import static org.fao.geonet.utils.Xml.isXMLLike;

/**
 * Harvest metadata from a URL source.
 * <p>
 * The URL source can be a simple JSON, XML or RDF file or
 * an URL with indication on how to pass paging information.
 * <p>
 * This harvester has been tested with CKAN, OpenDataSoft,
 * OGC API Records, DCAT feeds.
 */
class Harvester implements IHarvester<HarvestResult> {
    public static final String LOGGER_NAME = "geonetwork.harvester.simpleurl";

    private final AtomicBoolean cancelMonitor;
    private Logger log;
    private final SimpleUrlParams params;
    private final ServiceContext context;

    @Autowired
    GeonetHttpRequestFactory requestFactory;

    /**
     * Contains a list of accumulated errors during the executing of this harvest.
     */
    private final List<HarvestError> errors;

    public Harvester(AtomicBoolean cancelMonitor, Logger log, ServiceContext context, SimpleUrlParams params, List<HarvestError> errors) {
        this.cancelMonitor = cancelMonitor;
        this.log = log;
        this.context = context;
        this.params = params;
        this.errors = errors;
    }

    public HarvestResult harvest(Logger log) throws Exception {
        this.log = log;
        log.debug("Retrieving from harvester: " + params.getName());

        requestFactory = context.getBean(GeonetHttpRequestFactory.class);

        String[] urlList = params.url.split("\n");
        boolean error = false;
        try (Aligner aligner = new Aligner(cancelMonitor, context, params, log)) {
            Set<String> listOfUuids = new HashSet<>();

            for (String url : urlList) {
                log.debug("Loading URL: " + url);
                String content = retrieveUrl(url);
                if (cancelMonitor.get()) {
                    return new HarvestResult();
                }
                log.debug("Response is: " + content);

                int numberOfRecordsToHarvest = -1;

                ObjectMapper objectMapper = new ObjectMapper();
                JsonNode jsonObj = null;
                Element xmlObj = null;
                SimpleUrlResourceType type;

                if (isRDFLike(content)) type = SimpleUrlResourceType.RDFXML;
                else if (isXMLLike(content)) type = SimpleUrlResourceType.XML;
                else type = SimpleUrlResourceType.JSON;

                if (type == SimpleUrlResourceType.XML
                    || type == SimpleUrlResourceType.RDFXML) {
                    xmlObj = Xml.loadString(content, false);
                } else {
                    jsonObj = objectMapper.readTree(content);
                }

                // TODO: Add page support for Hydra in RDFXML feeds ?
                if (StringUtils.isNotEmpty(params.numberOfRecordPath)) {
                    try {
                        if (type == SimpleUrlResourceType.XML) {
                            Object element = Xml.selectSingle(xmlObj, params.numberOfRecordPath, xmlObj.getAdditionalNamespaces());
                            if (element != null) {
                                String s = getXmlElementTextValue(element);
                                numberOfRecordsToHarvest = Integer.parseInt(s);
                            }
                        } else if (type == SimpleUrlResourceType.JSON) {
                            numberOfRecordsToHarvest = jsonObj.at(params.numberOfRecordPath).asInt();
                        }
                        log.debug("Number of records to harvest: " + numberOfRecordsToHarvest);
                    } catch (Exception e) {
                        errors.add(new HarvestError(context, e));
                        log.error(String.format("Failed to extract total in response at path %s. Error is: %s",
                            params.numberOfRecordPath, e.getMessage()));
                    }
                }
                try {
                    List<String> listOfUrlForPages = new ArrayList<>();

                    boolean isCrawlerMode = StringUtils.isNotEmpty(params.urlCrawlerPath);

                    if (isCrawlerMode) {
                        if (type == SimpleUrlResourceType.XML
                            || type == SimpleUrlResourceType.RDFXML) {
                            listOfUrlForPages = findAllUrlsInXml(params.urlCrawlerPath, xmlObj);
                        } else {
                            listOfUrlForPages = findAllUrlsInJson(params.urlCrawlerPath, jsonObj);
                        }
                        // Resolve relative links and only follow URLs on the harvester's host.
                        Set<String> sameOriginUrls = new LinkedHashSet<>();
                        for (String crawledUrl : listOfUrlForPages) {
                            String resolvedUrl = resolveCrawledUrl(url, crawledUrl);
                            if (resolvedUrl != null && isSameOrigin(url, resolvedUrl)) {
                                sameOriginUrls.add(resolvedUrl);
                            } else {
                                error = true;
                                log.warning(String.format(
                                    "Crawled URL %s skipped. Only URLs on the same host as %s are harvested.",
                                    crawledUrl, url));
                                errors.add(new HarvestError(context, new BadParameterEx(
                                    "Crawled URL is not on the same host as the harvester URL", crawledUrl)));
                            }
                        }
                        listOfUrlForPages = new ArrayList<>(sameOriginUrls);
                        if (listOfUrlForPages.isEmpty()) {
                            throw new IllegalStateException(String.format(
                                "No URL found in %s using crawler path %s.", url, params.urlCrawlerPath));
                        }
                    } else if (StringUtils.isEmpty(params.pageSizeParam)) {
                        listOfUrlForPages.add(url);
                    } else {
                        listOfUrlForPages = buildListOfUrl(params, numberOfRecordsToHarvest);
                    }

                    for (int i = 0; i < listOfUrlForPages.size(); i++) {
                        if (cancelMonitor.get()) {
                            return new HarvestResult();
                        }

                        Map<String, Element> uuids = new HashMap<>();
                        try {
                            if (i != 0 || isCrawlerMode) {
                                content = retrieveUrl(listOfUrlForPages.get(i));
                                if (type == SimpleUrlResourceType.XML
                                    || type == SimpleUrlResourceType.RDFXML) {
                                    xmlObj = Xml.loadString(content, false);
                                } else {
                                    jsonObj = objectMapper.readTree(content);
                                }
                            }
                            if (type == SimpleUrlResourceType.XML) {
                                collectRecordsFromXml(xmlObj, uuids, aligner);
                            } else if (type == SimpleUrlResourceType.RDFXML) {
                                collectRecordsFromRdf(xmlObj, uuids, aligner);
                            } else if (type == SimpleUrlResourceType.JSON) {
                                collectRecordsFromJson(jsonObj, listOfUrlForPages.get(i), uuids, aligner);
                            }
                            aligner.align(uuids, errors);
                            listOfUuids.addAll(uuids.keySet());
                        } catch (Exception e) {
                            error = true;
                            errors.add(new HarvestError(this.context, e));
                            log.error(String.format("Failed to collect records from %s at path %s. Error is: %s",
                                listOfUrlForPages.get(i), params.loopElement, e.getMessage()));
                        }
                    }
                } catch (Exception t) {
                    error = true;
                    log.error("Unknown error trying to harvest");
                    log.error(t.getMessage());
                    log.error(t);
                    errors.add(new HarvestError(context, t));
                } catch (Throwable t) {
                    error = true;
                    log.fatal("Something unknown and terrible happened while harvesting");
                    log.fatal(t.getMessage());
                    errors.add(new HarvestError(context, t));
                }

                log.info("Total records processed in all searches :" + listOfUuids.size());
            }
            if (error) {
                log.warning("Due to previous errors, removal of records no longer present in the source has been skipped");
            } else {
                aligner.cleanupRemovedRecords(listOfUuids);
            }
            return aligner.getResult();
        }
    }

    private void collectRecordsFromJson(JsonNode jsonObj,
                                        String sourceUrl,
                                        Map<String, Element> uuids,
                                        Aligner aligner) {
        SimpleUrlPathMode mode = params.recordIdPathMode;
        if (mode == null || mode == SimpleUrlPathMode.AUTO) {
            mode = determineJsonPathMode(params.recordIdPath);
        }

        List<JsonNode> nodes = selectJsonRecords(jsonObj, mode, params.loopElement);
        log.debug(String.format("%d records found in JSON response.", nodes.size()));

        Function<JsonNode, String> uuidExtractor;
        if (mode == SimpleUrlPathMode.JSONPOINTER) {
            uuidExtractor = buildJsonPointerExtractor();
        } else if (mode == SimpleUrlPathMode.JSONPATH) {
            uuidExtractor = buildJsonPathExtractor();
        } else {
            throw new IllegalStateException("Unsupported recordIdPathMode " + mode + " for JSON input!");
        }

        for (JsonNode jsonRecord : nodes) {
            String uuid = null;
            try {
                uuid = this.extractUuidFromIdentifier(uuidExtractor.apply(jsonRecord));
            } catch (Exception e) {
                log.error(String.format("Failed to collect record UUID at path %s. Error is: %s",
                        params.recordIdPath, e.getMessage()));
            }
            String apiUrlPath = sourceUrl.split("\\?")[0];
            // In crawler mode, ids (eg. OGC API process ids like 'hello-world') are only
            // unique within one server. Combine with the document URL to get a stable
            // UUID that does not collide with records from other harvesters.
            if (uuid != null && StringUtils.isNotEmpty(params.urlCrawlerPath)) {
                uuid = buildCrawledRecordUuid(apiUrlPath, uuid);
            }
            try {
                URL apiUrl = new URL(apiUrlPath);
                String nodeUrl = apiUrl.getProtocol() + "://" + apiUrl.getAuthority();
                Element xml = convertJsonRecordToXml(jsonRecord, uuid, apiUrlPath, nodeUrl);
                uuids.put(uuid, xml);
            } catch (MalformedURLException e) {
                errors.add(new HarvestError(this.context, e));
                log.warning(String.format("Failed to parse JSON source URL. Error is: %s", e.getMessage()));
            }
        }
    }

    @VisibleForTesting
    SimpleUrlPathMode determineJsonPathMode(String pathExpression) {
        if (StringUtils.isEmpty(pathExpression) || pathExpression.startsWith("/")) {
            return SimpleUrlPathMode.JSONPOINTER;
        }
        if (pathExpression.startsWith("$")) {
            return SimpleUrlPathMode.JSONPATH;
        }

        try {
            JsonPointer.compile(pathExpression);
            return SimpleUrlPathMode.JSONPOINTER;
        } catch (IllegalArgumentException e) {
            try {
                JsonPath.compile(pathExpression);
                return SimpleUrlPathMode.JSONPATH;
            } catch (Exception e2) {
                throw new IllegalStateException(String.format(
                    "Path '%s' is neither a valid JSON Pointer nor JSON Path.", pathExpression), e2);
            }
        }
    }

    @VisibleForTesting
    List<JsonNode> selectJsonRecords(JsonNode jsonObj, SimpleUrlPathMode mode, String loopPath) {
        if (mode == SimpleUrlPathMode.JSONPOINTER) {
            JsonPointer pointer = JsonPointer.compile(loopPath);
            return toJsonNodeListFromIterableNode(jsonObj.at(pointer));
        }

        JsonPath path = JsonPath.compile(loopPath);
        Configuration configuration = Configuration.defaultConfiguration()
            .jsonProvider(new JacksonJsonNodeJsonProvider())
            .mappingProvider(new JacksonMappingProvider());
        JsonNode selected = path.read(jsonObj, configuration);

        if (selected == null || selected.isNull() || selected.isMissingNode()) {
            return Collections.emptyList();
        }
        if (selected instanceof ArrayNode) {
            return toJsonNodeListFromIterableNode(selected);
        }
        return Collections.singletonList(selected);
    }

    private List<JsonNode> toJsonNodeListFromIterableNode(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return Collections.emptyList();
        }

        List<JsonNode> result = new ArrayList<>();
        node.forEach(result::add);
        return result;
    }

    private Function<JsonNode, String> buildJsonPointerExtractor() {
        JsonPointer pointer = JsonPointer.compile(params.recordIdPath);
        return record -> record.at(pointer).asText();
    }

    private Function<JsonNode, String> buildJsonPathExtractor() {
        JsonPath path = JsonPath.compile(params.recordIdPath);
        Configuration configuration = Configuration.defaultConfiguration()
                .jsonProvider(new JacksonJsonNodeJsonProvider())
                .mappingProvider(new JacksonMappingProvider());
        return record -> {
            // as per RFC9535, the result of a JsonPath is always a nodelist,
            // but that does not mean the result is always an array!
            // The underlying library may return TextNodes directly depending on the path
            JsonNode node = path.read(record, configuration);
            if (node instanceof ArrayNode) {
                // always return the first element
                return node.get(0).asText();
            } else if (node instanceof ValueNode) {
                return node.asText();
            } else {
                throw new IllegalStateException("Json Path yielded unexpected node type: " + node.getClass());
            }
        };
    }

    private void collectRecordsFromRdf(Element xmlObj,
                                       Map<String, Element> uuids,
                                       Aligner aligner) {
        Map<String, Element> rdfNodes = null;
        try {
            rdfNodes = RDFUtils.getAllUuids(xmlObj);
        } catch (Exception e) {
            errors.add(new HarvestError(this.context, e));
            log.error(String.format("Failed to find records in RDF graph. Error is: %s",
                e.getMessage()));
        }

        SimpleUrlPathMode mode = params.recordIdPathMode;
        if (mode == null || mode == SimpleUrlPathMode.AUTO) {
            // auto or unset means we choose XPATH
            mode = SimpleUrlPathMode.XPATH;
        }

        if (mode != SimpleUrlPathMode.XPATH) {
            // XML input -> only accept XML
            throw new IllegalStateException("Unsupported recordIdPathMode " + mode + " for RDFXML input!");
        }

        if (rdfNodes != null) {
            log.debug(String.format("%d records found in RDFXML response.", rdfNodes.size()));

            // TODO: Add param
            boolean hashUuid = true;
            rdfNodes.forEach((uuid, xml) -> {
                if (hashUuid) {
                    uuid = Sha1Encoder.encodeString(uuid);
                }
                Element output = applyConversion(xml, uuid);
                if (output != null) {
                    uuids.put(uuid, output);
                }
            });
        }
    }

    private void collectRecordsFromXml(Element xmlObj,
                                       Map<String, Element> uuids,
                                       Aligner aligner) {
        List<Element> xmlNodes = null;
        try {
            xmlNodes = Xml.selectNodes(xmlObj, params.loopElement, xmlObj.getAdditionalNamespaces());
        } catch (JDOMException e) {
            log.error(String.format("Failed to query records using %s. Error is: %s",
                params.loopElement, e.getMessage()));
        }

        SimpleUrlPathMode mode = params.recordIdPathMode;
        if (mode == null || mode == SimpleUrlPathMode.AUTO) {
            // auto or unset means we choose XPATH
            mode = SimpleUrlPathMode.XPATH;
        }

        if (mode != SimpleUrlPathMode.XPATH) {
            // XML input -> only accept XML
            throw new IllegalStateException("Unsupported recordIdPathMode " + mode + " for XML input!");
        }

        if (xmlNodes != null) {
            log.debug(String.format("%d records found in XML response.", xmlNodes.size()));

            xmlNodes.forEach(element -> {
                try {
                    String uuid = getXmlElementTextValue(Xml.selectSingle(element, params.recordIdPath, element.getAdditionalNamespaces()));
                    uuids.put(uuid, applyConversion(element, null));
                } catch (JDOMException e) {
                    log.error(String.format("Failed to extract UUID for record. Error is %s.",
                        e.getMessage()));
                    aligner.getResult().badFormat++;
                    aligner.getResult().totalMetadata++;
                }
            });
        }
    }

    private String getXmlElementTextValue(Object element) {
        String s = null;
        if (element instanceof Text) {
            s = ((Text) element).getTextNormalize();
        } else if (element instanceof Attribute) {
            s = ((Attribute) element).getValue();
        } else if (element instanceof String) {
            s = (String) element;
        }
        return s;
    }

    private String extractUuidFromIdentifier(final String identifier) {
        String uuid = identifier;
        if (Lib.net.isUrlValid(uuid)) {
            uuid = uuid.replaceFirst(".*/([^/?]+).*", "$1");
        }
        return uuid;
    }

    private List<String> findAllUrlsInXml(String urlCrawlerPath, Element xmlObj) throws JDOMException {
        List<String> urlList = new ArrayList<>();
        for (Object node : Xml.selectNodes(xmlObj, urlCrawlerPath, xmlObj.getAdditionalNamespaces())) {
            String url = getXmlElementTextValue(node);
            if (url != null) {
                urlList.add(url);
            }
        }
        return urlList;
    }

    @VisibleForTesting
    List<String> findAllUrlsInJson(String urlCrawlerPath, JsonNode jsonObj) {
        List <String> urlList;
        List<JsonNode> nodes = selectJsonRecords(jsonObj, determineJsonPathMode(urlCrawlerPath), urlCrawlerPath);
        log.debug(String.format("%d URL found in JSON response.", nodes.size()));
        urlList = nodes.stream().filter(JsonNode::isTextual).map(JsonNode::asText).collect(Collectors.toList());
        return urlList;
    }

    @VisibleForTesting
    protected List<String> buildListOfUrl(SimpleUrlParams params, int numberOfRecordsToHarvest) {
        List<String> urlList = new ArrayList<>();

        int numberOfRecordsPerPage = -1;
        final String pageSizeParamValue = params.url.replaceAll(".*[?&]" + params.pageSizeParam + "=([0-9]+).*", "$1");
        if (StringUtils.isNumeric(pageSizeParamValue)) {
            numberOfRecordsPerPage = Integer.parseInt(pageSizeParamValue);
        } else {
            log.warning(String.format(
                "Page size param '%s' not found or is not a numeric in URL '%s'. Can't build a list of pages.",
                params.pageSizeParam, params.url));
            urlList.add(params.url);
            return urlList;
        }

        final String pageFromParamValue = params.url.replaceAll(".*[?&]" + params.pageFromParam + "=([0-9]+).*", "$1");
        boolean startAtZero;
        if (StringUtils.isNumeric(pageFromParamValue)) {
            startAtZero = Integer.parseInt(pageFromParamValue) == 0;
        } else {
            log.warning(String.format(
                "Page from param '%s' not found or is not a numeric in URL '%s'. Can't build a list of pages.",
                params.pageFromParam, params.url));
            urlList.add(params.url);
            return urlList;
        }


        int numberOfPages = Math.abs((numberOfRecordsToHarvest + (startAtZero ? -1 : 0)) / numberOfRecordsPerPage) + 1;

        for (int i = 0; i < numberOfPages; i++) {
            int from = i * numberOfRecordsPerPage + (startAtZero ? 0 : 1);
            int size = i == numberOfPages - 1 ? // Last page
                numberOfRecordsToHarvest - from + (startAtZero ? 0 : 1) :
                numberOfRecordsPerPage;
            String url = params.url
                .replaceAll(params.pageFromParam + "=[0-9]+", params.pageFromParam + "=" + from)
                .replaceAll(params.pageSizeParam + "=[0-9]+", params.pageSizeParam + "=" + size);
            urlList.add(url);
        }

        return urlList;
    }

    private Element convertJsonRecordToXml(JsonNode jsonRecord, String uuid, String apiUrl, String nodeUrl) {
        ObjectMapper objectMapper = new ObjectMapper();
        try {
            String recordAsXml = XML.toString(
                new JSONObject(
                    objectMapper.writeValueAsString(jsonRecord)), "record");
            recordAsXml = Xml.stripNonValidXMLCharacters(recordAsXml)
                .replace("<@", "<")
                .replace("</@", "</")
                .replaceAll("(:|%)(?![^<>]*<)", "_"); // this removes colon and % from property names
            Element recordAsElement = Xml.loadString(recordAsXml, false);
            recordAsElement.addContent(new Element("uuid").setText(uuid));
            recordAsElement.addContent(new Element("apiUrl").setText(apiUrl));
            recordAsElement.addContent(new Element("nodeUrl").setText(nodeUrl));
            return applyConversion(recordAsElement, null);
        } catch (Exception e) {
            log.error(String.format("Failed to convert JSON record %s to XML. Error is: %s",
                uuid, e.getMessage()));
        }
        return null;
    }

    private Element applyConversion(Element input, String uuid) {
        if (StringUtils.isNotEmpty(params.toISOConversion)) {
            Path xslPath = ApplicationContextHolder.get().getBean(GeonetworkDataDirectory.class)
                .getXsltConversion(params.toISOConversion);
            try {
                HashMap<String, Object> xslParams = new HashMap<>();
                if (uuid != null) {
                    xslParams.put("uuid", uuid);
                }
                return Xml.transform(input, xslPath, xslParams);
            } catch (Exception e) {
                errors.add(new HarvestError(this.context, e));
                log.error(String.format("Failed to apply conversion %s to record %s. Error is: %s",
                    params.toISOConversion, uuid, e.getMessage()));
                return null;
            }
        } else {
            return input;
        }
    }

    /**
     * Read the response of the URL.
     */
    private String retrieveUrl(String url) throws Exception {
        if (!Lib.net.isUrlValid(url))
            throw new BadParameterEx("Invalid URL", url);
        HttpGet httpMethod = null;
        ClientHttpResponse httpResponse = null;

        try {
            httpMethod = new HttpGet(createUrl(url));
            // Only send the API key to the host(s) configured in the harvester URL.
            if (params.getApiKey() != null && !params.getApiKey().trim().isEmpty()
                && isConfiguredOrigin(url)) {
                String headerName = (params.getApiKeyHeader() != null && !params.getApiKeyHeader().isBlank())
                    ? params.getApiKeyHeader()
                    : "Authorization";
                httpMethod.addHeader(headerName, params.getApiKey());
            }

            httpResponse = requestFactory.execute(httpMethod);
            int status = httpResponse.getRawStatusCode();
            Log.debug(LOGGER_NAME, "Request status code: " + status);
            if (status < 200 || status >= 300) {
                throw new IOException(String.format("Request to %s failed with status code %d", url, status));
            }
            return CharStreams.toString(new InputStreamReader(httpResponse.getBody()));
        } finally {
            if (httpMethod != null) {
                httpMethod.releaseConnection();
            }
            IOUtils.closeQuietly(httpResponse);
        }
    }

    private boolean isConfiguredOrigin(String url) {
        return Arrays.stream(params.url.split("\n"))
            .anyMatch(configuredUrl -> isSameOrigin(configuredUrl.trim(), url));
    }

    @VisibleForTesting
    static String buildCrawledRecordUuid(String apiUrlPath, String id) {
        return Sha1Encoder.encodeString(apiUrlPath + "#" + id);
    }

    /**
     * Resolve a crawled link against the URL of the document it was found in.
     * Absolute links are returned unchanged. Returns null for an invalid link.
     */
    @VisibleForTesting
    static String resolveCrawledUrl(String documentUrl, String href) {
        try {
            return URI.create(documentUrl.trim()).resolve(href.trim()).toString();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Check that both URLs have the same scheme, host and port.
     */
    @VisibleForTesting
    static boolean isSameOrigin(String referenceUrl, String url) {
        try {
            URI reference = new URI(referenceUrl.trim());
            URI candidate = new URI(url.trim());
            return reference.getScheme() != null
                && reference.getHost() != null
                && reference.getScheme().equalsIgnoreCase(candidate.getScheme())
                && reference.getHost().equalsIgnoreCase(candidate.getHost())
                && getPort(reference) == getPort(candidate);
        } catch (URISyntaxException | NullPointerException e) {
            return false;
        }
    }

    private static int getPort(URI uri) {
        if (uri.getPort() != -1) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    private URI createUrl(String jsonUrl) throws URISyntaxException {
        return new URI(jsonUrl);
    }
}
