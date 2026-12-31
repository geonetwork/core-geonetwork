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
package org.fao.geonet.kernel.security;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class RedirectUtilTest {

    @Test
    public void serverLocalPathsAreSafe() {
        assertTrue(RedirectUtil.isRelativeRedirect("/geonetwork"));
        assertTrue(RedirectUtil.isRelativeRedirect("/geonetwork/srv/eng/catalog.search"));
        assertTrue(RedirectUtil.isRelativeRedirect("/geonetwork/srv/eng/catalog.search#/home"));
        assertTrue(RedirectUtil.isRelativeRedirect("/geonetwork/srv/eng/catalog.search?a=b&c=d"));
    }

    @Test
    public void emptyOrNullIsNotSafe() {
        assertFalse(RedirectUtil.isRelativeRedirect(null));
        assertFalse(RedirectUtil.isRelativeRedirect(""));
    }

    @Test
    public void absoluteUrlsAreNotSafe() {
        assertFalse(RedirectUtil.isRelativeRedirect("http://evil.example.com"));
        assertFalse(RedirectUtil.isRelativeRedirect("https://evil.example.com/path"));
        assertFalse(RedirectUtil.isRelativeRedirect("javascript:alert(1)"));
    }

    @Test
    public void protocolRelativeUrlsAreNotSafe() {
        // No scheme, so URI.isAbsolute() returns false, but the browser still
        // resolves these to an external host.
        assertFalse(RedirectUtil.isRelativeRedirect("//evil.example.com"));
        assertFalse(RedirectUtil.isRelativeRedirect("//evil.example.com/path"));
        assertFalse(RedirectUtil.isRelativeRedirect("/\\evil.example.com"));
        assertFalse(RedirectUtil.isRelativeRedirect("\\\\evil.example.com"));
        assertFalse(RedirectUtil.isRelativeRedirect("\\/evil.example.com"));
    }

    @Test
    public void pathsNotAnchoredToHostAreNotSafe() {
        assertFalse(RedirectUtil.isRelativeRedirect("evil.example.com"));
        assertFalse(RedirectUtil.isRelativeRedirect("catalog.search"));
    }

    @Test
    public void sameSiteAbsoluteUrlsAreSafe() {
        // Relative server-local paths remain safe regardless of site settings.
        assertTrue(RedirectUtil.isSafeRedirect("/geonetwork/srv/eng/catalog.search",
            "www.example.org", "https", 443));

        // Absolute URLs to the same host/protocol/port are accepted.
        assertTrue(RedirectUtil.isSafeRedirect("https://www.example.org/geonetwork/srv/eng/catalog.search",
            "www.example.org", "https", 443));
        assertTrue(RedirectUtil.isSafeRedirect("https://www.example.org:8443/geonetwork",
            "www.example.org", "https", 8443));
        // Host comparison is case-insensitive.
        assertTrue(RedirectUtil.isSafeRedirect("https://WWW.EXAMPLE.ORG/geonetwork",
            "www.example.org", "https", 443));
    }

    @Test
    public void differentSiteAbsoluteUrlsAreNotSafe() {
        assertFalse(RedirectUtil.isSafeRedirect("https://evil.example.com/geonetwork",
            "www.example.org", "https", 443));
        // Same host but different protocol.
        assertFalse(RedirectUtil.isSafeRedirect("http://www.example.org/geonetwork",
            "www.example.org", "https", 443));
        // Same host but different port.
        assertFalse(RedirectUtil.isSafeRedirect("https://www.example.org:9999/geonetwork",
            "www.example.org", "https", 443));
        // Protocol-relative URLs are still rejected even with site settings.
        assertFalse(RedirectUtil.isSafeRedirect("//evil.example.com",
            "www.example.org", "https", 443));
    }

    @Test
    public void sameSiteCheckIsSafeWhenSiteSettingsAreIncomplete() {
        // Relative paths still pass, absolute URLs cannot be validated and are rejected.
        assertTrue(RedirectUtil.isSafeRedirect("/geonetwork", null, null, null));
        assertFalse(RedirectUtil.isSafeRedirect("https://www.example.org/geonetwork", null, null, null));
        assertFalse(RedirectUtil.isSafeRedirect("https://www.example.org/geonetwork",
            "www.example.org", "https", null));
    }

    private static final String SITE = "https://catalog.example.org";

    private static String toRelative(String url) {
        return RedirectUtil.toRelativeRedirect(url, "catalog.example.org", "https", 443, "/geonetwork");
    }

    @Test
    public void absoluteUrlsAreConvertedWithoutChangingEncoding() {
        String[] targets = {
            "/geonetwork", "/geonetwork/", "/geonetwork/srv/eng/admin.console?tab=settings",
            "/geonetwork/srv/api/records/uuid/attachments/r%C3%A9sum%C3%A9%20report.pdf"
                + "?download=true&name=a%2Fb%2520&empty="
        };
        for (String target : targets) {
            assertEquals(target, toRelative(SITE + target));
        }
        assertEquals("/geonetwork/srv/eng/catalog.search",
            toRelative("https://catalog.example.org:443/geonetwork/srv/eng/catalog.search"));
        assertEquals("/geonetwork/srv/eng/catalog.search", RedirectUtil.toRelativeRedirect(
            SITE + "/geonetwork/srv/eng/catalog.search", "Catalog.Example.org", "HTTPS", 443, "/geonetwork"));
    }

    @Test
    public void urlsFromAnotherOriginOrMalformedAreRejected() {
        String[] urls = {
            null, "", SITE, SITE + "?tab=settings", "/geonetwork/srv/eng/admin.console",
            "https://external.example.org/geonetwork", "http://catalog.example.org/geonetwork",
            "https://catalog.example.org:8443/geonetwork", "//catalog.example.org/geonetwork",
            "https://user@catalog.example.org/geonetwork", "https://catalog.example.org//external.example.org",
            SITE + "/geonetwork\\other", SITE + "/geonetwork/%zz", SITE + "/geonetwork bad",
            "https://[invalid/geonetwork", "https:/geonetwork",
            "ftp://catalog.example.org/geonetwork", "javascript:alert(1)"
        };
        for (String url : urls) {
            assertNull(url, toRelative(url));
        }
    }

    @Test
    public void pathsOutsideServletContextOrAmbiguousAreRejected() {
        String[] paths = {
            "/another-application", "/geonetwork-other", "/geonetwork-other/srv/eng/admin.console",
            "/geonetwork/../another-application", "/geonetwork/srv/../../another-application",
            "/geonetwork/./srv/eng/admin.console", "/geonetwork//srv/eng/admin.console",
            "/geonetwork/%2e%2e/another-application", "/geonetwork/%2E./another-application",
            "/geonetwork/%2fanother-application", "/geonetwork/%5c..%5canother-application",
            "/geonetwork;jsessionid=abc/srv/eng/admin.console", "/geonetwork/..;/another-application",
            "/geonetwork/%3b/another-application", "/geonetwork/%252e%252e/another-application"
        };
        for (String path : paths) {
            assertNull(path, toRelative(SITE + path));
        }
    }

    @Test
    public void rootContextIsSupported() {
        assertEquals("/srv/eng/admin.console?tab=settings", RedirectUtil.toRelativeRedirect(
            SITE + "/srv/eng/admin.console?tab=settings", "catalog.example.org", "https", 443, ""));
        assertEquals("/", RedirectUtil.toRelativeRedirect(SITE + "/", "catalog.example.org", "https", 443, ""));
        assertNull(RedirectUtil.toRelativeRedirect(
            SITE + "/srv/../admin.console", "catalog.example.org", "https", 443, ""));
        assertNull(RedirectUtil.toRelativeRedirect(
            SITE + "/geonetwork", "catalog.example.org", "https", 443, null));
    }
    @Test
    public void sendSafeRedirectFollowsSafeTarget() throws IOException {
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        when(request.getContextPath()).thenReturn("/geonetwork");

        RedirectUtil.sendSafeRedirect(request, response, "/geonetwork/srv/eng/catalog.search");

        verify(response).sendRedirect("/geonetwork/srv/eng/catalog.search");
    }

    @Test
    public void sendSafeRedirectFallsBackToContextHomeForUnsafeTarget() throws IOException {
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        when(request.getContextPath()).thenReturn("/geonetwork");

        RedirectUtil.sendSafeRedirect(request, response, "//evil.example.com");

        verify(response).sendRedirect("/geonetwork");
    }

    @Test
    public void sendSafeRedirectFallsBackToContextHomeForNullTarget() throws IOException {
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        when(request.getContextPath()).thenReturn("/geonetwork");

        RedirectUtil.sendSafeRedirect(request, response, null);

        verify(response).sendRedirect("/geonetwork");
    }

    @Test
    public void sendSafeRedirectFallsBackToRootContextHome() throws IOException {
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        when(request.getContextPath()).thenReturn("");

        RedirectUtil.sendSafeRedirect(request, response, null);

        verify(response).sendRedirect("/");
    }
}
