/*
 * =============================================================================
 * ===	Copyright (C) 2001-2022 Food and Agriculture Organization of the
 * ===	United Nations (FAO-UN), United Nations World Food Programme (WFP)
 * ===	and United Nations Environment Programme (UNEP)
 * ===
 * ===	This program is free software; you can redistribute it and/or modify
 * ===	it under the terms of the GNU General Public License as published by
 * ===	the Free Software Foundation; either version 2 of the License, or (at
 * ===	your option) any later version.
 * ===
 * ===	This program is distributed in the hope that it will be useful, but
 * ===	WITHOUT ANY WARRANTY; without even the implied warranty of
 * ===	MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * ===	General Public License for more details.
 * ===
 * ===	You should have received a copy of the GNU General Public License
 * ===	along with this program; if not, write to the Free Software
 * ===	Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA 02110-1301, USA
 * ===
 * ===	Contact: Jeroen Ticheler - FAO - Viale delle Terme di Caracalla 2,
 * ===	Rome - Italy. email: geonetwork@osgeo.org
 * ==============================================================================
 */

package org.fao.geonet.api.records.attachments;

import jeeves.server.context.ServiceContext;
import org.apache.commons.io.input.BoundedInputStream;
import org.fao.geonet.api.exception.InputStreamLimitExceededException;
import org.fao.geonet.api.exception.ResourceAlreadyExistException;
import org.fao.geonet.api.exception.ResourceNotFoundException;
import org.fao.geonet.constants.Geonet;
import org.fao.geonet.domain.MetadataResource;
import org.fao.geonet.domain.MetadataResourceContainer;
import org.fao.geonet.domain.MetadataResourceVisibility;
import org.fao.geonet.kernel.GeonetworkDataDirectory;
import org.fao.geonet.kernel.setting.SettingManager;
import org.fao.geonet.lib.Lib;
import org.fao.geonet.utils.IO;
import org.fao.geonet.utils.Log;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.AbstractResource;
import org.springframework.core.io.PathResource;
import org.springframework.core.io.Resource;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.Channels;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.FileSystem;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * A FileSystemStore store resources files in the catalog data directory. Each metadata record as a directory in the data directory
 * containing a public and a private folder.
 *
 * <pre>
 *     datadir
 *      |-{{sequence_folder}}
 *      |    |-{{metadata_id}}
 *      |    |    |-private
 *      |    |    |-public
 *      |    |        |--doc.pdf
 * </pre>
 */
public class FilesystemStore extends AbstractStore {
    public static final String DEFAULT_FILTER = "*.*";

    @Autowired
    SettingManager settingManager;

    public FilesystemStore() {
    }

    @Override
    public List<MetadataResource> getResources(ServiceContext context, String metadataUuid, MetadataResourceVisibility visibility,
                                               String filter, Boolean approved, boolean includeAdditionalIndexedProperties) throws Exception {
        int metadataId = canDownload(context, metadataUuid, visibility, approved);

        Path metadataDir = Lib.resource.getMetadataDir(getDataDirectory(context), metadataId);
        Path resourceTypeDir = metadataDir.resolve(visibility.toString());

        List<MetadataResource> resourceList = new ArrayList<>();
        if (filter == null) {
            filter = FilesystemStore.DEFAULT_FILTER;
        }
        try (DirectoryStream<Path> directoryStream = Files.newDirectoryStream(resourceTypeDir, filter)) {
            for (Path path: directoryStream) {
                MetadataResource resource = new FilesystemStoreResource(metadataUuid, metadataId, path.getFileName().toString(),
                                                                        settingManager.getNodeURL() + "api/records/", visibility,
                                                                        Files.size(path),
                                                                        new Date(Files.getLastModifiedTime(path).toMillis()), approved);
                resourceList.add(resource);
            }
        } catch (IOException ignored) {
        }

        resourceList.sort(MetadataResourceVisibility.sortByFileName);

        return resourceList;
    }

    @Override
    public ResourceHolder getResource(final ServiceContext context, final String metadataUuid, final MetadataResourceVisibility visibility,
                                      final String resourceId, Boolean approved) throws Exception {
        int metadataId = canDownload(context, metadataUuid, visibility, approved);
        checkResourceId(resourceId);

        final Path resourceFile = Lib.resource.getDir(visibility.toString(), metadataId).
                resolve(getFilename(metadataUuid, resourceId));

        if (Files.exists(resourceFile)) {
            return new FilesystemResourceHolder(resourceFile, getResourceDescription(context, metadataUuid, visibility, resourceFile, approved));
        } else {
            throw new ResourceNotFoundException(
                String.format("Metadata resource '%s' not found for metadata '%s'", resourceId, metadataUuid))
                .withMessageKey("exception.resourceNotFound.resource", new String[]{ resourceId })
                .withDescriptionKey("exception.resourceNotFound.resource.description", new String[]{ resourceId, metadataUuid });
        }
    }

