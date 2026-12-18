package com.frankstiwrx.gitradar.i18n;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Integridade dos três pacotes de mensagens: mesmas chaves, mesmos parâmetros e sem texto em português nos demais idiomas. */
class MessageBundlesTest {

    static Properties load(String name) throws IOException {
        Properties p = new Properties();
        try (InputStream in = MessageBundlesTest.class.getResourceAsStream("/i18n/messages_" + name + ".properties")) {
            assertNotNull(in, "pacote ausente: " + name);
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return p;
    }

    @Test
    void allThreeBundlesHaveExactlyTheSameKeys() throws IOException {
        Set<String> pt = load("pt_BR").stringPropertyNames();
        Set<String> en = load("en").stringPropertyNames();
        Set<String> es = load("es").stringPropertyNames();
        assertFalse(pt.isEmpty());
        Set<String> missingEn = new TreeSet<>(pt); missingEn.removeAll(en);
        Set<String> missingEs = new TreeSet<>(pt); missingEs.removeAll(es);
        Set<String> extraEn = new TreeSet<>(en); extraEn.removeAll(pt);
        Set<String> extraEs = new TreeSet<>(es); extraEs.removeAll(pt);
        assertTrue(missingEn.isEmpty(), "faltam em en: " + missingEn);
        assertTrue(missingEs.isEmpty(), "faltam em es: " + missingEs);
        assertTrue(extraEn.isEmpty(), "sobram em en: " + extraEn);
        assertTrue(extraEs.isEmpty(), "sobram em es: " + extraEs);
    }

    @Test
    void noValueIsBlank() throws IOException {
        for (String n : List.of("pt_BR", "en", "es")) {
            Properties p = load(n);
            for (String k : p.stringPropertyNames()) {
                assertFalse(p.getProperty(k).strip().isEmpty(), n + ": valor vazio em " + k);
            }
        }
    }

    @Test
    void placeholdersMatchAcrossLanguages() throws IOException {
        Properties pt = load("pt_BR");
        for (String n : List.of("en", "es")) {
            Properties p = load(n);
            for (String k : pt.stringPropertyNames()) {
                assertEquals(placeholders(pt.getProperty(k)), placeholders(p.getProperty(k)), n + ": parâmetros diferentes em " + k);
            }
        }
    }

    @Test
    void surroundingWhitespaceIsPreserved() throws IOException {
        Properties pt = load("pt_BR");
        for (String n : List.of("en", "es")) {
            Properties p = load(n);
            for (String k : pt.stringPropertyNames()) {
                String a = pt.getProperty(k), b = p.getProperty(k);
                assertEquals(a.startsWith(" "), b.startsWith(" "), n + ": espaço inicial em " + k);
                assertEquals(a.endsWith(" "), b.endsWith(" "), n + ": espaço final em " + k);
                assertEquals(a.endsWith("\n"), b.endsWith("\n"), n + ": quebra final em " + k);
            }
        }
    }

    /** Frases longas que são idênticas em português e espanhol por serem a mesma frase nos dois idiomas (ou terem termos técnicos). */
    static final Set<String> SPANISH_COGNATES = Set.of("activity_controller.querying", "config_loader.invalid_timeout",
            "monitor_view.profile_detail", "reports.snapshots_note", "settings_view.profile_row", "activity_view.vs_previous");

    @Test
    void englishAndSpanishAreActuallyTranslated() throws IOException {
        Properties pt = load("pt_BR");
        for (String n : List.of("en", "es")) {
            Properties p = load(n);
            int same = 0, longTexts = 0;
            List<String> sameLong = new ArrayList<>();
            for (String k : pt.stringPropertyNames()) {
                String a = pt.getProperty(k).strip();
                if (a.equals(p.getProperty(k).strip())) {
                    same++;
                    if (a.length() > 30 && !(n.equals("es") && SPANISH_COGNATES.contains(k))) sameLong.add(k);
                }
                if (a.length() > 30) longTexts++;
            }
            assertTrue(longTexts > 0);
            assertTrue(sameLong.isEmpty(), n + ": frases longas iguais ao português: " + sameLong);
            assertTrue(same < pt.size() * (n.equals("es") ? 0.25 : 0.15), n + ": textos demais idênticos ao português: " + same + "/" + pt.size());
        }
    }

    @Test
    void englishAndSpanishHaveNoPortugueseDiacriticsInEnglish() throws IOException {
        Properties en = load("en");
        Pattern pt = Pattern.compile("[ãõçáàâéêíóôú]");
        List<String> bad = new ArrayList<>();
        for (String k : en.stringPropertyNames()) {
            if (pt.matcher(en.getProperty(k)).find()) bad.add(k);
        }
        assertTrue(bad.isEmpty(), "acentos portugueses no pacote em inglês: " + bad);
    }

    @Test
    void everyKeyUsedInSourceCodeExists() throws IOException {
        Properties pt = load("pt_BR");
        Pattern p = Pattern.compile("I18n\\.(?:t|in|has)\\((?:[A-Za-z_.]+,\\s*)?\"([a-z0-9_]+\\.[a-z0-9_.]+)\"");
        List<String> missing = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path f : files.filter(x -> x.toString().endsWith(".java")).toList()) {
                Matcher m = p.matcher(Files.readString(f, StandardCharsets.UTF_8));
                while (m.find()) {
                    if (m.group(1).endsWith(".")) continue; // prefixo de chave dinâmica (ex.: reports.f.<campo>)
                    if (!pt.containsKey(m.group(1))) missing.add(f.getFileName() + ":" + m.group(1));
                }
            }
        }
        assertTrue(missing.isEmpty(), "chaves usadas sem tradução: " + missing);
    }

    static List<String> placeholders(String v) {
        List<String> r = new ArrayList<>();
        Matcher m = Pattern.compile("\\{\\d+}").matcher(v);
        while (m.find()) r.add(m.group());
        Collections.sort(r);
        return r;
    }
}
