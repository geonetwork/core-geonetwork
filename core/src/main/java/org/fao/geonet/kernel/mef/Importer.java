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

package org.fao.geonet.kernel.mef;

import com.google.common.base.Optional;
import com.google.common.collect.Maps;
import jeeves.server.ServiceConfig;
import jeeves.server.context.ServiceContext;
import org.apache.commons.lang.StringUtils;
import org.fao.geonet.ApplicationContextHolder;
import org.fao.geonet.GeonetContext;
import org.fao.geonet.MetadataResourceDatabaseMigration;
import org.fao.geonet.Util;
import org.fao.geonet.api.records.attachments.Store;
import org.fao.geonet.constants.Geonet;
import org.fao.geonet.constants.Params;
import org.fao.geonet.domain.*;
import org.fao.geonet.exceptions.BadFormatEx;
import org.fao.geonet.exceptions.NoSchemaMatchesException;
import org.fao.geonet.exceptions.UnAuthorizedException;
import org.fao.geonet.kernel.AccessManager;
import org.fao.geonet.kernel.GeonetworkDataDirectory;
import org.fao.geonet.kernel.datamanager.*;
import org.fao.geonet.kernel.search.IndexingMode;
import org.fao.geonet.kernel.search.submission.DirectDeletionSubmitter;
import org.fao.geonet.kernel.search.submission.DirectIndexSubmitter;
import org.fao.geonet.kernel.setting.SettingManager;
import org.fao.geonet.kernel.setting.Settings;
import org.fao.geonet.repository.*;
import org.fao.geonet.utils.FilePathChecker;
import org.fao.geonet.utils.Log;
import org.fao.geonet.utils.Xml;
import org.fao.oaipmh.exceptions.BadArgumentException;
import org.jdom.Element;
import org.jdom.JDOMException;
import org.springframework.context.ApplicationContext;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.fao.geonet.domain.Localized.translationXmlToLangMap;

public class Importer {
    private static final String RECORD_EXISTS = "Record already exists. Change the import mode to overwrite or generating a new UUID.";
    /**
     * Private constructor to avoid instantiate the class.
     */
    private Importer() {
    }

    @Deprecated
    public static List<String> doImport(final Element params, final ServiceContext context, final Path mefFile,
                                        final Path stylePath) throws Exception {
        String fileType = Util.getParam(params, "file_type", "mef");
        String style = Util.getParam(params, Params.STYLESHEET, "_none_");
        String uuidAction = Util.getParam(params, Params.UUID_ACTION, Params.NOTHING);
        String source = Util.getParam(params, Params.SITE_ID, context.getBean(SettingManager.class).getSiteId());
        MetadataType isTemplate = Util.getParam(params, Params.TEMPLATE, null) == null ? null : MetadataType.lookup(Util.getParam(params, Params.TEMPLATE));
        String category = Util.getParam(params, Params.CATEGORY, "");
        String groupId = Util.getParam(params, Params.GROUP, "");
        boolean validate = Util.getParam(params, Params.VALIDATE, "off").equals("on");
        boolean assign = Util.getParam(params, "assign", "off").equals("on");

        return doImport(fileType, MEFLib.UuidAction.parse(uuidAction), style, source, isTemplate, new String[]{category}, groupId,
            validate, assign, context, mefFile);
    }

    /**
     * Validates a record before it is stored, after the XSL transformation.
     */
    @FunctionalInterface
    public interface RecordValidator {
        /**
         * @return the validation rows to save once the record is stored
         * @throws Exception to reject the record: the import of the file stops
         */
        List<MetadataValidation> validate(String schema, Element metadata) throws Exception;
    }

    public static List<String> doImport(String fileType, final MEFLib.UuidAction uuidAction, final String style, final String source,
                                        final MetadataType isTemplateParam, final String[] category, final String groupId, final boolean validate, final boolean assign,
                                        final ServiceContext context, final Path mefFile) throws Exception {
        return doImport(fileType, uuidAction, style, source, isTemplateParam, category, groupId, validate, assign, context, mefFile,
            new ArrayList<>());
    }

    /**
     * Same as above, but stores the ids of the imported records in {@code importedIds} as they are created,
     * so the caller still gets the ids of the records stored before a failure if an exception is thrown.
     */
    public static List<String> doImport(String fileType, final MEFLib.UuidAction uuidAction, final String style, final String source,
                                        final MetadataType isTemplateParam, final String[] category, final String groupId, final boolean validate, final boolean assign,
                                        final ServiceContext context, final Path mefFile, final List<String> importedIds) throws Exception {
        return doImport(fileType, uuidAction, style, source, isTemplateParam, category, groupId, validate, assign, context, mefFile,
            importedIds, null);
    }

