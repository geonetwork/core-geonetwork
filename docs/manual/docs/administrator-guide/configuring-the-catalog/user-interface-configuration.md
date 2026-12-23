# User Interface Configuration

Most of the configuration parameters for the user interface can be changed by an administrator using the web interface in `Admin console` --> `Settings` --> `User Interface`.

!!! info "Important"

    Configuration of these parameters is critically important for the catalog in an operational context. Misunderstanding some settings may result in a system that does not function as expected. For example, the map can become unusable.


![](img/ui-settings.png)

By default the catalog will use the default UI configuration, named `srv`. To view and edit the settings for this configuration, choose `Create a default UI configuration`.

To add a new configuration, such as for a sub-portal (see [Portal configuration](portal-configuration.md)) choose `Add new UI configuration` and choose one or more portal identifiers from the dropdown list `UI Configuration identifier`. Additional configurations can also be used for building an external JS application, which is able to load a specific configuration.

!!! note

    Since the settings form is a long form, the `save` button is repeated at the base of the page. In either case, all settings are saved.


-   **Filter settings**: This search box can be used to filter settings in the form, for example searching for "social" will show only the settings related to the Social bar.

![](img/ui-settings-filter.png)

## General options

-   **Humanize dates**: check this box to show dates in a human-friendly format. If not set, the full date will be shown.
-   **Date format**: Define the format for dates using Moment.js syntax (e.g. `DD-MM-YYYY`).
-   **Timezone**: Define the timezone to use for displaying dates. Default is `Browser` timezone.

![](img/ui-settings-humanizedate.png)

## Footer {#user-interface-config-footer}

-   **Footer**: Select this checkbox to determine whether the GeoNetwork footer is shown. If not set, no footer will be visible.
-   **Social bar**: Select this check box to show the social media bar in the footer.
-   **Show application info and links**: If enabled, shows information about the application version and links to the GeoNetwork website and documentation in the footer.
-   **Footer custom menu items**: List of static page IDs associated with the footer section to display.
-   **RSS feeds**: List of RSS feeds links to display when the OGC API Records service is enabled.

![](img/ui-settings-footer.png)

## Top Toolbar {#user-interface-config-toptoolbar}

-   **Top toolbar**: Select this check box to determine whether the GeoNetwork top toolbar will be shown. If not set, no toolbar will be visible.
-   **List of languages**: Choose the languages from the list that should be available for translating the interface strings (available from the dropdown list in the top toolbar). If only one language remains, then no dropdown will be shown. Note that additional languages can be added, if translations are available, by selecting the `+` button below the list and adding the appropriate ISO codes.
-   **Fluid header layout**: If enabled, the header uses the full width of the browser.
-   **Show the catalog name in the Top menu**: If enabled, the name of the catalog will be shown in the top toolbar.
-   **Is header fixed**: If enabled, the header will remain fixed at the top of the page when scrolling.
-   **Show portal switcher**: If enabled, the portal switcher is displayed in the header (if multiple portals are available).
-   **Header custom menu items**: Use this setting to control the order of the default menu items and any static pages configured for the header. The default menus are: `gn-site-name-menu`, `gn-portal-switcher`, `gn-search-menu`, `gn-map-menu`, `gn-contribute-menu`, `gn-admin-menu`.

![](img/ui-settings-toptoolbar.png)

-   **Show the logo in the header**: This determines where the catalog logo should be positioned. If selected, the logo will be positioned in the header, above the top toolbar and the toolbar logo (default) removed. If unset, the logo will appear in the top toolbar.
-   **Position of logo**: These options determine where on the header the logo will be positioned.

![](img/ui-settings-toptoolbarlogo.png)

## Home Page {#user-interface-config-homepage}

