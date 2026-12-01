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
package org.sonatype.central.publisher.plugin;

import org.sonatype.central.publisher.client.httpclient.HttpProxy;

import org.eclipse.aether.DefaultRepositorySystemSession;
import org.eclipse.aether.repository.Proxy;
import org.eclipse.aether.util.repository.AuthenticationBuilder;
import org.eclipse.aether.util.repository.DefaultProxySelector;
import org.junit.Test;

import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.nullValue;
import static org.hamcrest.MatcherAssert.assertThat;

public class PublishMojoProxyTest
{
  private static final String CENTRAL_URL = "https://central.sonatype.com";

  @Test
  public void getProxy_withoutSession() {
    assertThat(PublishMojo.getProxy(null, "central", CENTRAL_URL), nullValue());
  }

  @Test
  public void getProxy_noProxyConfigured() {
    assertThat(PublishMojo.getProxy(new DefaultRepositorySystemSession(), "central", CENTRAL_URL), nullValue());
  }

  @Test
  public void getProxy_withAuthentication() {
    DefaultProxySelector proxySelector = new DefaultProxySelector();
    proxySelector.add(new Proxy("https", "proxy.example.com", 3128,
        new AuthenticationBuilder().addUsername("proxyUser").addPassword("proxyPass").build()), null);
    DefaultRepositorySystemSession session = new DefaultRepositorySystemSession();
    session.setProxySelector(proxySelector);

    HttpProxy proxy = PublishMojo.getProxy(session, "central", CENTRAL_URL);

    assertThat(proxy.getHost(), is("proxy.example.com"));
    assertThat(proxy.getPort(), is(3128));
    assertThat(proxy.getUsername(), is("proxyUser"));
    assertThat(proxy.getPassword(), is("proxyPass"));
  }

  @Test
  public void getProxy_withoutAuthentication() {
    DefaultProxySelector proxySelector = new DefaultProxySelector();
    proxySelector.add(new Proxy("https", "proxy.example.com", 3128, null), null);
    DefaultRepositorySystemSession session = new DefaultRepositorySystemSession();
    session.setProxySelector(proxySelector);

    HttpProxy proxy = PublishMojo.getProxy(session, "central", CENTRAL_URL);

    assertThat(proxy.getHost(), is("proxy.example.com"));
    assertThat(proxy.getUsername(), nullValue());
  }

  @Test
  public void getProxy_httpProxyUsedForHttpsUrl() {
    DefaultProxySelector proxySelector = new DefaultProxySelector();
    proxySelector.add(new Proxy("http", "proxy.example.com", 8080, null), null);
    DefaultRepositorySystemSession session = new DefaultRepositorySystemSession();
    session.setProxySelector(proxySelector);

    HttpProxy proxy = PublishMojo.getProxy(session, "central", CENTRAL_URL);

    assertThat(proxy.getHost(), is("proxy.example.com"));
    assertThat(proxy.getPort(), is(8080));
  }

  @Test
  public void getProxy_nonProxyHost() {
    DefaultProxySelector proxySelector = new DefaultProxySelector();
    proxySelector.add(new Proxy("https", "proxy.example.com", 3128, null), "*.sonatype.com");
    DefaultRepositorySystemSession session = new DefaultRepositorySystemSession();
    session.setProxySelector(proxySelector);

    assertThat(PublishMojo.getProxy(session, "central", CENTRAL_URL), nullValue());
  }
}