    /**
     * Same as above, with a record validator.
     *
     * @param recordValidator if not null, validates each record instead of {@code validate}, and its rows are saved
     *                        once the record is stored
     */
    public static List<String> doImport(String fileType, final MEFLib.UuidAction uuidAction, final String style, final String source,
                                        final MetadataType isTemplateParam, final String[] category, final String groupId, final boolean validate, final boolean assign,
                                        final ServiceContext context, final Path mefFile, final List<String> importedIds,
                                        final RecordValidator recordValidator) throws Exception {
        ApplicationContext applicationContext = ApplicationContextHolder.get();
        final IMetadataSchemaUtils metadataSchemaUtils = applicationContext.getBean(IMetadataSchemaUtils.class);
        final IMetadataUtils metadataUtils = applicationContext.getBean(IMetadataUtils.class);
        final IMetadataManager metadataManager = applicationContext.getBean(IMetadataManager.class);
        final AccessManager accessManager = applicationContext.getBean(AccessManager.class);
        final IMetadataOperations metadataOperations = applicationContext.getBean(IMetadataOperations.class);
        final IMetadataIndexer metadataIndexer = applicationContext.getBean(IMetadataIndexer.class);
        final IMetadataValidator metadataValidator = applicationContext.getBean(IMetadataValidator.class);
        final SettingManager sm = applicationContext.getBean(SettingManager.class);

        // Load preferred schema and set to iso19139 by default
        String preferredSchema = applicationContext.getBean(ServiceConfig.class).getValue("preferredSchema", "iso19139");

        final MetadataType[] isTemplate = {isTemplateParam};

        final List<String> metadataIdMap = importedIds;
        final List<Element> md = new ArrayList<>();
        final List<Element> fc = new ArrayList<>();

        // Try to define MEF version from mef file not from parameter
        if (fileType.equals("mef")) {
            MEFLib.Version version = MEFLib.getMEFVersion(mefFile);
            if (version != null && version.equals(MEFLib.Version.V2)) {
                fileType = "mef2";
            }
        }

        IVisitor visitor;

        if (fileType.equals("single"))
            visitor = new XmlVisitor();
        else if (fileType.equals("mef"))
            visitor = new MEFVisitor();
        else if (fileType.equals("mef2"))
            visitor = new MEF2Visitor();
        else
            throw new BadArgumentException("Bad file type parameter.");

        // --- import metadata from MEF, Xml, ZIP files
        final String finalPreferredSchema = preferredSchema;
        MEFLib.visit(mefFile, visitor, new IMEFVisitor() {

            public void handleMetadata(Element metadata, int index) throws Exception {
                if (Log.isDebugEnabled(Geonet.MEF))
                    Log.debug(Geonet.MEF, "Collecting metadata:\n" + Xml.getString(metadata));
                md.add(index, metadata);
            }

            public void handleMetadataFiles(DirectoryStream<Path> metadataXmlFiles, Element info, int index) throws Exception {
                String infoSchema = "_none_";
                String uuid = null;
                if (info != null && info.getContentSize() != 0) {
                    Element general = info.getChild("general");
                    if (general != null && general.getContentSize() != 0) {
                        if (general.getChildText("schema") != null) {
                            infoSchema = general.getChildText("schema");
                        }
                        if (general.getChildText("uuid") != null) {
                            uuid = general.getChildText("uuid");
                        }
                    }
                }

                Path lastUnknownMetadataFolderName = null;
                if (Log.isDebugEnabled(Geonet.MEF))
                    Log.debug(Geonet.MEF, "info.xml says schema should be " + infoSchema);

                Element metadataValidForImport;

                Map<String, Pair<String, Element>> mdFiles = new HashMap<>();
                for (Path file : metadataXmlFiles) {
                    if (file != null && java.nio.file.Files.isRegularFile(file)) {
                        Element metadata = Xml.loadFile(file);

                        // Important folder name to identify metadata should be ../../
                        lastUnknownMetadataFolderName = file.getParent().getParent().relativize(file);

                        try {
                            String metadataSchema = metadataSchemaUtils.autodetectSchema(metadata, null);
                            // If local node doesn't know metadata
                            // schema try to load next xml file.
                            if (metadataSchema == null) {
                                continue;
                            }

                            String currFile = "Found metadata file " + file.getParent().getParent().relativize(file);

                            mdFiles.put(metadataSchema, Pair.read(currFile, metadata));

                        } catch (NoSchemaMatchesException e) {
                            Log.debug(Geonet.MEF, "No schema match for " + lastUnknownMetadataFolderName + ".");
                        }
                    }
                }

                if (mdFiles.size() == 0) {
                    throw new BadFormatEx(uuid + " / No valid metadata file found" + ((lastUnknownMetadataFolderName == null) ?
                        "" :
                        (" in " + lastUnknownMetadataFolderName)) + ".");
                }

                // 1st: Select metadata with schema in info file
                Pair<String, Element> mdInform = mdFiles.get(infoSchema);
                if (mdInform != null) {
                    if (Log.isDebugEnabled(Geonet.MEF)) {
                        Log.debug(Geonet.MEF, mdInform.one() + " with info.xml schema (" + infoSchema + ").");
                    }
                    metadataValidForImport = mdInform.two();
                    handleMetadata(metadataValidForImport, index);
                    return;
                }

                // 2nd: Select metadata with preferredSchema
                mdInform = mdFiles.get(finalPreferredSchema);
                if (mdInform != null) {
                    if (Log.isDebugEnabled(Geonet.MEF)) {
                        Log.debug(Geonet.MEF, mdInform.one() + " with preferred schema (" + finalPreferredSchema + ").");
                    }
                    metadataValidForImport = mdInform.two();
                    handleMetadata(metadataValidForImport, index);
                    return;
                }

                // Lastly: Select the first metadata in the map
                String metadataSchema = (String) mdFiles.keySet().toArray()[0];
                mdInform = mdFiles.get(metadataSchema);
                if (Log.isDebugEnabled(Geonet.MEF)) {
                    Log.debug(Geonet.MEF, mdInform.one() + " with known schema (" + metadataSchema + ").");
                }
                metadataValidForImport = mdInform.two();

                // Import valid metadata
                handleMetadata(metadataValidForImport, index);
            }

            // --------------------------------------------------------------------

            public void handleFeatureCat(Element featureCat, int index) throws Exception {
                if (featureCat != null) {
                    if (Log.isDebugEnabled(Geonet.MEF))
                        Log.debug(Geonet.MEF, "Collecting feature catalog:\n" + Xml.getString(featureCat));
                }
                fc.add(index, featureCat);
            }

            // --------------------------------------------------------------------

            /**
             * Record is not a template by default. No category attached to
             * record by default. No stylesheet used by default. If no site
             * identifier provided, use current node id by default. No
             * validation by default.
             * <p/>
             * If record is a template and not a MEF file always generate a new
             * UUID.
             */
            public void handleInfo(Element info, int index) throws Exception {
                String uuid = null;
                String createDate = null;
                String changeDate = null;
                String sourceName = null;
                Map<String, String> sourceTranslations = Maps.newHashMap();
                // Schema in info.xml is not used here anymore.
                // It is used in handleMetadataFiles as the first option to pick a
                // metadata file from those in a metadata dir in a MEF2
                // String schema = null;
                String rating = null;
                String popularity = null;
                Element categs = null;
                final Element privileges;

                // Apply a stylesheet transformation if requested

                if (!style.equals("_none_")) {
                    FilePathChecker.verify(style);

                    final GeonetworkDataDirectory dataDirectory = applicationContext.getBean(GeonetworkDataDirectory.class);
                    Path xsltPath = dataDirectory.getXsltConversion(style);
                    if (Files.exists(xsltPath)) {
                        md.add(index, Xml.transform(md.get(index), xsltPath));
                    } else {
                        throw new Exception(String.format("XSL transformation '%s' not found.", style));
                    }
                }

                final Element metadata = md.get(index);
                String schema = metadataSchemaUtils.autodetectSchema(metadata, null);

                if (schema == null)
                    throw new Exception("Unknown schema");

                if (isTemplate[0] == null) {
                    try {
                        readTypeFromInfo(info, isTemplate);
                    } catch (RuntimeException e) {
                        isTemplate[0] = MetadataType.METADATA;
                    }
                }
                // Handle non MEF files insertion
                if (info.getChildren().isEmpty()) {
                    if (category != null) {
                        categs = new Element("categories");
                        for (String c : category) {
                            // TODO: convert id to name ?
                            categs.addContent((new Element("category")).setAttribute("name", c));
                        }
                    }
                    privileges = new Element("group");
                    privileges.addContent(new Element("operation").setAttribute("name", "view"));
                    privileges.addContent(new Element("operation").setAttribute("name", "editing"));
                    privileges.addContent(new Element("operation").setAttribute("name", "download"));
                    privileges.addContent(new Element("operation").setAttribute("name", "notify"));
                    privileges.addContent(new Element("operation").setAttribute("name", "dynamic"));
                    privileges.addContent(new Element("operation").setAttribute("name", "featured"));

                    if (isTemplate[0] == MetadataType.METADATA) {
                        // Get the Metadata uuid if it's not a template.
                        uuid = metadataUtils.extractUUID(schema, md.get(index));
                    } else if (isTemplate[0] == MetadataType.SUB_TEMPLATE) {
                        // Get subtemplate uuid if defined in @uuid at root
                        uuid = md.get(index).getAttributeValue("uuid");
                    } else if (isTemplate[0] == MetadataType.TEMPLATE_OF_SUB_TEMPLATE) {
                        // Get subtemplate uuid if defined in @uuid at root
                        uuid = md.get(index).getAttributeValue("uuid");
                    }

                } else {
                    if (Log.isDebugEnabled(Geonet.MEF))
                        Log.debug(Geonet.MEF, "Collecting info file:\n" + Xml.getString(info));

                    categs = info.getChild("categories");
                    privileges = info.getChild("privileges");

                    Element general = info.getChild("general");

                    uuid = general.getChildText("uuid");
                    createDate = general.getChildText("createDate");
                    changeDate = general.getChildText("changeDate");
                    // If "assign" checkbox is set to true, we assign the metadata to the current catalog siteID/siteName
                    if (assign) {
                        if (Log.isDebugEnabled(Geonet.MEF)) {
                            Log.debug(Geonet.MEF, "Assign to local catalog");
                        }
                    } else {
                        // --- If siteId is not set, set to current node
                        sourceName = general.getChildText("siteName");
                        sourceTranslations = translationXmlToLangMap(general.getChildren("siteTranslations"));
                        if (Log.isDebugEnabled(Geonet.MEF))
                            Log.debug(Geonet.MEF, "Assign to catalog: " + source);
                    }
                    rating = general.getChildText("rating");
                    popularity = general.getChildText("popularity");
                }

                if (schema.startsWith("iso19139")) {
                    // In GeoNetwork 3.x, links to resources changed:
                    // * thumbnails contains full URL instead of file name only
                    // * API mode change old URL structure.
                    try {
                        MetadataResourceDatabaseMigration.updateMetadataResourcesLink(metadata, null, sm);
                    } catch (UnsupportedOperationException ex) {
                        // Ignore, this is triggered when importing templates with empty gmd:fileIdentifier, should not fail.
                    }
                }

                // Harvesters: a record that cannot be imported because it exists is not validated (#9432).
                if (recordValidator != null && uuidAction == MEFLib.UuidAction.NOTHING && StringUtils.isNotBlank(uuid) && metadataUtils.existsMetadataUuid(uuid)) {
                    throw new UnAuthorizedException(RECORD_EXISTS, null);
                }

                final List<MetadataValidation> validationRows =
                    recordValidator == null ? null : recordValidator.validate(schema, metadata);

                if (validate && recordValidator == null) {
                    Integer groupIdVal = null;
                    if (org.apache.commons.lang.StringUtils.isNotEmpty(groupId)) {
                        groupIdVal = Integer.parseInt(groupId);
                    }

                    // Validate xsd and schematron
                    metadataValidator.validateExternalMetadata(schema, metadata, context, " ", groupIdVal);
                }

                try {
                    importRecord(uuid, uuidAction, md, schema, index, source, sourceName, sourceTranslations, context, metadataIdMap,
                        createDate, changeDate, groupId, isTemplate[0], recordValidator == null);
                } catch (Exception e) {
                    throw new Exception("Failed to import metadata with uuid '" + uuid + "'. " + e.getLocalizedMessage(), e);
                }

                if (!fc.isEmpty() && fc.get(index) != null) {
                    // UUID is set as @uuid in root element
                    uuid = UUID.randomUUID().toString();

                    fc.add(index, metadataUtils.setUUID("iso19110", uuid, fc.get(index)));

                    //
                    // insert metadata
                    //
                    int userid = context.getUserSession().getUserIdAsInt();
                    String group = null;
                    String docType = null;
                    String title = null;
                    String category = null;
                    boolean ufo = false;
                    String fcId = metadataManager
                        .insertMetadata(context, "iso19110", fc.get(index), uuid, userid, group, source, isTemplate[0].codeString, docType,
                            category, createDate, changeDate, ufo, IndexingMode.full);

                    if (Log.isDebugEnabled(Geonet.MEF))
                        Log.debug(Geonet.MEF, "Adding Feature catalog with uuid: " + uuid);

                    // Create database relation between metadata and feature
                    // catalog
                    String mdId = metadataIdMap.get(index);

                    final MetadataRelationRepository relationRepository = context.getBean(MetadataRelationRepository.class);
                    final MetadataRelation relation = new MetadataRelation();
                    relation.setId(new MetadataRelationId(Integer.valueOf(mdId), Integer.valueOf(fcId)));

                    relationRepository.save(relation);

                    metadataIdMap.add(fcId);
                    // TODO : privileges not handled for feature catalog ...
                }

                final int iMetadataId = Integer.valueOf(metadataIdMap.get(index));

                final String finalPopularity = popularity;
                final String finalRating = rating;
                final Element finalCategs = categs;
                final String finalGroupId = groupId;
                metadataManager.update(iMetadataId, new Updater<AbstractMetadata>() {
                    @Override
                    public void apply(@Nonnull final AbstractMetadata metadata) {
                        final MetadataDataInfo dataInfo = metadata.getDataInfo();
                        if (finalPopularity != null) {
                            dataInfo.setPopularity(Integer.valueOf(finalPopularity));
                        }
                        if (finalRating != null) {
                            dataInfo.setRating(Integer.valueOf(finalRating));
                        }
                        dataInfo.setType(isTemplate[0]);

                        metadata.getHarvestInfo().setHarvested(false);

                        addCategoriesToMetadata(metadata, finalCategs, context);


                        if (finalGroupId == null || finalGroupId.equals("")) {
                            Group ownerGroup = addPrivileges(context, accessManager, metadataOperations, iMetadataId, privileges);
                            if (ownerGroup != null) {
                                metadata.getSourceInfo().setGroupOwner(ownerGroup.getId());
                            }
                        } else {
                            final OperationAllowedRepository allowedRepository = context.getBean(OperationAllowedRepository.class);
                            final Set<OperationAllowed> allowedSet = addOperations(context, accessManager, metadataOperations, privileges, iMetadataId,
                                Integer.valueOf(finalGroupId));
                            allowedRepository.saveAll(allowedSet);
                        }
                    }
                });

                if (validationRows != null) {
                    metadataValidator.saveValidationStatus(iMetadataId, validationRows);
                } else if (validate) {
                    AbstractMetadata md = metadataUtils.findOne(iMetadataId);

                    if (md != null) {
                        // Persist the validation status
                        metadataValidator.doValidate(md, context.getLanguage());
                    }
                }

                metadataIndexer.indexMetadata(metadataIdMap.get(index), DirectIndexSubmitter.INSTANCE, IndexingMode.full);
            }

            // --------------------------------------------------------------------

            public void handlePublicFile(String file, String changeDate, InputStream is, int index) throws Exception {
                if (Log.isDebugEnabled(Geonet.MEF)) {
                    Log.debug(Geonet.MEF, "Adding public file with name=" + file);
                }
                saveFile(context, metadataIdMap.get(index), MetadataResourceVisibility.PUBLIC, file, changeDate, is);
            }

            // --------------------------------------------------------------------

            public void handlePrivateFile(String file, String changeDate, InputStream is, int index) throws Exception {
                if (Log.isDebugEnabled(Geonet.MEF))
                    Log.debug(Geonet.MEF, "Adding private file with name=" + file);
                saveFile(context, metadataIdMap.get(index), MetadataResourceVisibility.PRIVATE, file, changeDate, is);
            }

            public void indexMetadata(int index) throws Exception {
                metadataIndexer.indexMetadata(metadataIdMap.get(index), DirectIndexSubmitter.INSTANCE, IndexingMode.full);
            }

        });

        return metadataIdMap;
    }