-   **Home page**: Select this check box to determine whether the Logo and Link to the Home Page are visible in the top toolbar. If not set, no logo and link is shown.
-   **Application URL**: Define the URL for the home page. In the majority of cases this can be left as the default.
-   **Show search box**: Select this check box to determine whether the search box is visible on the home page.
-   **Show social bar in footer**: Select this check box to show the social media bar in the footer of the home page.
-   **Show mosaic**: Select this check box to determine whether the featured records mosaic is visible on the home page. Clicking an image opens the record page, unless a link is configured in **Overview mosaic records**. Images that fail to load (eg. a broken overview link) are not displayed; for random records, another record is displayed instead.
-   **Overview mosaic search query**: Search query used to pick random records for the mosaic (8 with the grid layout, 9 with the gallery layout) when no **Overview mosaic records** are configured. Only records with an overview are used, and each record contributes one image (its first overview); an image is never shown twice. Default (also used when the query is empty) is `-cl_status.key:obsolete`, to exclude obsolete records. For example, use `resourceType:dataset` to only show datasets.
-   **Overview mosaic records**: List of records to always display in the mosaic, instead of random ones. For each entry, set:
    -   **UUID**: the identifier of the record. The first overview of the record is used as image.
    -   **Link** (optional): the page to open when clicking the image. If empty, the record page is opened. The link must start with `#/` and opens a page of the catalog in the user language, for example `#/search?any=land%20cover` for a pre-filtered search. Other links (eg. full URLs) are ignored and the record page is opened instead.

    Use the arrows to change the order of the images.

    Records that do not exist, have no overview, that the current user is not allowed to view, or that are outside the filter of the current portal (when the home page of a sub-portal is displayed) are not displayed. This means private records can be added to the list: they are only displayed to users who can view them. Note that the user interface configuration is public, so the UUIDs in this list can be read by anyone (but not the content of the records).
-   **Overview mosaic layout**: Both layouts are displayed on a grey band.
    -   **Gallery** (default): the images are displayed with different sizes, using the full width of the page.
    -   **Grid**: the images are displayed with the same size in a centred area, with at most 4 images per row (eg. 6 images are displayed as 2 rows of 3, 7 images as a row of 4 and a row of 3).
