package com.lsb.listProjectBackend.service.spider;

import com.jayway.jsonpath.JsonPath;
import com.lsb.listProjectBackend.domain.common.HostCredentialTO;
import com.lsb.listProjectBackend.domain.spider.ChallengeRequiredException;
import com.lsb.listProjectBackend.entity.dynamic.common.KeyValue;
import com.lsb.listProjectBackend.repository.dynamic.common.ReplaceValueMapRepository;
import com.lsb.listProjectBackend.service.common.CookieListService;
import com.lsb.listProjectBackend.service.common.HeadersService;
import com.lsb.listProjectBackend.utils.Global;
import org.jsoup.Connection;
import org.jsoup.HttpStatusException;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ChallengeDetectionTest {
    private static final String URL = "https://www.example.test/page";

    private final SpiderExecutionService execution = spy(new SpiderExecutionService(mock(CookieListService.class),
            new ExtractionRuleServiceImpl(), mock(HeadersService.class),
            new ReplaceValueMapLoader(mock(ReplaceValueMapRepository.class))));
    private final Connection connection = mock(Connection.class);
    private final Connection.Response response = mock(Connection.Response.class);

    @Test
    void appliesHostCredentialAfterSpiderSettings() throws Exception {
        stubResponse(200, Map.of());
        when(response.parse()).thenReturn(Jsoup.parse("<p>ok</p>"));
        var credential = new HostCredentialTO("www.example.test", List.of(new KeyValue("User-Agent", "browser-ua")),
                List.of(new KeyValue("auth_token", "token")), null);

        execute(Map.of("www.example.test", credential));

        var order = inOrder(connection);
        order.verify(connection).headers(Map.of("User-Agent", "browser-ua"));
        order.verify(connection).cookies(Map.of("auth_token", "token"));
        order.verify(connection).execute();
    }

    @Test
    void credentialListSkipsBlankKeysAndLaterValueWins() throws Exception {
        stubResponse(200, Map.of());
        when(response.parse()).thenReturn(Jsoup.parse("<p>ok</p>"));
        var headers = new ArrayList<KeyValue>();
        headers.add(new KeyValue("User-Agent", "old"));
        headers.add(new KeyValue(" ", "ignored"));
        headers.add(null);
        headers.add(new KeyValue("User-Agent", "new"));

        execute(Map.of("www.example.test", new HostCredentialTO("www.example.test", headers, null, null)));

        verify(connection).headers(Map.of("User-Agent", "new"));
        verify(connection).cookies(Map.of());
    }

    @Test
    void ignoresCredentialsOfOtherHosts() throws Exception {
        stubResponse(200, Map.of());
        when(response.parse()).thenReturn(Jsoup.parse("<p>ok</p>"));

        execute(Map.of("other.test", new HostCredentialTO("other.test", List.of(new KeyValue("User-Agent", "x")), List.of(), null)));

        verify(connection, never()).headers(any());
        verify(connection, never()).cookies(any());
    }

    @Test
    void cfMitigatedHeaderRaisesChallengeWithHost() throws Exception {
        stubResponse(403, Map.of("cf-mitigated", "challenge"));

        var error = assertThrows(ChallengeRequiredException.class, () -> execute(Map.of()));

        assertEquals("www.example.test", error.getHost());
        assertEquals(URL, error.getUrl());
        assertEquals("CHALLENGE_REQUIRED:www.example.test", error.toNotification().dedupKey());
    }

    @Test
    void serverHeaderWithChallengeMarkersRaisesChallenge() throws Exception {
        stubResponse(503, Map.of("Server", "cloudflare"));
        when(response.body()).thenReturn("<title>Just a moment...</title>");

        assertThrows(ChallengeRequiredException.class, () -> execute(Map.of()));
    }

    @Test
    void ordinaryForbiddenStillRaisesHttpStatusException() throws Exception {
        stubResponse(403, Map.of("Server", "nginx"));

        var error = assertThrows(HttpStatusException.class, () -> execute(Map.of()));

        assertEquals(403, error.getStatusCode());
    }

    @Test
    void serverHeaderWithoutChallengeMarkersIsNotAChallenge() throws Exception {
        stubResponse(403, Map.of("Server", "cloudflare"));
        when(response.body()).thenReturn("<title>Access denied</title>");

        assertFalse(execution.isChallengePage(response));
    }

    private void execute(Map<String, HostCredentialTO> credentials) throws Exception {
        doReturn(connection).when(execution).getConnection(URL);
        execution.executeRequest(URL, Global.ExtractionRuleMode.SELECT, List.of(), null, null,
                JsonPath.parse("{}"), null, List.of(), Map.of(), credentials);
    }

    private void stubResponse(int status, Map<String, String> headers) throws Exception {
        var request = mock(Connection.Request.class);
        when(connection.request()).thenReturn(request);
        when(request.cookies()).thenReturn(Map.of());
        when(request.headers()).thenReturn(Map.of());
        when(connection.execute()).thenReturn(response);
        when(response.statusCode()).thenReturn(status);
        when(response.url()).thenReturn(URI.create(URL).toURL());
        headers.forEach((name, value) -> when(response.header(name)).thenReturn(value));
    }
}