    public static void addCategoriesToMetadata(AbstractMetadata metadata, Element finalCategs, ServiceContext context) {
        if (finalCategs != null) {
            final MetadataCategoryRepository categoryRepository = context.getBean(MetadataCategoryRepository.class);
            for (Object cat : finalCategs.getChildren()) {
                Element categoryEl = (Element) cat;
                String catName = categoryEl.getAttributeValue("name");
                final MetadataCategory oneByName = categoryRepository.findOneByName(catName);

                if (oneByName == null) {
                    if (Log.isDebugEnabled(Geonet.MEF)) {
                        Log.debug(Geonet.MEF, " - Skipping non-existent category : " + catName);
                    }
                } else {
                    // --- metadata category exists locally
                    if (Log.isDebugEnabled(Geonet.MEF)) {
                        Log.debug(Geonet.MEF, " - Setting category : " + catName);
                    }
                    metadata.getCategories().add(oneByName);
                }
            }
        }
    }

    /**
     * Imports one record: inserts it, or for an existing UUID applies the {@code uuidAction}. An overwritten
     * record that has a validation status is validated again.
     *
     * @param uuid               the record UUID; when blank, or with {@link MEFLib.UuidAction#GENERATEUUID}, a new
     *                           UUID is generated and set in the record
     * @param uuidAction         what to do when a record with this UUID exists: fail
     *                           ({@link MEFLib.UuidAction#NOTHING}), update it ({@link MEFLib.UuidAction#OVERWRITE}),
     *                           delete and insert it again ({@link MEFLib.UuidAction#REMOVE_AND_REPLACE}) or import it
     *                           with a new UUID ({@link MEFLib.UuidAction#GENERATEUUID})
     * @param md                 the records of the file; the one at {@code index} is imported (and replaced in the
     *                           list when its UUID changes)
     * @param schema             the schema identifier of the record
     * @param index              the position of the record in {@code md}, and of its id in {@code id}
     * @param source             the source (site) uuid of the record; required unless a new UUID is generated
     * @param sourceName         the source name, used to register an unknown source
     * @param sourceTranslations the translations of the source name, used to register an unknown source
     * @param context            the service context; its user must be able to edit an existing record
     * @param id                 receives the internal id of the imported record at {@code index}
     * @param createDate         the creation date of a new record, or null for now
     * @param changeDate         the change date of a new record, or null for now
     * @param groupId            the group owner of a new record
     * @param isTemplate         the record type (metadata, template, sub-template...)
     * @throws UnAuthorizedException when the record exists and cannot be imported with this {@code uuidAction}
     *                               or the user cannot edit it
     */
    public static void importRecord(String uuid, MEFLib.UuidAction uuidAction, List<Element> md, String schema, int index, String source,
                                    String sourceName, Map<String, String> sourceTranslations, ServiceContext context, List<String> id, String createDate,
                                    String changeDate, String groupId, MetadataType isTemplate) throws Exception {
        importRecord(uuid, uuidAction, md, schema, index, source, sourceName, sourceTranslations, context, id, createDate,
            changeDate, groupId, isTemplate, true);
    }

