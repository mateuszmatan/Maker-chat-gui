package com.bbh.itss.makerchat.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;
import org.springframework.web.reactive.config.WebFluxConfigurer;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.util.retry.Retry;

import java.time.Duration;

@Slf4j
@Configuration
public class WebClientConfig implements WebFluxConfigurer {

    @Value("${serviceApi.retry.maxRetries}")
    private int maxRetries;

    @Value("${serviceApi.retry.delayMS}")
    private long delayMs;

    @Bean(name = "webClient")
    public WebClient webClient() {
        final int size = (int) DataSize.ofMegabytes(16).toBytes();
        final ExchangeStrategies strategies = ExchangeStrategies.builder()
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(size))
                .build();
        return WebClient.builder()
                .exchangeStrategies(strategies)
                .build();
    }

    @Bean(name = "webClientWithRetry")
    public WebClient webClientWithRetry() {
        final int size = (int) DataSize.ofMegabytes(16).toBytes();
        final ExchangeStrategies strategies = ExchangeStrategies.builder()
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(size))
                .build();

        return WebClient.builder()
                .exchangeStrategies(strategies)
                .filter((request, next) -> next.exchange(request)
                        .retryWhen(
                                Retry.fixedDelay(maxRetries, Duration.ofMillis(delayMs))
                                        .doBeforeRetry(signal -> log.warn(
                                                "Retrying request {} {} (attempt {}) due to {}",
                                                request.method(),
                                                request.url(),
                                                signal.totalRetries() + 1,
                                                signal.failure().getMessage()
                                        ))
                        )
                )
                .build();
    }
}
