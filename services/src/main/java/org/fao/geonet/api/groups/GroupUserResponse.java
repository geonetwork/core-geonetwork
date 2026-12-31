/*
 * Copyright (C) 2001-2025 Food and Agriculture Organization of the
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

package org.fao.geonet.api.groups;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import org.fao.geonet.domain.Profile;
import org.fao.geonet.domain.User;

/**
 * A user and their highest assigned profile in the requested group.
 */
public class GroupUserResponse {
    private final User user;

    @JsonProperty("groupHighestProfile")
    private final Profile groupHighestProfile;

    public GroupUserResponse(User user, Profile groupProfile) {
        this.user = user;
        this.groupHighestProfile = groupProfile;
    }

    /**
     * Keep the existing user properties at the top level of the response.
     */
    @JsonUnwrapped
    public User getUser() {
        return user;
    }
}
