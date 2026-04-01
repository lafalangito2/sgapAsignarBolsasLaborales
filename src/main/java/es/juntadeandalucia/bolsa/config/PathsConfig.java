package es.juntadeandalucia.bolsa.config;

import java.nio.file.Path;
import java.nio.file.Paths;

public class PathsConfig {
    private final Path inputDir = Paths.get("input");
    private final Path outputDir = Paths.get("output");
    private final Path dbDir = Paths.get("db");
    private final Path logsDir = Paths.get("logs");
    private final Path sqliteFile = dbDir.resolve("asignacion.sqlite");

    public Path getInputDir() {
        return inputDir;
    }

    public Path getOutputDir() {
        return outputDir;
    }

    public Path getDbDir() {
        return dbDir;
    }

    public Path getLogsDir() {
        return logsDir;
    }

    public Path getSqliteFile() {
        return sqliteFile;
    }
}