    /**
     * Imports one record: inserts it, or for an existing UUID applies the {@code uuidAction}.
     *
     * @param uuid               the record UUID; when blank, or with {@link MEFLib.UuidAction#GENERATEUUID}, a new
     *                           UUID is generated and set in the record
     * @param uuidAction         what to do when a record with this UUID exists: fail
     *                           ({@link MEFLib.UuidAction#NOTHING}), update it ({@link MEFLib.UuidAction#OVERWRITE}),
     *                           delete and insert it again ({@link MEFLib.UuidAction#REMOVE_AND_REPLACE}) or import it
     *                           with a new UUID ({@link MEFLib.UuidAction#GENERATEUUID})
     * @param md                 the records of the file; the one at {@code index} is imported (and replaced in the
     *                           list when its UUID changes)
     * @param schema             the schema identifier of the record
     * @param index              the position of the record in {@code md}, and of its id in {@code id}
     * @param source             the source (site) uuid of the record; required unless a new UUID is generated
     * @param sourceName         the source name, used to register an unknown source
     * @param sourceTranslations the translations of the source name, used to register an unknown source
     * @param context            the service context; its user must be able to edit an existing record
     * @param id                 receives the internal id of the imported record at {@code index}
     * @param createDate         the creation date of a new record, or null for now
     * @param changeDate         the change date of a new record, or null for now
     * @param groupId            the group owner of a new record
     * @param isTemplate         the record type (metadata, template, sub-template...)
     * @param refreshValidation  whether an overwritten record that has a validation status is validated again;
     *                           false when the caller validates the record itself (harvesters)
     * @throws UnAuthorizedException when the record exists and cannot be imported with this {@code uuidAction}
     *                               or the user cannot edit it
     */
    public static void importRecord(String uuid, MEFLib.UuidAction uuidAction, List<Element> md, String schema, int index, String source,
                                    String sourceName, Map<String, String> sourceTranslations, ServiceContext context, List<String> id, String createDate,
                                    String changeDate, String groupId, MetadataType isTemplate, boolean refreshValidation) throws Exception {

        GeonetContext gc = (GeonetContext) context.getHandlerContext(Geonet.CONTEXT_NAME);
        IMetadataUtils metadataUtils = gc.getBean(IMetadataUtils.class);
        AccessManager accessManager = gc.getBean(AccessManager.class);
        IMetadataStatus metadataStatus = gc.getBean(IMetadataStatus.class);
        IMetadataManager metadataManager = gc.getBean(IMetadataManager.class);

        if (StringUtils.isBlank(uuid) || uuidAction == MEFLib.UuidAction.GENERATEUUID) {
            String newuuid = UUID.randomUUID().toString();
            source = null;

            if (StringUtils.isNotBlank(uuid)) {
                md.add(index, updateMetadataUuidReferences(md.get(index), uuid, newuuid));
            }

            Log.debug(Geonet.MEF, "Replacing UUID " + uuid + " with " + newuuid);
            uuid = newuuid;

            // --- set uuid inside metadata
            md.add(index, metadataUtils.setUUID(schema, uuid, md.get(index)));
        } else {
            if (sourceName == null)
                sourceName = "???";

            if (source == null || source.trim().length() == 0)
                throw new Exception("Missing siteId parameter from info.xml file");

            // --- only update sources table if source is not current site
            SourceRepository sourceRepository = context.getBean(SourceRepository.class);
            Source sourceObject = sourceRepository.findOneByUuid(source);
            if (sourceObject == null || (!source.equals(gc.getBean(SettingManager.class).getSiteId())
                && SourceType.harvester != sourceObject.getType())) {
                Source source1 = new Source(source, sourceName, sourceTranslations, SourceType.externalportal);
                context.getBean(SourceRepository.class).save(source1);
            }
        }

        boolean metadataExist = metadataUtils.existsMetadataUuid(uuid);

        SettingManager settingManager = gc.getBean(SettingManager.class);
        boolean isMdWorkflowEnable = settingManager.getValueAsBool(Settings.METADATA_WORKFLOW_ENABLE);

        String metadataId = "";
        if (metadataExist && uuidAction == MEFLib.UuidAction.NOTHING) {
            throw new UnAuthorizedException(RECORD_EXISTS, null);
        } else if (metadataExist && uuidAction == MEFLib.UuidAction.OVERWRITE) {
            String recordToUpdateId = metadataUtils.getMetadataId(uuid);

            if (isMdWorkflowEnable) {
                // If there is a working copy get its id otherwise create a new one and get its id
                recordToUpdateId = metadataUtils.startEditingSession(context, recordToUpdateId).toString();
            }

            if (accessManager.canEdit(context, recordToUpdateId)) {
                MetadataValidationRepository metadataValidationRepository =
                    context.getBean(MetadataValidationRepository.class);
                List<MetadataValidation> validationStatus = metadataValidationRepository
                    .findAllById_MetadataId(Integer.parseInt(recordToUpdateId));

                // Refresh validation status if set
                boolean validate = refreshValidation && !validationStatus.isEmpty();
                metadataManager.updateMetadata(
                    context, recordToUpdateId, md.get(index),
                    validate, true,
                    context.getLanguage(),
                    null, true, IndexingMode.full);
                metadataId = recordToUpdateId;
            } else {
                throw new UnAuthorizedException("User has no privilege to overwrite existing metadata", null);
            }
        } else if (metadataExist && uuidAction == MEFLib.UuidAction.REMOVE_AND_REPLACE) {
            if (isMdWorkflowEnable) {
                throw new UnAuthorizedException("Remove and replace mode is not allowed when workflow is enabled. Use the metadata editor.", null);
            }

            try {
                if (accessManager.canEdit(context, metadataUtils.getMetadataId(uuid))) {
                    if (Log.isDebugEnabled(Geonet.MEF)) {
                        Log.debug(Geonet.MEF, "Deleting existing metadata with UUID : " + uuid);
                    }

                    metadataManager.deleteMetadata(context, metadataUtils.getMetadataId(uuid), DirectDeletionSubmitter.INSTANCE);
                    metadataManager.flush();
                } else {
                    throw new UnAuthorizedException("User has no privilege to replace existing metadata", null);
                }
            } catch (Exception e) {
                throw new Exception(" Existing metadata with UUID " + uuid + " could not be deleted. Error is: " + e.getMessage());
            }
            metadataId = insertMetadata(uuid, md, schema, index, source, context, createDate, changeDate, groupId, isTemplate, metadataStatus, metadataManager);
        } else {
            metadataId = insertMetadata(uuid, md, schema, index, source, context, createDate, changeDate, groupId, isTemplate, metadataStatus, metadataManager);
        }

        id.add(index, metadataId);

    }