    @Override
    public MetadataResource getResourceMetadata(ServiceContext context, String metadataUuid, MetadataResourceVisibility visibility, String resourceId, Boolean approved) throws Exception {
        int metadataId = canDownload(context, metadataUuid, visibility, approved);
        checkResourceId(resourceId);

        final Path resourceFile = Lib.resource.getDir(visibility.toString(), metadataId).
            resolve(getFilename(metadataUuid, resourceId));

        if (Files.exists(resourceFile)) {
            return getResourceDescription(context, metadataUuid, visibility, resourceFile, approved);
        } else {
            throw new ResourceNotFoundException(
                String.format("Metadata resource '%s' not found for metadata '%s'", resourceId, metadataUuid))
                .withMessageKey("exception.resourceNotFound.resource", new String[]{ resourceId })
                .withDescriptionKey("exception.resourceNotFound.resource.description", new String[]{ resourceId, metadataUuid });
        }
    }

    @Override
    public ResourceHolder getResourceWithRange(ServiceContext context, String metadataUuid, MetadataResourceVisibility visibility, String resourceId, Boolean approved, long start, long end) throws Exception {
        // The API streams the resource as it is: it must only contain the bytes of the range.
        ResourceHolder holder = getResource(context, metadataUuid, visibility, resourceId, approved);
        Path path = getResourcePath(holder.getResource(), context);
        return new FilesystemResourceHolder(new PathRangeResource(path, start, end), holder.getMetadata());
    }


    @Override
    public ResourceHolder getResourceInternal(
        final String metadataUuid,
        final MetadataResourceVisibility visibility,
        final String resourceId,
        Boolean approved) throws Exception {
        int metadataId = getAndCheckMetadataId(metadataUuid, approved);
        checkResourceId(resourceId);

        final Path resourceFile = Lib.resource.getDir(visibility.toString(), metadataId).
            resolve(getFilename(metadataUuid, resourceId));

        if (Files.exists(resourceFile)) {
            return new FilesystemResourceHolder(resourceFile, null);
        } else {
            throw new ResourceNotFoundException(
                String.format("Metadata resource '%s' not found for metadata '%s'", resourceId, metadataUuid));
        }
    }

    public MetadataResource getResourceDescription(final ServiceContext context, String metadataUuid, MetadataResourceVisibility visibility,
                                                   String filename, Boolean approved) throws Exception {
        Path path = getPath(context, metadataUuid, visibility, filename, approved);
        return getResourceDescription(context, metadataUuid, visibility, path, approved);
    }

    /**
     * Get the resource description or null if the file doesn't exist.
     * @param context the service context.
     * @param metadataUuid the uuid of the owner metadata record.
     * @param visibility is the resource is public or not.
     * @param filePath the path to the resource.
     * @param approved if the metadata draft has been approved or not
     * @return the resource description or {@code null} if there is any problem accessing the file.
     */
    private MetadataResource getResourceDescription(final ServiceContext context, final String metadataUuid,
                                                    final MetadataResourceVisibility visibility, final Path filePath, Boolean approved) {
        FilesystemStoreResource result = null;

        try {
            int metadataId = getAndCheckMetadataId(metadataUuid, approved);
            long fileSize = Files.size(filePath);
            result = new FilesystemStoreResource(metadataUuid, metadataId, filePath.getFileName().toString(),
                settingManager.getNodeURL() + "api/records/", visibility, fileSize,
                new Date(Files.getLastModifiedTime(filePath).toMillis()), approved);
        } catch (IOException e) {
            Log.error(Geonet.RESOURCES, "Error getting size of file " + filePath + ": "
                + e.getMessage(), e);
        } catch (Exception e) {
            Log.error(Geonet.RESOURCES, "Error in getResourceDescription: "
                + e.getMessage(), e);
        }
        return result;
    }

    @Override
    public MetadataResourceContainer getResourceContainerDescription(ServiceContext context, String metadataUuid, Boolean approved) throws Exception {

        int metadataId = getAndCheckMetadataId(metadataUuid, approved);
        final Path metadataDir = Lib.resource.getMetadataDir(getDataDirectory(context), metadataId);
        if (!Files.exists(metadataDir)) {
            try {
                Files.createDirectories(metadataDir);
            } catch (Exception e) {
                throw new IOException(
                    String.format("Can't create folder '%s' for metadata '%d'.", metadataDir, metadataId));
            }
        }

        return new FilesystemStoreResourceContainer(metadataUuid, metadataId, metadataUuid, settingManager.getNodeURL() + "api/records/", approved);
    }

