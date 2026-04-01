package es.juntadeandalucia.bolsa.util;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class ProvinciaUtils {

    private static final Map<String, String> MAP = new HashMap<>();

    static {
        MAP.put("almeria", "AL");
        MAP.put("cordoba", "CO");
        MAP.put("sevilla", "SE");
        MAP.put("cadiz", "CA");
        MAP.put("malaga", "MA");
        MAP.put("jaen", "JA");
        MAP.put("granada", "GR");
               MAP.put("huelva", "HU");
    }

    private ProvinciaUtils() {
    }

    public static String toCodigo(String literal) {
        if (literal == null || literal.isBlank()) {
            return null;
        }

        String norm = Normalizer.normalize(literal.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);

        return MAP.getOrDefault(norm, literal.trim());
    }
}