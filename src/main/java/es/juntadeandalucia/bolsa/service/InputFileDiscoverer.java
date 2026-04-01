package es.juntadeandalucia.bolsa.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public class InputFileDiscoverer {

    private static final Pattern TRAMO_PATTERN = Pattern.compile("^(\\d+)_.*\\.(xls|xlsx)$", Pattern.CASE_INSENSITIVE);

    public Path findPlazasFile(Path baseDir) throws IOException {
        return findExactExcel(baseDir, "plazas");
    }

    public Path findPresentadosFile(Path baseDir) throws IOException {
        Path solicitudes = findExactExcel(baseDir, "solicitudes");
        if (solicitudes != null) {
            return solicitudes;
        }
        return findExactExcel(baseDir, "presentados");
    }

    public Path findParametrosFile(Path baseDir) throws IOException {
        return findExactExcel(baseDir, "parametros");
    }

    public Path findNombramientoHtml(Path baseDir) throws IOException {
        try (Stream<Path> stream = Files.list(baseDir)) {
            return stream.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().equalsIgnoreCase("nombramiento.html"))
                    .findFirst()
                    .orElse(null);
        }
    }

    public List<Path> findTramoFiles(Path baseDir) throws IOException {
        List<Path> result = new ArrayList<>();

        try (Stream<Path> stream = Files.list(baseDir)) {
            stream.filter(Files::isRegularFile)
                  .filter(this::isExcelFile)
                  .forEach(path -> {
                      String fileName = path.getFileName().toString();
                      Matcher m = TRAMO_PATTERN.matcher(fileName);
                      if (m.matches()) {
                          result.add(path);
                      }
                  });
        }

        result.sort(Comparator
                .comparingInt(this::extractLeadingNumber)
                .thenComparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)));

        return result;
    }

    private Path findExactExcel(Path baseDir, String baseName) throws IOException {
        try (Stream<Path> stream = Files.list(baseDir)) {
            return stream.filter(Files::isRegularFile)
                    .filter(this::isExcelFile)
                    .filter(p -> {
                        String name = p.getFileName().toString().toLowerCase(Locale.ROOT);
                        return name.equals(baseName + ".xls") || name.equals(baseName + ".xlsx");
                    })
                    .findFirst()
                    .orElse(null);
        }
    }

    private boolean isExcelFile(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".xls") || name.endsWith(".xlsx");
    }

    private int extractLeadingNumber(Path path) {
        String fileName = path.getFileName().toString();
        Matcher m = TRAMO_PATTERN.matcher(fileName);
        if (m.matches()) {
            return Integer.parseInt(m.group(1));
        }
        return Integer.MAX_VALUE;
    }
}