    private static String insertMetadata(String uuid, List<Element> md, String schema, int index, String source, ServiceContext context, String createDate, String changeDate, String groupId, MetadataType isTemplate, IMetadataStatus metadataStatus, IMetadataManager metadataManager) throws Exception {
        if (Log.isDebugEnabled(Geonet.MEF))
            Log.debug(Geonet.MEF, "Adding metadata with uuid:" + uuid);

        int userid = context.getUserSession().getUserIdAsInt();
        String docType = null;
        String category = null;
        boolean ufo = false;

        String metadataId = metadataManager
            .insertMetadata(context, schema, md.get(index), uuid, userid, groupId, source, isTemplate.codeString, docType, category,
                createDate, changeDate, ufo, IndexingMode.none);

        metadataStatus.activateWorkflowIfConfigured(context, metadataId, groupId);
        return metadataId;
    }

    private static void saveFile(ServiceContext context, String id, MetadataResourceVisibility access, String file, String changeDate,
                                 InputStream is) throws Exception {
        final Store store = context.getBean("resourceStore", Store.class);
        final IMetadataUtils metadataUtils = context.getBean(IMetadataUtils.class);
        final String metadataUuid = metadataUtils.getMetadataUuid(id);
        assert metadataUuid != null;
        store.putResource(context, metadataUuid, file, is, new ISODate(changeDate).toDate(), access, true);
    }