-   **Show maps**: Select this check box to determine whether the maps panel is visible on the home page.
-   **Show welcome message in home page**: Select this check box to display a welcome message at the top of the home page. The message is configured in [Languages and translations](languages-and-translations.md#home-welcome-message) with the key `home-welcome-message` for the main portal, or `home-welcome-message-{portal}` for a sub-portal (for example `home-welcome-message-inspire`). Each sub-portal can enable or disable its own message. The message is not displayed in languages without a translation.
-   **Fluid container for Home and Search**: Select this check box to determine whether the search box is full width in the browser page or if it is fixed width and centred.

![](img/ui-settings-homepage.png)

## Search application {#user-interface-config-searchpage}

-   **Search application**: Select this check box to determine whether the search application is visible in the top toolbar. If not set, no link is shown.
-   **Application URL**: Define the URL for the search application. In the majority of cases this can be left as the default.
-   **Number of records per page**: Define the options to determine the number of records shown per page of results, and the default.
-   **Search language strategy**: Define how the search should handle multilingual content (e.g., search in UI language, search in all languages, etc.).
-   **Autocompletion configuration**: Define the configuration for the search autocompletion (JSON).
-   **Display status in footer**: Define for which record statuses a status label should be displayed in the results footer.
-   **Show batch dropdown**: Select this check box to show the batch action dropdown in the search results.
-   **Facet configuration**: See [Configuring faceted search](../../customizing-application/configuring-faceted-search.md). The configurations are defined using JSON following the [Elasticsearch Aggregations API](https://www.elastic.co/guide/en/elasticsearch/reference/current/search-aggregations-bucket.html).

![](img/ui-settings-searchpage.png)

-   **Facet field to display using tabs**: This option creates a tab for each configured facet above the search results. This can be used to further narrow down the search results. 
-   **Filters**: Define additional search criteria added to all searches and again are used primarily for external applications and sub-portals.
-   **Type of sort options**: Define the different ways by which a user can sort a set of search results. The **default sort by option** is shown below. Note that to search for example on `title` in alphabetical order it is necessary to set the order to `reverse`.
-   **List of templates for search results**: This section allows the administrator to configure templates for the layout of the search results. The default is `grid` whereas `list` is the default for the editor board.

![](img/ui-settings-searchpage3.png)


-   **Similar records** or **More like this**: Define the query used to search for similar records that are displayed at the bottom of the record view.

![](img/morelikethisconfig.png)


-   **Default template used for search results**: Define the template page for the search. Generally this can be left as the default.
-   **List of formatter for record view**: Determine the formatter used to display the search results. See [Customizing metadata views](../../customizing-application/creating-custom-view.md) for information on creating a new formatter. To add an additional view, click the blue `+` button below the list and provide a name and a URL.

![](img/ui-settings-searchpage3.png)

### Search results configuration {#user-interface-config-searchresults}

-   **Related metadata types to query**: Use this section to define the metadata types displayed when showing search results in the grid. format To add additional types, click the blue `+` button. The possible types are shown below the form.

![](img/ui-settings-searchresults.png)

### List of link types {#user-interface-config-linktypes}

-   **Links**: This section determines the types of links displayed when showing search results in the grid format. They are separated into `links`, `downloads`, `layers` and `maps` and for each type, a new entry can be added by clicking the blue `+` button below the list.

![](img/ui-settings-searchresults2.png)

-   **Display filter tags in the search results**: When checked, the filter tags are visible above the search results. The default is to not show them.

### User custom searches {#user-interface-customsearches}

-   **Enabled**: If checked the user will have the ability to create and save custom searches in the search tab. This functionality will be visible above the facets list on the left.
-   **Display featured user searches panel in home page**: If this is also enabled, an additional tab will be shown on the home page alongside `Latest news` and `Most popular`.

### Favorites (saved selections)

Favorites allow users to mark records as favorites, so they can easily find them again in the **Favorites** panel on the search page. When enabled, an **Add to ...** button is shown on each record in the search results.

The following lists are available:

-   **Favorite records**: Records the user wants to find again. For anonymous users, this list is stored in the browser. For registered users, it is stored in the catalog and available from any browser.
-   **Watch list**: Only for registered users. Users are notified by email when a record in their watch list is updated.
-   **Map list**: Records with map layers (WMS or ESRI REST) that can be added to the map in one action. This list is not kept after the page is reloaded.

Settings:

-   **Enabled**: If checked the user will have the ability to add records to their favorites from the search results.

![](img/ui-settings-searchresults3.png)

## Map Application {#user-interface-config-mappage}

This section describes how an administrator can configure the different maps in the user interface (the main map, the mini map displayed on the search result page, and the map used in the editor to draw an extent).

-   **Map Application**: The initial checkbox allows the main map tab to be disabled. In this case there will be no map tab shown in the top toolbar but the mini map and extent map described above will still be visible.
-   **Application URL**: This defines the URL for the map tab. In the majority of cases this can be left as the default.
-   **Single tile WMS**: If enabled, WMS layers are requested as a single tile instead of multiple tiles.
-   **User preference persistence**: This option determines the behaviour of cookies related to the map. The various options are listed below ('', 'sessionStorage', or 'localStorage').
-   **WPS sources**: Define the sources for WPS services (e.g., 'url', 'recent').
-   **Default tool**: Define the tool that is active by default in the map viewer.
-   **Default tool after map load**: Define the tool that is opened after the map is loaded.
-   **Auto fit on layer**: If enabled, the map automatically fits the extent of the loaded layers.

### External viewer

-   **Use an external viewer**: This option allows a third party mapping application to be used in place of the default GeoNetwork map. In this case, most of the settings below will no longer be used.
-   **Allow 3D mode**: If enabled, the user has the option to switch to 3D mode in the main map (see [Quick start](../../user-guide/quick-start/index.md)).
-   **Allow users to save maps as metadata record**: This option enables users to save layers and base maps configuration as a record in the catalog. Optionally users can add a title and an abstract.
-   **Export map as image**: If enabled, users can export the map as an image but requires CORS to be enabled on any external WMS services displayed on the map. This option is disabled by default to avoid issues with WMS layers.

![](img/ui-settings-mappage.png)

-   **Bing Map Key**: If this option is filled in, then it is possible to use Bing Maps as base layers within the map application. You must get your own key for this to work.

![](img/ui-settings-mappage2.png)

### List of preferred OGC services

Default **wms** and **wmts** services can be defined here that will be available by default to the end user. New services can be added using the blue `+` button below the protocol lists.

You can configure each map with different layers and projections.

-   **Map Projection** This is the default projection of the map. Make sure the projection is defined in **Projections to display maps into** below.

    ![](img/ui-settings-mapprojection.png)

-   **List of map projections to display bounding box coordinates in** This is used in the map when editing a record and defining the bounding box extent. Make sure the listed projections are defined in **Projections to display maps into** below. Note that the coordinates will be stored in WGS84 regardless of the projection used to draw them.

    ![](img/ui-settings-mapprojectionslist.png)

-   **Projections to display maps into** This is where the different projections available to the map are defined. All projections will be shown in the `Projection Switcher` tool of the map.

    ![](img/ui-settings-mapprojection2.png)

    In order to enable a new projection it must be defined here using the **proj4** syntax, which can be found for many EPSG-listed projections at, for example, [epsg.io](https://epsg.io). Additionally, the default bounding box extent, maximum bounding box extent and allowed resolutions (if required) can be defined.

    Ensure that the coordinates inserted are in the correct units for the projection and are local to the projection. A list of resolutions is only relevant if the main map layer has a XYZ source that does not follow the common tiling pattern.

    Check that this configuration is valid by opening the map.

    ![](img/ui-settings-mapprojection3.png)

    !!! info "Important"

        If the configuration of a projection is incomplete or invalid, the map may fail to load.

        If a projection is defined which is not supported by the source of the map layer, the map application will reproject map images at the client side. This may cause unexpected behaviour, such as rotated or distorted labels.

-   **Optional Map Viewer Tools** The checkboxes in this section define the tools available to the user in the right toolbar of the main map. Elements that are not checked are not visible.

    Below **Add layers**, the sub-options **WMS service**, **WMTS service**, **WFS service**, **ArcGIS REST service**, **Files (KML, KMZ, GPX, GeoJSON, TopoJSON)** and **Cloud Optimized GeoTIFF (COG)** define the sources available in the **Add layers** panel. They can only be changed when **Add layers** is checked. When all the services are unchecked, the **Services** tab is hidden. When **Files** is unchecked, files can no longer be loaded from a URL or dropped on the map. When **Cloud Optimized GeoTIFF (COG)** is unchecked, COG files can no longer be loaded from a URL. When both are unchecked, the **Files** tab is hidden.

    ![](img/ui-settings-maptools-addlayers.png)

    These options only control the **Add layers** panel.

    ![](img/ui-settings-maptools-addlayers-panel.png)
    
    For WMS and WMTS links in records, they apply as follows:

    -   A link to a service without a layer name opens the service in the **Add layers** panel, so the user can pick a layer. If that service type is disabled, the map shows a warning, for example "Adding WMS services is disabled in this catalog", and the panel does not open. In ISO19139, this is an online resource with a service protocol and no name:

        ```xml
        <gmd:onLine>
          <gmd:CI_OnlineResource>
            <gmd:linkage>
              <gmd:URL>https://example.org/geoserver/wms</gmd:URL>
            </gmd:linkage>
            <gmd:protocol>
              <gco:CharacterString>OGC:WMS</gco:CharacterString>
            </gmd:protocol>
          </gmd:CI_OnlineResource>
        </gmd:onLine>
        ```

    -   A link that names a layer adds that layer straight to the map, even when its service type is disabled. In ISO19139, the layer name goes in `gmd:name`:

        ```xml
        <gmd:onLine>
          <gmd:CI_OnlineResource>
            <gmd:linkage>
              <gmd:URL>https://example.org/geoserver/wms</gmd:URL>
            </gmd:linkage>
            <gmd:protocol>
              <gco:CharacterString>OGC:WMS</gco:CharacterString>
            </gmd:protocol>
            <gmd:name>
              <gco:CharacterString>topp:states</gco:CharacterString>
            </gmd:name>
          </gmd:CI_OnlineResource>
        </gmd:onLine>
        ```

    WFS and ArcGIS REST links in records are not affected by these options.

-   **OGC Service to use as a graticule**: This is optional and allows the use of an external service to display the graticule on the map.

### Viewer Map Configuration {#user-interface-config-viewermap}

This section is for configuring the map shown when viewing a record.

-   **Path to the context file (XML)**: An optional path to an XML file defining base layers and other configuration options. See `web/src/main/webapp/WEB-INF/data/data/resources/map/config-viewer.xml` for an example.
-   **Extent, expressed in current projection**: Use this option to override the extent defined in the context file.

![](img/ui-settings-mapviewer.png)

-   **Layer objects in JSON**: Define additional layers to be shown on the map using JSON syntax. The supported types are:
    -   **wms**: generic WMS layer, required properties: `name, url`.
    -   **wmts**: generic WMTS layer, required properties: `name, url`.
    -   **tms**: generic TMS layer, required property: `url`.
    -   **osm**: OpenStreetMap default layer, no other property required.
    -   **bing_aerial**: Bing Aerial background, required property: `key` containing the license key.

![](img/ui-settings-mapviewerlayers.png)

All layers can also have some optional extra properties:

-   **title** The title/label of the layer.
-   **projectionList** Projection array to restrict this layer to certain projections on the map.

Examples of layers:


This WMS layer will be shown but only when the map is on `EPSG:4326`:

``` json
{"type":"wms","title":"OI.OrthoimageCoverage","name":"OI.OrthoimageCoverage",
"url":"http://www.ign.es/wms-inspire/pnoa-ma?request=GetCapabilities&service=WMS",
"projectionList":["EPSG:4326"]}
```

### Search Map Configuration

This section defines the configuration for the mini map shown on the search page. It uses the same options as in [Viewer Map Configuration](user-interface-configuration.md#user-interface-config-viewermap).

### Editor Map Configuration

This section defines the configuration for the map shown when editing a record. It uses the same options as in [Viewer Map Configuration](user-interface-configuration.md#user-interface-config-viewermap).

## Gazetteer

-   **Gazetteer**: If enabled a gazetteer will be shown in the top left of the main map.
-   **Application URL**: Set the application URL used for the gazetteer. In general this should be left as the default, but additional filtering can be applied using the syntax described at <https://www.geonames.org/export/geonames-search.html>, for example to restrict results to a particular country (`country=FR`).

![](img/ui-settings-gazzetteer.png)

## Record View

-   **Show Social bar**: If enabled, the social media bar is enabled in record view.
-   **Is default contact view enabled**: If enabled, shows the default contact view for records.
-   **Show Status watermark**: Define for which record statuses a watermark should be displayed in the background of the record view.
-   **Show Status top bar**: Define for which record statuses a status bar should be displayed at the top of the record view.
-   **Show Citation**: If enabled, shows the record citation. You can also define a condition (JSON) for when to show it.
-   **Sort keywords alphabetically**: If enabled, keywords are sorted alphabetically in the record view.
-   **Thesaurus keywords to highlight**: Choose thesaurus that you want keywords to be displayed as badges.
-   **Location thesaurus**: Choose thesaurus for location keywords.
-   **Internal thesaurus**: Choose thesaurus for internal keywords.
-   **Collection table config**: Define the configuration for the collection table (labels and columns).
-   **Distribution config**: Define the configuration for the distribution section (layout and sections).
-   **Related records facets config**: Define the configuration for facets of related records.
-   **Record View custom menu items**: Use this setting to control the order of the default record view actions and any static pages configured for the record view toolbar. By default, the record view toolbar uses the following menu keys:

    ``` json
    ["gn-recordview-favorite-menu",
     "gn-recordview-edit-menu",
     "gn-recordview-delete-menu",
     "gn-recordview-manage-menu",
     "gn-recordview-download-menu",
     "gn-recordview-display-menu"]
    ```

    If this list is empty, only those default entries are shown and static pages are not added automatically.

    Custom static pages can be inserted between these default entries. Static pages used there must be created for the `RECORD_VIEW_MENU` section and referenced by page identifier (for example `documentation`). The `gn-` prefix is reserved for built-in entries and should not be used for custom page identifiers. See [Static pages](static-pages.md).

    The `gn-recordview-manage-menu` entry contains record management actions and is only shown to users with editor privileges or above. The `gn-recordview-download-menu` entry contains download and export actions and is available whenever a record is displayed. The `gn-recordview-favorite-menu` entry adds or removes the record from the user favorites and is only shown when [Saved Selections](#favorites-saved-selections) are enabled.

## Editor Application

-   **Editor application**: If enabled the editor page, or contribute tab is available to users with the appropriate privileges. If not enabled the contribute tab is not shown in the top toolbar.
-   **Application URL**: This is the URL to the editor application and can generally be left as the default.
-   **Only my records**: If this checkbox is enabled then the "Only my records" checkbox in the editor dashboard will be checked by default.
-   **Display filters in dashboard**: If enabled, the currently selected facets will be shown above the search results in both the editor dashboard the batch editor page.
-   **Display file size in the file store**: If enabled, display the size of each uploaded file in the metadata editor's online resources file store panel.
-   **Fluid container for the Editor**: If enabled, the editor application will have a full width container. If disabled it will have a fixed width and centered container.
-   **New metadata page layout**: Choose from the options for the layout of the `add new metadata` page. The default is `Horizontal` but a vertical layout can be chosen, or a custom layout based on a supplied template.
-   **Editor page indent type**: Choose from the options for the indent style when editing a record. The default is for minimal indents, select `Colored indents` to use the style shown below:
-   **Workflow search record types**: Define which record types to include in the workflow search (e.g., 'n' for metadata, 'e' for entries).
-   **Facets configuration**: Define the configuration for facets in the editor board. See [Configuring faceted search](../../customizing-application/configuring-faceted-search.md). The configurations are defined using JSON following the [Elasticsearch Aggregations API](https://www.elastic.co/guide/en/elasticsearch/reference/current/search-aggregations-bucket.html).
-   **Record Editor custom menu items**: Use this setting to control the order of the default metadata editor toolbar actions and any static pages configured for the editor toolbar. It works the same way as the **Record View custom menu items** setting. By default, the editor toolbar uses the following menu keys:

    ``` json
    ["gn-editor-categories-menu",
     "gn-editor-group-menu",
     "gn-editor-tools-menu",
     "gn-editor-validate-menu",
     "gn-editor-cancel-menu",
     "gn-editor-close-menu",
     "gn-editor-save-menu",
     "gn-editor-view-menu"]
    ```

    If this list is empty, only those default entries are shown and static pages are not added automatically. Removing a key from the list hides the corresponding action.

    Custom static pages can be inserted between these default entries. Static pages used there must be created for the `RECORD_EDITOR_MENU` section and referenced by page identifier (for example `documentation`), or grouped in a submenu using an object (eg. `{"externalTools": {"icon": "fa-wrench", "items": ["validator", "portal"]}}`). Links can use `{uuid}` and `{id}` to refer to the record being edited. The `gn-` prefix is reserved for built-in entries and should not be used for custom page identifiers. See [Adding static pages](../../customizing-application/adding-static-pages.md).

    The `gn-editor-tools-menu` entry is only shown when versioning is enabled. The `gn-editor-view-menu` entry contains the editor views of the current schema.

## Workflow assist

- **List of workflow assist applications**: Configure external applications to assist in the workflow.

![](img/ui-settings-indent.png)

## Cookie Warning

-   **Cookie Warning**: If enabled, shows a cookie warning to users.
-   **Cookie warning more info link**: Define the URL for the "More info" link in the cookie warning.
-   **Cookie warning reject link**: Define the URL for the "Reject" link in the cookie warning.

## Admin console

-   **Admin console**: If enabled the admin pages are available to users with the appropriate privileges. If not enabled the admin tab is not shown in the top toolbar.
-   **Application URL**: Set the application URL for the admin console. In general this should be left as the default.
-   **Facets configuration**: Define the configuration for facets in the admin console. See [Configuring faceted search](../../customizing-application/configuring-faceted-search.md). The configurations are defined using JSON following the [Elasticsearch Aggregations API](https://www.elastic.co/guide/en/elasticsearch/reference/current/search-aggregations-bucket.html).

## Authentication

-   **Sign in application URL**: Set the application URL for the sign in page. In general this should be left as the default.
-   **Sign out application URL**: Set the application URL for the sign out. In general this should be left as the default.

## JSON Configuration

This section shows the JSON configuration for the currently applied User Interface settings. From here, the JSON can be saved to a file (by copying and pasting).

-   **Test client configuration**: Click this button to test the configuration in a new browser tab.
-   **Reset configuration**: Click this button to reset the configuration back to the default. Note that this will revert any changes you have made in the above page.

![](img/ui-settings-json.png)
