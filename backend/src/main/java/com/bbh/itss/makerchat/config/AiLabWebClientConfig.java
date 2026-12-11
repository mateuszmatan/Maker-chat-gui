package com.bbh.itss.makerchat.config;

import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import lombok.SneakyThrows;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.util.unit.DataSize;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import javax.net.ssl.TrustManagerFactory;
import java.io.InputStream;
import java.security.KeyStore;

@Configuration
public class AiLabWebClientConfig {

    @Bean(name = "aiLabWebClient")
    public WebClient aiLabWebClient() {
        final int size = (int) DataSize.ofMegabytes(16).toBytes();
        final ExchangeStrategies strategies = ExchangeStrategies.builder()
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(size))
                .build();
        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(buildTLS()))
                .exchangeStrategies(strategies)
                .build();
    }

    @SneakyThrows
    private HttpClient buildTLS() {
        KeyStore trustStore = KeyStore.getInstance("PKCS12");
        ClassPathResource classPathResource = new ClassPathResource("ai-lab.p12");
        try (InputStream fis = classPathResource.getInputStream()) {
            trustStore.load(fis, "makerchat".toCharArray());
        }
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(trustStore);
        SslContext sslContext = SslContextBuilder.forClient().trustManager(tmf).build();
        return HttpClient.create()
                .secure(sslSpec -> sslSpec.sslContext(sslContext));
    }
}
