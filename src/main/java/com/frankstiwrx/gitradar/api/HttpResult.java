package com.frankstiwrx.gitradar.api;

import java.net.URI;
import java.net.http.HttpHeaders;

/** Resposta HTTP bem-sucedida (2xx, ou 304 resolvido a partir do cache). */
public record HttpResult(URI uri, int status, HttpHeaders headers, String body, boolean fromCache) {

    public String header(String name) {
        return headers.firstValue(name).orElse(null);
    }
}