    /**
     * Add privileges according to information file.
     */
    private static Group addPrivileges(final ServiceContext context, final AccessManager accessManager, final IMetadataOperations metadataOperations, final int metadataId, final Element privil) {

        final GroupRepository groupRepository = context.getBean(GroupRepository.class);
        final OperationAllowedRepository allowedRepository = context.getBean(OperationAllowedRepository.class);

        @SuppressWarnings("unchecked") List<Element> list = privil.getChildren("group");

        Group owner = null;
        Set<OperationAllowed> opAllowedToAdd = new HashSet<>();
        List<Group> groupsToAdd = new ArrayList<>();

        for (Element group : list) {
            String grpName = group.getAttributeValue("name");
            boolean groupOwner = group.getAttributeValue("groupOwner") != null;
            Group groupEntity = groupRepository.findByName(grpName);

            if (groupEntity == null) {
                if (Log.isDebugEnabled(Geonet.MEF)) {
                    Log.debug(Geonet.MEF, " - Skipping non-existent group : " + grpName);
                }
            } else {
                // --- metadata group exists locally
                if (Log.isDebugEnabled(Geonet.MEF)) {
                    Log.debug(Geonet.MEF, " - Setting privileges for group : " + grpName);
                }

                groupsToAdd.add(groupEntity);
                opAllowedToAdd.addAll(addOperations(context, accessManager, metadataOperations, group, metadataId, groupEntity.getId()));
                if (groupOwner) {
                    if (Log.isDebugEnabled(Geonet.MEF)) {
                        Log.debug(Geonet.MEF, grpName + " set as group Owner ");
                    }
                    owner = groupEntity;
                }
            }
        }
        allowedRepository.saveAll(opAllowedToAdd);
        return owner;
    }

