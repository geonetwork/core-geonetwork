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

package org.fao.geonet.kernel;

import java.util.List;

import org.fao.geonet.domain.MetadataValidation;
import org.fao.geonet.domain.MetadataValidationStatus;

public enum HarvestValidationEnum {

    /**
     * All records are accepted. They are validated only when the harvester saves the validation status.
     */
    NOVALIDATION,

    /**
     * Records with XSD errors are rejected.
     */
    XSDVALIDATION,

    /**
     * Records failing XSD or a required schematron are rejected.
     */
    SCHEMATRONVALIDATION;

    public static HarvestValidationEnum lookup(final String name) {
        if ("true".equals(name)) {
            return HarvestValidationEnum.XSDVALIDATION;
        }
        if ("false".equals(name)) {
            return HarvestValidationEnum.NOVALIDATION;
        }
        if (HarvestValidationEnum.NOVALIDATION.name().equals(name)) {
            return HarvestValidationEnum.NOVALIDATION;
        }
        if (HarvestValidationEnum.XSDVALIDATION.name().equals(name)) {
            return HarvestValidationEnum.XSDVALIDATION;
        }
        if (HarvestValidationEnum.SCHEMATRONVALIDATION.name().equals(name)) {
            return HarvestValidationEnum.SCHEMATRONVALIDATION;
        }
        return HarvestValidationEnum.NOVALIDATION;
    }

    /**
     * Whether a record with this validation status is rejected before it is stored.
     *
     * @param validations the validation rows of the record (see HarvesterUtil.validateOrRejectMetadata)
     * @param valid       whether the record is valid overall (no required validation failed)
     */
    public boolean rejects(List<MetadataValidation> validations, boolean valid) {
        switch (this) {
            case XSDVALIDATION:
                return validations.stream().anyMatch(v -> "xsd".equals(v.getId().getValidationType())
                    && v.getStatus() == MetadataValidationStatus.INVALID);
            case SCHEMATRONVALIDATION:
                return !valid;
            default:
                return false;
        }
    }
}
