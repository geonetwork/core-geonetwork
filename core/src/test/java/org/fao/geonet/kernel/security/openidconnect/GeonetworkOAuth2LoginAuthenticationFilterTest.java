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
package org.fao.geonet.kernel.security.openidconnect;

import org.fao.geonet.kernel.setting.SettingManager;
import org.fao.geonet.kernel.setting.Settings;
import org.fao.geonet.web.GeoNetworkHttpSessionRequestCache;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.InOrder;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.savedrequest.DefaultSavedRequest;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.test.util.ReflectionTestUtils;

import javax.servlet.FilterChain;
import javax.servlet.http.HttpServletResponse;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class GeonetworkOAuth2LoginAuthenticationFilterTest {

    private GeonetworkOAuth2LoginAuthenticationFilter filter;
    private GeoNetworkHttpSessionRequestCache requestCache;
    private ClientRegistrationRepository registrations;
    private SettingManager settingManager;
    private OAuth2AuthenticationToken authentication;

    @Before
    public void setUp() {
        SecurityContextHolder.clearContext();
        registrations = mock(ClientRegistrationRepository.class);
        settingManager = mock(SettingManager.class);
        when(settingManager.getValue(Settings.SYSTEM_SERVER_HOST)).thenReturn("catalog.example.org");
        when(settingManager.getValue(Settings.SYSTEM_SERVER_PROTOCOL)).thenReturn("https");
        when(settingManager.getServerPort()).thenReturn(443);

        requestCache = new GeoNetworkHttpSessionRequestCache();
        requestCache.setAllowedUrlsPatterns(new HashSet<>(Arrays.asList(
            "/[a-zA-Z0-9_\\-]+/[a-z]{2,3}/catalog.*",
            "/[a-zA-Z0-9_\\-]+/[a-z]{2,3}/admin.console(\\?.*)?",
            "/[a-zA-Z0-9_\\-]+/api/.*")));
        filter = new GeonetworkOAuth2LoginAuthenticationFilter(registrations,
            mock(OAuth2AuthorizedClientService.class));
        filter.requestCache = requestCache;
        filter.settingManager = settingManager;
        filter.oAuth2SecurityProviderUtil = mock(OAuth2SecurityProviderUtil.class);
        authentication = new OAuth2AuthenticationToken(mock(OidcUser.class), Collections.emptyList(),
            GeonetworkClientRegistrationProvider.CLIENT_REGISTRATION_NAME);
    }

    @After
    public void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    public void protectedAdminRequestIsSavedAndRestoredWithQuery() throws Exception {
        assertRoundTrip("/geonetwork", "/srv/eng/admin.console", "tab=settings&value=a%2Bb");
    }

    @Test
    public void protectedAttachmentIsSavedAndRestoredWithoutDoubleEncoding() throws Exception {
        assertRoundTrip("/geonetwork",
            "/srv/api/records/uuid/attachments/r%C3%A9sum%C3%A9%20%2B%25.pdf",
            "download=true&name=a%2Fb%2520");
    }

    @Test
    public void rootContextRestoresProtectedRequest() throws Exception {
        assertRoundTrip("", "/srv/eng/admin.console", null);
    }

    private void assertRoundTrip(String context, String path, String query) throws Exception {
        MockHttpServletRequest original = originalRequest(context, path, query);
        original.addHeader("X-Original-Header", "before-login");
        MockHttpServletResponse loginResponse = new MockHttpServletResponse();
        ClientRegistration registration = mock(ClientRegistration.class);
        when(registration.getRegistrationId()).thenReturn(GeonetworkClientRegistrationProvider.CLIENT_REGISTRATION_NAME);
        when(registrations.findByRegistrationId(GeonetworkClientRegistrationProvider.CLIENT_REGISTRATION_NAME))
            .thenReturn(registration);
        GeonetworkOidcPreAuthActionsLoginFilter preAuth = new GeonetworkOidcPreAuthActionsLoginFilter();
        ReflectionTestUtils.setField(preAuth, "clientRegistrationRepository", registrations);
        ReflectionTestUtils.setField(preAuth, "requestCache", requestCache);
        FilterChain chain = mock(FilterChain.class);

        preAuth.doFilter(original, loginResponse, chain);

        assertEquals(context + "/oauth2/authorization/geonetwork-oidc", loginResponse.getRedirectedUrl());
        verify(chain, never()).doFilter(original, loginResponse);
        SavedRequest saved = requestCache.getRequest(original, loginResponse);
        assertTrue(saved instanceof DefaultSavedRequest);
        String target = context + path + (query == null ? "" : "?" + query);
        assertEquals("https://catalog.example.org" + target, saved.getRedirectUrl());

        MockHttpServletRequest callback = callback(context);
        callback.setSession(original.getSession());
        callback.addHeader("X-Original-Header", "after-login");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.successfulAuthentication(callback, response, chain, authentication);

        assertEquals(target, response.getRedirectedUrl());
        assertNull(requestCache.getRequest(callback, response));
        assertEquals("after-login", callback.getHeader("X-Original-Header"));
        assertEquals(authentication, SecurityContextHolder.getContext().getAuthentication());
        verify(filter.oAuth2SecurityProviderUtil).getUserDetails(authentication, true);
    }

    @Test
    public void publicProxyOriginIsValidatedInsteadOfInternalCallbackOrigin() throws Exception {
        when(settingManager.getServerPort()).thenReturn(8443);
        MockHttpServletRequest original = originalRequest("/geonetwork", "/srv/eng/admin.console", "tab=settings");
        original.setServerPort(8443);
        MockHttpServletResponse response = new MockHttpServletResponse();
        requestCache.saveRequest(original, response);
        MockHttpServletRequest callback = callback("/geonetwork");
        callback.setSession(original.getSession());
        callback.setScheme("http");
        callback.setServerName("internal.example.org");
        callback.setServerPort(8080);

        filter.successfulAuthentication(callback, response, mock(FilterChain.class), authentication);

        assertEquals("/geonetwork/srv/eng/admin.console?tab=settings", response.getRedirectedUrl());
        assertNull(requestCache.getRequest(callback, response));
    }

    @Test
    public void unforwardedInternalSavedOriginFallsBackToHome() throws Exception {
        MockHttpServletRequest original = originalRequest("/geonetwork", "/srv/eng/admin.console", null);
        original.setScheme("http");
        original.setServerName("internal.example.org");
        original.setServerPort(8080);
        MockHttpServletResponse response = new MockHttpServletResponse();
        requestCache.saveRequest(original, response);
        MockHttpServletRequest callback = callback("/geonetwork");
        callback.setSession(original.getSession());

        filter.successfulAuthentication(callback, response, mock(FilterChain.class), authentication);

        assertEquals("/geonetwork", response.getRedirectedUrl());
        assertNull(requestCache.getRequest(callback, response));
    }

    @Test
    public void unsafeSavedRequestsAreRemovedBeforeFallingBackToHome() throws Exception {
        String[] urls = {
            "https://external.example.org/geonetwork/srv/eng/admin.console",
            "http://catalog.example.org/geonetwork/srv/eng/admin.console",
            "https://catalog.example.org:8443/geonetwork/srv/eng/admin.console",
            "//catalog.example.org/geonetwork/srv/eng/admin.console",
            "https://catalog.example.org//external.example.org",
            "https://user@catalog.example.org/geonetwork/srv/eng/admin.console",
            "https://catalog.example.org/geonetwork\\other",
            "https://catalog.example.org/geonetwork/%zz",
            "ftp://catalog.example.org/geonetwork/srv/eng/admin.console",
            "https://catalog.example.org/another-application",
            "https://catalog.example.org/geonetwork-other",
            "https://catalog.example.org/geonetwork/%2e%2e%2fanother-application",
            "https://catalog.example.org/geonetwork/..;jsessionid=abc/another-application",
            null
        };
        for (String url : urls) {
            RequestCache cache = mock(RequestCache.class);
            SavedRequest saved = mock(SavedRequest.class);
            MockHttpServletRequest callback = callback("/geonetwork");
            HttpServletResponse response = mock(HttpServletResponse.class);
            when(cache.getRequest(callback, response)).thenReturn(saved);
            when(saved.getRedirectUrl()).thenReturn(url);
            filter.requestCache = cache;

            filter.successfulAuthentication(callback, response, mock(FilterChain.class), authentication);

            InOrder order = inOrder(cache, response);
            order.verify(cache).getRequest(callback, response);
            order.verify(cache).removeRequest(callback, response);
            order.verify(response).sendRedirect("/geonetwork");
        }
    }

    @Test
    public void missingSavedRequestIgnoresObsoleteQueryFallback() throws Exception {
        MockHttpServletRequest callback = callback("/geonetwork");
        callback.setQueryString("redirectUrl=/geonetwork/srv/eng/admin.console");
        callback.setParameter("redirectUrl", "/geonetwork/srv/eng/admin.console");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.successfulAuthentication(callback, response, mock(FilterChain.class), authentication);

        assertEquals("/geonetwork", response.getRedirectedUrl());
    }

    @Test
    public void missingSavedRequestInRootContextRedirectsHome() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.successfulAuthentication(callback(""), response, mock(FilterChain.class), authentication);

        assertEquals("/", response.getRedirectedUrl());
    }

    @Test
    public void unavailableRequestCacheRedirectsHome() throws Exception {
        filter.requestCache = null;
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.successfulAuthentication(callback("/geonetwork"), response, mock(FilterChain.class), authentication);

        assertEquals("/geonetwork", response.getRedirectedUrl());
    }

    private MockHttpServletRequest originalRequest(String context, String path, String query) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", context + path);
        request.setContextPath(context);
        request.setServletPath(path);
        request.setScheme("https");
        request.setServerName("catalog.example.org");
        request.setServerPort(443);
        request.setQueryString(query);
        return request;
    }

    private MockHttpServletRequest callback(String context) {
        return originalRequest(context, "/login/oauth2/code/geonetwork-oidc", null);
    }
}