    /**
     * Add operations according to information file.
     */
    private static Set<OperationAllowed> addOperations(final ServiceContext context, final AccessManager accessManager, final IMetadataOperations metadataOperations, final Element group,
                                                       final int metadataId, final int grpId) {
        @SuppressWarnings("unchecked") List<Element> operations = group.getChildren("operation");

        Set<OperationAllowed> toAdd = new HashSet<>();
        for (Element operation : operations) {
            String opName = operation.getAttributeValue("name");

            int opId = accessManager.getPrivilegeId(opName);

            if (opId == -1) {
                if (Log.isDebugEnabled(Geonet.MEF)) {
                    Log.debug(Geonet.MEF, "   Skipping --> " + opName);
                }
            } else {
                // --- operation exists locally

                if (Log.isDebugEnabled(Geonet.MEF)) {
                    Log.debug(Geonet.MEF, "   Adding --> " + opName);
                }
                Optional<OperationAllowed> opAllowed = metadataOperations.getOperationAllowedToAdd(context, metadataId, grpId, opId);
                if (opAllowed.isPresent()) {
                    toAdd.add(opAllowed.get());
                }
            }
        }

        return toAdd;
    }

    /**
     * Replace oldUuid references by newUuid.
     * This will update metadata identifier, but also other usages
     * which may be in graphicOverview URLs, resources identifier,
     * metadata point of truth URL, ...
     */
    private static Element updateMetadataUuidReferences(Element xml, String oldUuid, String newUuid) throws IOException, JDOMException {
        String data = Xml.getString(xml);
        return Xml.loadString(data.replace(oldUuid, newUuid), false);
    }

    private static void readTypeFromInfo(Element info, MetadataType[] isTemplate) {
        Element generalElem = info.getChild("general");
        String isTemplateStr = generalElem.getChildText("isTemplate");
        if ("false".equalsIgnoreCase(isTemplateStr.trim())) {
            isTemplate[0] = MetadataType.METADATA;
        } else if ("true".equalsIgnoreCase(isTemplateStr.trim())) {
            isTemplate[0] = MetadataType.TEMPLATE;
        } else {
            isTemplate[0] = MetadataType.lookup(isTemplateStr.trim());
        }
    }
}

// =============================================================================

