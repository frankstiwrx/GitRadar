package com.frankstiwrx.gitradar.app;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/** Identificação do aplicativo (nome e versão), lida de recursos filtrados pelo Maven. */
public final class AppInfo {

    private static final String RESOURCE = "/config/app.properties";
    private static final String UNKNOWN = "desconhecida";

    private static final Properties PROPS = load();

    private AppInfo() {
    }

    public static String name() {
        return PROPS.getProperty("app.name", "GitRadar");
    }

    public static String version() {
        String v = PROPS.getProperty("app.version", UNKNOWN);
        return v.startsWith("${") ? UNKNOWN : v;
    }

    public static String display() {
        return name() + " v" + version();
    }

    private static Properties load() {
        Properties p = new Properties();
        try (InputStream in = AppInfo.class.getResourceAsStream(RESOURCE)) {
            if (in != null) {
                p.load(in);
            }
        } catch (IOException e) {
            // Mantém valores padrão; a versão será exibida como desconhecida.
        }
        return p;
    }
}