    @Override
    public MetadataResource renameResource(ServiceContext context, String metadataUuid, String resourceId, String newName, Boolean approved) throws Exception {
        int metadataId = getAndCheckMetadataId(metadataUuid, approved);
        checkResourceId(newName);
        try (ResourceHolder resourceHolder = getResource(context, metadataUuid, resourceId, approved)) {
            MetadataResourceVisibility visibility = resourceHolder.getMetadata().getVisibility();
            Path currentFilePath = getResourcePath(resourceHolder.getResource(), context);
            Path newFilePath = getPath(context, metadataId, visibility, newName, approved);
            if (Files.exists(newFilePath)) {
                throw new ResourceAlreadyExistException(
                    String.format("A resource with name '%s' and status '%s' already exists for metadata '%d'.", newName, visibility, metadataId));
            }
            Files.move(currentFilePath, newFilePath);
            return getResourceDescription(context, metadataUuid, visibility, newFilePath, approved);
        } catch (IOException e) {
            throw new IOException(
                String.format("Unable to rename resource '%s' for metadata %d (%s). %s", resourceId, metadataId, metadataUuid, e.getMessage()), e);
        }
    }


    @Override
    public MetadataResource putResource(final ServiceContext context, final String metadataUuid, final String filename,
                                        final InputStream is, @Nullable final Date changeDate, final MetadataResourceVisibility visibility,
                                        Boolean approved) throws Exception {
        int metadataId = canEdit(context, metadataUuid, approved);
        checkResourceId(filename);
        Path filePath = getPath(context, metadataId, visibility, filename, approved);
        try {
            Files.copy(is, filePath, StandardCopyOption.REPLACE_EXISTING);
        } catch (InputStreamLimitExceededException e) {
            Files.deleteIfExists(filePath);
            throw e;
        }
        if (changeDate != null) {
            IO.touch(filePath, FileTime.from(changeDate.getTime(), TimeUnit.MILLISECONDS));
        }

        return getResourceDescription(context, metadataUuid, visibility, filePath, approved);
    }

    private Path getPath(ServiceContext context, String metadataUuid, MetadataResourceVisibility visibility, String fileName,
                         Boolean approved) throws Exception {
        int metadataId = getAndCheckMetadataId(metadataUuid, approved);
        return getPath(context, metadataId, visibility, fileName, approved);
    }

    private Path getPath(ServiceContext context, int metadataId, MetadataResourceVisibility visibility, String fileName,
                         Boolean approved) throws Exception {
        final Path folderPath = ensureDirectory(context, metadataId, fileName, visibility);
        Path filePath = folderPath.resolve(fileName);
        if (Files.exists(filePath) && !approved) {
            throw new ResourceAlreadyExistException(
                    String.format("A resource with name '%s' and status '%s' already exists for metadata '%d'.", fileName, visibility,
                                  metadataId));
        }
        return filePath;
    }

    @Override
    public String delResources(ServiceContext context, int metadataId) throws Exception {
        Path metadataDir = Lib.resource.getMetadataDir(getDataDirectory(context), metadataId);
        try {
            Log.info(Geonet.RESOURCES, String.format("Deleting all files from metadataId '%d'", metadataId));
            IO.deleteFileOrDirectory(metadataDir, true);
            Log.info(Geonet.RESOURCES,
                String.format("Metadata '%d' directory removed.", metadataId));
            return String.format("Metadata '%d' directory removed.", metadataId);
        } catch (Exception e) {
            return String.format("Unable to remove metadata '%d' directory.", metadataId);
        }
    }

    @Override
    public String delResource(ServiceContext context, String metadataUuid, String resourceId, Boolean approved) throws Exception {
        int metadataId = canEdit(context, metadataUuid, approved);

        try (ResourceHolder resourceHolder = getResource(context, metadataUuid, resourceId, approved)) {
            Files.deleteIfExists(getResourcePath(resourceHolder.getResource(), context));
            Log.info(Geonet.RESOURCES,
                String.format("Resource '%s' removed for metadata %d (%s).", resourceId, metadataId, metadataUuid));
            return String.format("Metadata resource '%s' removed.", resourceId);
        } catch (IOException e) {
            Log.warning(Geonet.RESOURCES,
                String.format("Unable to remove resource '%s' for metadata %d (%s). %s", resourceId, metadataId, metadataUuid, e.getMessage()));
            return String.format("Unable to remove resource '%s'.", resourceId);
        }
    }

