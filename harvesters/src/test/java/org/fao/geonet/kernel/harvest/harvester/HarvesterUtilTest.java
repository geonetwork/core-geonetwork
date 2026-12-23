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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import jeeves.server.context.ServiceContext;
import org.fao.geonet.domain.MetadataValidation;
import org.fao.geonet.domain.MetadataValidationId;
import org.fao.geonet.domain.MetadataValidationStatus;
import org.fao.geonet.domain.Pair;
import org.fao.geonet.kernel.HarvestValidationEnum;
import org.fao.geonet.kernel.datamanager.IMetadataValidator;
import org.jdom.Element;
import org.junit.Before;
import org.junit.Test;

/**
 * Tests {@link HarvesterUtil#validateOrRejectMetadata} (accept / reject decision per validation mode and
 * counters) and {@link HarvesterUtil#storeValidationStatus}.
 */
public class HarvesterUtilTest {

    private static final MetadataValidation XSD_ERROR = row("xsd", MetadataValidationStatus.INVALID);
    private static final MetadataValidation XSD_OK = row("xsd", MetadataValidationStatus.VALID);
    private static final MetadataValidation SCHEMATRON_ERROR = row("schematron-rules-iso", MetadataValidationStatus.INVALID);

    private ServiceContext context;
    private IMetadataValidator validator;
    private AbstractParams params;
    private HarvestResult result;
    private final Element md = new Element("MD_Metadata");

    @Before
    public void setUp() {
        context = mock(ServiceContext.class);
        validator = mock(IMetadataValidator.class);
        when(context.getBean(IMetadataValidator.class)).thenReturn(validator);
        when(context.getLanguage()).thenReturn("eng");
        params = mock(AbstractParams.class);
        when(params.getOwnerIdGroup()).thenReturn("2");
        result = new HarvestResult();
    }

    @Test
    public void noValidation() {
        mode(HarvestValidationEnum.NOVALIDATION, false);

        assertTrue(validate().isEmpty());
        verifyNoInteractions(validator);
    }

    @Test
    public void xsdModeWithoutSavingRunsTheXsdCheckOnly() throws Exception {
        mode(HarvestValidationEnum.XSDVALIDATION, false);

        assertTrue(validate().isEmpty());
        verify(validator).validate(eq("iso19139"), any(Element.class));
        verify(validator, never()).validateExternalMetadataStatus(any(), any(), any(), any());
    }

    @Test
    public void xsdModeWithoutSavingRejectsXsdErrors() throws Exception {
        mode(HarvestValidationEnum.XSDVALIDATION, false);
        doThrow(new IllegalStateException("XSD error")).when(validator).validate(eq("iso19139"), any(Element.class));

        assertNull(validate());
        assertEquals(1, result.doesNotValidate);
    }

    @Test
    public void xsdModeRejectsXsdErrors() {
        mode(HarvestValidationEnum.XSDVALIDATION, true);
        givenStatus(false, XSD_ERROR);

        assertNull(validate());
        assertEquals(1, result.doesNotValidate);
        assertEquals(0, result.invalidMetadata);
    }

    @Test
    public void xsdModeAcceptsSchematronErrors() {
        mode(HarvestValidationEnum.XSDVALIDATION, true);
        List<MetadataValidation> rows = givenStatus(false, XSD_OK, SCHEMATRON_ERROR);

        assertSame(rows, validate());
        assertEquals(0, result.doesNotValidate);
        // Counted once the status is stored
        assertEquals(0, result.invalidMetadata);
    }

    @Test
    public void schematronModeRejectsInvalidRecords() {
        mode(HarvestValidationEnum.SCHEMATRONVALIDATION, false);
        givenStatus(false, XSD_OK, SCHEMATRON_ERROR);

        assertNull(validate());
        assertEquals(1, result.doesNotValidate);
    }

    @Test
    public void schematronModeWithoutSavingReturnsNoRows() {
        mode(HarvestValidationEnum.SCHEMATRONVALIDATION, false);
        givenStatus(true, XSD_OK);

        assertTrue(validate().isEmpty());
        assertEquals(0, result.doesNotValidate);
    }

    @Test
    public void validRecordIsAcceptedAndNotCounted() {
        mode(HarvestValidationEnum.SCHEMATRONVALIDATION, true);
        List<MetadataValidation> rows = givenStatus(true, XSD_OK);

        assertSame(rows, validate());
        assertEquals(0, result.doesNotValidate);
        assertEquals(0, result.invalidMetadata);
    }

    @Test
    public void acceptAllWithSavingKeepsInvalidRecords() {
        mode(HarvestValidationEnum.NOVALIDATION, true);
        List<MetadataValidation> rows = givenStatus(false, XSD_ERROR, SCHEMATRON_ERROR);

        assertSame(rows, validate());
        assertEquals(0, result.doesNotValidate);
        assertEquals(0, result.invalidMetadata);
    }

    @Test
    public void validatorFailureRejectsOnlyInRejectingModes() {
        when(validator.validateExternalMetadataStatus(any(), any(), any(), any())).thenThrow(new IllegalStateException("boom"));

        mode(HarvestValidationEnum.NOVALIDATION, true);
        assertTrue(validate().isEmpty());

        mode(HarvestValidationEnum.SCHEMATRONVALIDATION, true);
        assertNull(validate());
        assertEquals(1, result.doesNotValidate);
        assertEquals(0, result.invalidMetadata);
    }

    @Test
    public void storesRowsForTheRecordAndClearsAnOutdatedStatus() {
        List<MetadataValidation> rows = Arrays.asList(XSD_OK);

        HarvesterUtil.storeValidationStatus(context, 42, rows, result);
        HarvesterUtil.storeValidationStatus(context, 43, Collections.emptyList(), result);
        HarvesterUtil.storeValidationStatus(context, 44, null, result);

        verify(validator).saveValidationStatus(42, rows);
        verify(validator).saveValidationStatus(43, Collections.emptyList());
        verify(validator, never()).saveValidationStatus(eq(44), any());
        assertEquals(0, result.invalidMetadata);
    }

    @Test
    public void storedInvalidStatusIsCounted() {
        HarvesterUtil.storeValidationStatus(context, 42, Arrays.asList(XSD_OK, SCHEMATRON_ERROR), result);

        assertEquals(1, result.invalidMetadata);
    }

    @Test
    public void storeFailureDoesNotBreakTheHarvestNorCountTheRecord() {
        doThrow(new IllegalStateException("boom")).when(validator).saveValidationStatus(anyInt(), anyList());

        HarvesterUtil.storeValidationStatus(context, 42, Arrays.asList(XSD_ERROR), result);

        assertEquals(0, result.invalidMetadata);
    }

    private void mode(HarvestValidationEnum mode, boolean saveStatus) {
        when(params.getValidate()).thenReturn(mode);
        when(params.isSaveValidationStatus()).thenReturn(saveStatus);
    }

    private List<MetadataValidation> validate() {
        return HarvesterUtil.validateOrRejectMetadata(context, md, "iso19139", params, result);
    }

    private List<MetadataValidation> givenStatus(boolean valid, MetadataValidation... rows) {
        List<MetadataValidation> list = Arrays.asList(rows);
        when(validator.validateExternalMetadataStatus("iso19139", md, "eng", 2)).thenReturn(Pair.read(list, valid));
        return list;
    }

    private static MetadataValidation row(String type, MetadataValidationStatus status) {
        return new MetadataValidation().setId(new MetadataValidationId(-1, type)).setStatus(status).setRequired(true);
    }
}
