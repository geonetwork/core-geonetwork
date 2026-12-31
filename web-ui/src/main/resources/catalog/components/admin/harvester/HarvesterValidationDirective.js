/*
 * Copyright (C) 2001-2016 Food and Agriculture Organization of the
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

(function () {
  goog.provide("gn_harvestervalidation_directive");

  var module = angular.module("gn_harvestervalidation_directive", []);

  /**
   * Validation option of a harvester, and with data-gn-harvester-validation-save,
   * the checkbox to save the validation status of harvested records.
   */
  module.directive("gnHarvesterValidation", [
    "$http",
    function ($http) {
      return {
        restrict: "A",
        replace: true,
        transclude: true,
        scope: {
          element: "=gnHarvesterValidation",
          saveStatus: "=?gnHarvesterValidationSave"
        },
        templateUrl:
          "../../catalog/components/admin/harvester/partials/" +
          "harvestervalidation.html",
        link: function (scope, element, attrs) {
          scope.hasSaveStatus = angular.isDefined(attrs.gnHarvesterValidationSave);
          $http
            .get("admin.harvester.info?type=validation&_content_type=json")
            .then(function (response) {
              scope.validation = response.data[0];
            });
        }
      };
    }
  ]);
})();