    @Override
    public String delResource(final ServiceContext context, final String metadataUuid, final MetadataResourceVisibility visibility,
                              final String resourceId, Boolean approved) throws Exception {
        int metadataId = canEdit(context, metadataUuid, approved);

        try (ResourceHolder resourceHolder = getResource(context, metadataUuid, visibility, resourceId, approved)) {
            Files.deleteIfExists(getResourcePath(resourceHolder.getResource(), context));
            Log.info(Geonet.RESOURCES,
                String.format("Resource '%s' removed for metadata %d (%s).", resourceId, metadataId, metadataUuid));
            return String.format("Metadata resource '%s' removed.", resourceId);
        } catch (IOException e) {
            Log.warning(Geonet.RESOURCES,
                String.format("Unable to remove resource '%s' for metadata %d (%s). %s", resourceId, metadataId, metadataUuid, e.getMessage()));
            return String.format("Unable to remove resource '%s'.", resourceId);
        }
    }

    @Override
    public MetadataResource patchResourceStatus(ServiceContext context, String metadataUuid, String resourceId,

                                                MetadataResourceVisibility visibility, Boolean approved) throws Exception {
        int metadataId = canEdit(context, metadataUuid, approved);

        ResourceHolder resourceHolder = getResource(context, metadataUuid, resourceId, approved);
        if (resourceHolder.getMetadata().getVisibility() == visibility) {
            // already the wanted visibility
            return resourceHolder.getMetadata();
        }
        final Path newFolderPath = ensureDirectory(context, metadataId, resourceId, visibility);
        Path newFilePath = newFolderPath.resolve(resourceHolder.getMetadata().getFilename());
        Files.move(getResourcePath(resourceHolder.getResource(), context), newFilePath);
        return getResourceDescription(context, metadataUuid, visibility, newFilePath, approved);
    }

    private Path ensureDirectory(final ServiceContext context, final int metadataId, final String resourceId,
                                 final MetadataResourceVisibility visibility) throws IOException {
        final Path metadataDir = Lib.resource.getMetadataDir(getDataDirectory(context), metadataId);
        final Path newFolderPath = metadataDir.resolve(visibility.toString());
        if (!Files.exists(newFolderPath)) {
            try {
                Files.createDirectories(newFolderPath);
            } catch (Exception e) {
                throw new IOException(
                        String.format("Can't create folder '%s' to store resource with name '%s' for metadata '%d'.", visibility,
                                      resourceId, metadataId));
            }
        }
        return newFolderPath;
    }

    private static GeonetworkDataDirectory getDataDirectory(ServiceContext context) {
        return context.getBean(GeonetworkDataDirectory.class);
    }

    /**
     * Retrieves the file system path of a given resource.
     * This method is required for unit tests which use an in-memory filesystem.
     *
     * @param resource The resource to retrieve the path for. Must be of type `PathResource`.
     * @param context The service context, used to access the data directory.
     * @return The `Path` object representing the file system path of the resource.
     * @throws IOException If an I/O error occurs while retrieving the path.
     * @throws IllegalArgumentException If the provided resource is not of type `PathResource`.
     */
    public static Path getResourcePath(Resource resource, ServiceContext context) throws IOException {
        if (!(resource instanceof PathResource)) {
            // This should never happen
            throw new IllegalArgumentException(
                "The resource should be of type PathResource. It is of type " + resource.getClass().getName());
        }

        PathResource pathResource = (PathResource) resource;
        FileSystem fileSystem = getDataDirectory(context).getMetadataDataDir().getFileSystem();
        return  fileSystem.getPath(pathResource.getPath());
    }

    private static class FilesystemResourceHolder implements ResourceHolder {
        private final Resource resource;
        private final MetadataResource metadata;

        private FilesystemResourceHolder(Path path, final MetadataResource metadata) {
            this(new PathResource(path), metadata);
        }

        private FilesystemResourceHolder(Resource resource, final MetadataResource metadata) {
            this.resource = resource;
            this.metadata = metadata;
        }

        @Override
        public Resource getResource() {
            return resource;
        }

        @Override
        public MetadataResource getMetadata() {
            return metadata;
        }

        @Override
        public void close() {
            // nothing to do
        }
    }

    /**
     * The bytes from {@code start} to {@code end} (inclusive) of a file.
     */
    static class PathRangeResource extends AbstractResource {
        private final Path path;
        private final long start;
        private final long length;

        PathRangeResource(Path path, long start, long end) {
            this.path = path;
            this.start = start;
            this.length = end - start + 1;
        }

        @Override
        public InputStream getInputStream() throws IOException {
            SeekableByteChannel channel = Files.newByteChannel(path, StandardOpenOption.READ);
            try {
                channel.position(start);
            } catch (IOException e) {
                channel.close();
                throw e;
            }
            return BoundedInputStream.builder()
                .setInputStream(Channels.newInputStream(channel))
                .setMaxCount(length)
                .get();
        }

        @Override
        public long contentLength() {
            return length;
        }

        @Override
        public String getDescription() {
            return "Range [" + start + "-" + (start + length - 1) + "] of " + path;
        }
    }
}
