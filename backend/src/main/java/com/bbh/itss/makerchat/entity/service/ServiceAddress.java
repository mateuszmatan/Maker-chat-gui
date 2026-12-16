package com.bbh.itss.makerchat.entity.service;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Optional;
import java.util.Set;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.web.util.UriComponentsBuilder;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ServiceAddress {
    private static final Set<String> SCHEMES = Set.of("http", "https");

    public static String withPort(String address, int port) {
        return UriComponentsBuilder.fromUriString(address.trim()).port(port).build().toUriString();
    }

    public static String origin(String address, int port) {
        return UriComponentsBuilder.fromUriString(address.trim()).port(port).replacePath(null).replaceQuery(null)
                .fragment(null).build().toUriString();
    }

    public static String health(String endpointAddress, String healthAddress, int port) {
        String health = healthAddress.trim();
        if (isPath(health)) {
            return origin(endpointAddress, port) + health;
        }
        return portOf(health).isPresent() ? health : withPort(health, port);
    }

    public static boolean isPath(String address) {
        return address.startsWith("/") && !address.startsWith("//");
    }

    public static Optional<String> problem(String address) {
        URI uri;
        try {
            uri = new URI(address.trim());
        } catch (URISyntaxException malformed) {
            return Optional.of("is not a valid address");
        }
        if (uri.getScheme() == null || !SCHEMES.contains(uri.getScheme().toLowerCase())) {
            return Optional.of("must start with http:// or https://");
        }
        if (uri.getHost() == null) {
            return Optional.of("must name a host");
        }
        if (uri.getUserInfo() != null) {
            return Optional.of("must not contain a user name or password");
        }
        if (uri.getFragment() != null) {
            return Optional.of("must not contain a fragment");
        }
        return Optional.empty();
    }

    public static Optional<Integer> portOf(String address) {
        try {
            int port = new URI(address.trim()).getPort();
            return port < 0 ? Optional.empty() : Optional.of(port);
        } catch (URISyntaxException malformed) {
            return Optional.empty();
        }
    }
}
