/*
 * Copyright (c) 2022-present Sonatype, Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.sonatype.central.publisher.client.httpclient;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.sonatype.central.publisher.client.httpclient.auth.AuthProvider;
import org.sonatype.central.publisher.client.httpclient.auth.UserTokenAuthProvider;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.sonatype.central.publisher.client.PublisherConstants.DEFAULT_ORGANIZATION_ID;
import static org.sonatype.central.publisher.client.httpclient.RequestType.GET;

/**
 * Uses a local {@link HttpServer} as a fake HTTP proxy for an unresolvable target host.
 */
public class PublisherHttpClientTest
{
  private static final String TARGET_URL = "http://central.invalid/api/v1/publisher/test";

  private final AuthProvider authProvider =
      new UserTokenAuthProvider(DEFAULT_ORGANIZATION_ID, "testUsername", "testNamecode", "testPassCode");

  private final List<String> requestedUris = new CopyOnWriteArrayList<>();

  private final List<String> proxyAuthorizations = new CopyOnWriteArrayList<>();

  private String requiredProxyAuthorization;

  private HttpServer proxyServer;

  @Before
  public void setup() throws IOException {
    proxyServer = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
    proxyServer.createContext("/", this::handle);
    proxyServer.start();
  }

  @After
  public void cleanup() {
    proxyServer.stop(0);
  }

  @Test
  public void sendRequest_usesExplicitProxy() throws IOException {
    String response = PublisherHttpClient.sendRequest(authProvider, TARGET_URL, Collections.emptyMap(), null, GET,
        new HttpProxy("localhost", proxyPort(), null, null));

    assertThat(response, is("proxied"));
    assertThat(requestedUris, is(Collections.singletonList(TARGET_URL)));
  }

  @Test
  public void sendRequest_authenticatesAgainstProxy() throws IOException {
    requiredProxyAuthorization =
        "Basic " + Base64.getEncoder().encodeToString("proxyUser:proxyPass".getBytes(StandardCharsets.UTF_8));

    String response = PublisherHttpClient.sendRequest(authProvider, TARGET_URL, Collections.emptyMap(), null, GET,
        new HttpProxy("localhost", proxyPort(), "proxyUser", "proxyPass"));

    assertThat(response, is("proxied"));
    assertThat(proxyAuthorizations.contains(requiredProxyAuthorization), is(true));
  }

  @Test
  public void sendRequest_usesJavaSystemProperties() throws IOException {
    String previousHost = System.getProperty("http.proxyHost");
    String previousPort = System.getProperty("http.proxyPort");
    System.setProperty("http.proxyHost", "localhost");
    System.setProperty("http.proxyPort", String.valueOf(proxyPort()));
    try {
      String response =
          PublisherHttpClient.sendRequest(authProvider, TARGET_URL, Collections.emptyMap(), null, GET, null);

      assertThat(response, is("proxied"));
      assertThat(requestedUris, is(Collections.singletonList(TARGET_URL)));
    }
    finally {
      restoreProperty("http.proxyHost", previousHost);
      restoreProperty("http.proxyPort", previousPort);
    }
  }

  private int proxyPort() {
    return proxyServer.getAddress().getPort();
  }

  private void handle(final HttpExchange exchange) throws IOException {
    String proxyAuthorization = exchange.getRequestHeaders().getFirst("Proxy-Authorization");
    if (proxyAuthorization != null) {
      proxyAuthorizations.add(proxyAuthorization);
    }
    if (requiredProxyAuthorization != null && !requiredProxyAuthorization.equals(proxyAuthorization)) {
      exchange.getResponseHeaders().add("Proxy-Authenticate", "Basic realm=\"proxy\"");
      exchange.sendResponseHeaders(407, -1);
      exchange.close();
      return;
    }
    requestedUris.add(exchange.getRequestURI().toString());
    byte[] body = "proxied".getBytes(StandardCharsets.UTF_8);
    exchange.sendResponseHeaders(200, body.length);
    try (OutputStream out = exchange.getResponseBody()) {
      out.write(body);
    }
  }

  private static void restoreProperty(final String key, final String value) {
    if (value == null) {
      System.clearProperty(key);
    }
    else {
      System.setProperty(key, value);
    }
  }
}
