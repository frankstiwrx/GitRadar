package com.frankstiwrx.gitradar.api;

import java.net.URI;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Interpretação do cabeçalho Link usado na paginação. */
public final class LinkHeader {

    private static final Pattern PART = Pattern.compile("<([^>]*)>\\s*((?:;\\s*[^;,]+)*)");
    private static final Pattern REL = Pattern.compile("rel\\s*=\\s*\"?([^\";]+)\"?");

    private LinkHeader() {
    }

    /** URL da relação {@code rel="next"}, se houver e for um URI válido. */
    public static Optional<URI> next(String header) {
        return rel(header, "next");
    }

    public static Optional<URI> rel(String header, String wanted) {
        if (header == null || header.isBlank()) {
            return Optional.empty();
        }
        Matcher m = PART.matcher(header);
        while (m.find()) {
            Matcher r = REL.matcher(m.group(2));
            while (r.find()) {
                for (String rel : r.group(1).trim().split("\\s+")) {
                    if (rel.equalsIgnoreCase(wanted)) {
                        try {
                            return Optional.of(URI.create(m.group(1).trim()));
                        } catch (IllegalArgumentException e) {
                            return Optional.empty();
                        }
                    }
                }
            }
        }
        return Optional.empty();
    }
}
