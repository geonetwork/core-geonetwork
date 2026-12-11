# Configuring validation levels {#configure-validation}

Each standard defines validation levels. By default, ISO19139 proposes validation using:

-   ISO rules
-   INSPIRE rules (TG v1.3)
-   GeoNetwork rules (only related to multilingual records)
-   URL checker

All levels will be applied by default during validation and the admin interface allows customization if a rule:

-   is required to be valid (will be reported in green/red depending on the status)
-   is for information only (will be reported in blue)
-   is ignored.

![](img/validation-level.png)

Also conditions can be set to only apply rules to specific records. The condition can be defined on:

-   XPath
-   Group
-   User profile
-   Keyword

For example, [geocat.ch](https://www.geocat.ch/) defines for the GM03 ISO19139 profile rules depending on groups (ie. partners) and the type of dataset eg. a basic geodata.

![](img/validation-level-example.png)

## Validation performance {#validation-performance}

Validation runs the XSD and every applicable schematron on the whole record. It is run when a record is saved or validated in the editor, when records are validated in batch, when records are imported with validation, and by harvesters using a validation option (see [Validation of harvested records](../../user-guide/harvesting/index.md#validation-of-harvested-records)). For a single record in the editor the cost is small; for thousands of records it adds up.

-   Each schematron is a separate XSL transformation of the record. The more rule sets apply, the longer validation takes. On a test machine, validating a small ISO 19139 record with the XSD and all the default rule sets took about 60 to 90 ms, with the URL checker results already in memory (see below).
-   A rule set set to *Only Report errors, does not affect validity of metadata* is still run: it costs the same time as a required one. Only *Ignore this group, the schematron will not run even if criteria match* stops it from running.
-   Larger records, and records with many repeated elements, take longer.

### URL checker {#validation-url-check}

The URL checker rule set (`schematron-rules-url-check`) is much slower than the other rule sets, because it checks every link of the record (`gmd:linkage/gmd:URL` starting with `http`) over the network while the record is being validated:

-   For each link, the catalogue sends an HTTP `HEAD` request, followed by a `GET` request when the server answers 400, 404, 405 or 500. Up to 5 redirects are followed.
-   Each request can take up to 10 seconds to connect and 10 seconds to read before it fails, so a slow or unreachable server costs up to 20 seconds per link.
-   Links are checked one after the other, in the request that validates the record.
-   The result of each URL is kept in memory for 25 hours, so the first validation of a link pays the full cost; validating the same link again within that time is fast. The memory is emptied when the catalogue restarts.

When many records are validated, for example a batch validation or an import of many records with validation, the URL checker can make the validation many times slower: work that takes seconds without it can take many minutes, or hours for large catalogues with many links. The time spent depends on the number of distinct links and on how fast the linked servers answer, not on the catalogue.

Harvesters do not run the URL checker when they validate records (see [Validation of harvested records](../../user-guide/harvesting/index.md#validation-of-harvested-records)). To check the links of harvested records, or of all the records without slowing down validation, use the link analysis instead (`Admin console` --> `Statistics and status` --> `Link analysis`).

### Disabling the URL checker {#validation-disable-url-check}

By default the URL checker applies to all records and is required to be valid. To change this, go to `Admin console` --> `Metadata & templates` --> `Validation`, select the standard (e.g. `iso19139`) and the `schematron-rules-url-check` schematron, and then:

-   **Disable it everywhere**: set the requirement of its group of criteria to *Ignore this group, the schematron will not run even if criteria match*. Links are no longer checked when validating records, in the editor or elsewhere.
-   **Disable it for some records only**: replace the criteria *This criteria always passes* by a *Group* criteria listing the groups whose records must be checked. The URL checker then only runs on records owned by those groups.

Repeat for each standard that has a URL checker (e.g. `iso19115-3.2018`). The change applies to the next validation; the validation status already stored for records is not updated until they are validated again.
