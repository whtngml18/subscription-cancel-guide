package com.whtngml.subscription_cancel_guide.service;

import java.net.URI;
import java.util.Locale;

public final class CatalogDomain {
    private CatalogDomain() {}

    public static String host(String input) {
        if (input == null || input.isBlank()) return null;
        try {
            String value = input.strip();
            URI uri = URI.create(value.contains("://") ? value : "https://" + value);
            if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) return null;
            if (uri.getUserInfo() != null || uri.getHost() == null) return null;
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            if (host.startsWith("www.")) host = host.substring(4);
            if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
            return host.contains(".") ? host : null;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}

