package com.frankstiwrx.gitradar.api;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LinkHeaderTest {

    @Test
    void findsNext() {
        String h = "<https://api.github.com/x?page=2>; rel=\"next\", <https://api.github.com/x?page=9>; rel=\"last\"";
        assertEquals(Optional.of(URI.create("https://api.github.com/x?page=2")), LinkHeader.next(h));
        assertEquals(Optional.of(URI.create("https://api.github.com/x?page=9")), LinkHeader.rel(h, "last"));
    }

    @Test
    void lastPageHasNoNext() {
        String h = "<https://api.github.com/x?page=1>; rel=\"prev\", <https://api.github.com/x?page=1>; rel=\"first\"";
        assertEquals(Optional.empty(), LinkHeader.next(h));
    }

    @Test
    void nullBlankAndGarbage() {
        assertEquals(Optional.empty(), LinkHeader.next(null));
        assertEquals(Optional.empty(), LinkHeader.next(" "));
        assertEquals(Optional.empty(), LinkHeader.next("lixo"));
        assertEquals(Optional.empty(), LinkHeader.next("<http://bad host>; rel=\"next\""));
    }
}
