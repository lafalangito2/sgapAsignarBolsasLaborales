package es.juntadeandalucia.bolsa.service;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;

import es.juntadeandalucia.bolsa.discovery.InputFileDiscoverer;
import es.juntadeandalucia.bolsa.util.ExcelUtils;
import es.juntadeandalucia.bolsa.util.ProvinciaUtils;

public class ImportacionInicialService {

    private static final Pattern PREFERENCIA_PATTERN =
            Pattern.compile("\\s*(\\d+)\\s*\\.\\s*(.*?)\\s*\\(\\s*Vacante\\s*:\\s*([^)]+)\\)", Pattern.CASE_INSENSITIVE);

    private final Path baseDir;
    private final Connection con;
    private final InputFileDiscoverer discoverer = new InputFileDiscoverer();

    public ImportacionInicialService(Path baseDir, Connection con) {
        this.baseDir = baseDir;
        this.con = con;
    }

    public ImportSummary ejecutarImportacion() throws Exception {
        ImportSummary summary = new ImportSummary();

        System.out.println("[INFO] Buscando ficheros de entrada en: " + baseDir);

        Path plazasFile = discoverer.findPlazasFile(baseDir);
        Path presentadosFile = discoverer.findPresentadosFile(baseDir);
        Path parametrosFile = discoverer.findParametrosFile(baseDir);
        List<Path> tramoFiles = discoverer.findTramoFiles(baseDir);

        summary.setPlazasFileFound(plazasFile != null);
        summary.setPresentadosFileFound(presentadosFile != null);
        summary.setParametrosFileFound(parametrosFile != null);
        summary.setTramoFilesFound(tramoFiles.size());

        System.out.println("[INFO] Resultado búsqueda de ficheros:");
        System.out.println("       - plazas:      " + (plazasFile == null ? "NO ENCONTRADO" : plazasFile.getFileName()));
        System.out.println("       - presentados: " + (presentadosFile == null ? "NO ENCONTRADO" : presentadosFile.getFileName()));
        System.out.println("       - parametros:  " + (parametrosFile == null ? "NO ENCONTRADO" : parametrosFile.getFileName()));
        System.out.println("       - tramos:      " + tramoFiles.size());

        if (!tramoFiles.isEmpty()) {
            for (Path tramo : tramoFiles) {
                System.out.println("         * " + tramo.getFileName());
            }
        }

        if (plazasFile == null) {
            insertIncidencia(summary, "IMPORTACION", "plazas", null,
                    "No se ha encontrado plazas.xls o plazas.xlsx", "ERROR");
        } else {
            int insertadas = importarPlazas(plazasFile, summary);
            summary.setPlazasInsertadas(insertadas);
            int provinciasCalculadas = recalcularTotalPlazasProvincia();
            System.out.println("[OK] total_plazas_provincia recalculada. Provincias insertadas: " + provinciasCalculadas);
        }

        if (tramoFiles.isEmpty()) {
            insertIncidencia(summary, "IMPORTACION", "tramos", null,
                    "No se han encontrado archivos de tramo con patrón N_loquesea.xls[x]", "ERROR");
        } else {
            int totalTramosInsertados = 0;
            for (Path tramoFile : tramoFiles) {
                int insertadas = importarTramo(tramoFile, summary);
                totalTramosInsertados += insertadas;
            }
            summary.setTramosInsertados(totalTramosInsertados);
        }

        if (presentadosFile == null) {
            insertIncidencia(summary, "IMPORTACION", "presentados", null,
                    "No se ha encontrado presentados.xls o presentados.xlsx", "ERROR");
        } else {
            int insertadas = importarPresentados(presentadosFile, summary);
            summary.setPreferenciasInsertadas(insertadas);
        }

        if (parametrosFile == null) {
            insertIncidencia(summary, "IMPORTACION", "parametros", null,
                    "No se ha encontrado parametros.xls o parametros.xlsx", "ERROR");
        } else {
            importarParametros(parametrosFile, summary);
        }

        con.commit();
        return summary;
    }

    private int importarPlazas(Path file, ImportSummary summary) throws IOException, SQLException {
        int insertadas = 0;

        try (Workbook wb = ExcelUtils.openWorkbook(file)) {
            Sheet sheet = wb.getSheetAt(0);
            Map<String, Integer> header = ExcelUtils.readHeaderMap(sheet.getRow(0));

            Integer colCodigo = header.get("codigo");
            Integer colProvincia = header.get("provincia");
            Integer colPlazas = header.get("plazas");
            Integer colLocalidad = header.get("localidad");
            Integer colDestino = header.get("destino");
            Integer colOrganismo = firstPresent(header, "consejeria_organismo", "consejería_organismo");
            Integer colTipo = firstPresent(header, "tipo_puesto", "tipo");
            Integer colDuracion = firstPresent(header, "duracion", "duración");
            Integer colObservaciones = header.get("observaciones");
            Integer colDenominacion = header.get("denominacion");
            Integer colCuerpo = header.get("cuerpo");
            Integer colEspecialidad = header.get("especialidad");

            if (colCodigo == null || colProvincia == null || colPlazas == null) {
                insertIncidencia(summary, "PLAZAS", file.getFileName().toString(), null,
                        "Faltan columnas obligatorias: codigo, provincia, plazas", "ERROR");
                return 0;
            }

            String sql = """
                    INSERT INTO plaza(
                        codigo_plaza, provincia, numero_plazas, localidad, destino, organismo, tipo, duracion, observaciones, denominacion, cuerpo, especialidad
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """;

            try (PreparedStatement ps = con.prepareStatement(sql)) {
                for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                    Row row = sheet.getRow(i);
                    if (row == null) {
                        continue;
                    }

                    String codigo = ExcelUtils.getCellString(row, colCodigo);
                    String provinciaLiteral = ExcelUtils.getCellString(row, colProvincia);
                    String plazasStr = ExcelUtils.getCellString(row, colPlazas);

                    if (isBlank(codigo) && isBlank(provinciaLiteral) && isBlank(plazasStr)) {
                        continue;
                    }

                    if (isBlank(codigo) || isBlank(plazasStr)) {
                        insertIncidencia(summary, "PLAZAS", file.getFileName().toString(), "fila " + (i + 1),
                                "Fila incompleta en plazas", "WARN");
                        continue;
                    }

                    int numeroPlazas;
                    try {
                        numeroPlazas = parseInteger(plazasStr);
                    } catch (NumberFormatException e) {
                        insertIncidencia(summary, "PLAZAS", file.getFileName().toString(), "fila " + (i + 1),
                                "El valor de plazas no es numérico: " + plazasStr, "ERROR");
                        continue;
                    }

                    ps.setString(1, codigo);
                    ps.setString(2, ProvinciaUtils.toCodigo(provinciaLiteral));
                    ps.setInt(3, numeroPlazas);
                    ps.setString(4, ExcelUtils.getCellString(row, colLocalidad));
                    ps.setString(5, ExcelUtils.getCellString(row, colDestino));
                    ps.setString(6, ExcelUtils.getCellString(row, colOrganismo));
                    ps.setString(7, ExcelUtils.getCellString(row, colTipo));
                    ps.setString(8, ExcelUtils.getCellString(row, colDuracion));
                    ps.setString(9, ExcelUtils.getCellString(row, colObservaciones));
                    ps.setString(10, ExcelUtils.getCellString(row, colDenominacion));
                    ps.setString(11, ExcelUtils.getCellString(row, colCuerpo));
                    ps.setString(12, ExcelUtils.getCellString(row, colEspecialidad));
                    ps.executeUpdate();
                    insertadas++;
                }
            }
        }

        return insertadas;
    }

    private int importarTramo(Path file, ImportSummary summary) throws IOException, SQLException {
        int insertadas = 0;

        try (Workbook wb = ExcelUtils.openWorkbook(file)) {
            Sheet sheet = wb.getSheetAt(0);
            Map<String, Integer> header = ExcelUtils.readHeaderMap(sheet.getRow(0));

            Integer colOrden = header.get("orden");
            Integer colDni = firstPresent(header, "dni", "nif");
            Integer colNombre = header.get("nombre");
            Integer colEstado = header.get("estado");
            Integer colDiscapacitado = header.get("discapacitado");
            Integer colProvincias = header.get("provincias");

            if (colDni == null) {
                insertIncidencia(summary, "TRAMO", file.getFileName().toString(), null,
                        "Falta columna obligatoria DNI/NIF", "ERROR");
                return 0;
            }

            int numeroTramo = extractLeadingNumber(file.getFileName().toString());

            String sql = """
                    INSERT INTO tramo_registro(
                        archivo_origen, numero_tramo, orden_en_tramo, dni, nombre, estado, discapacitado, provincias
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """;

            try (PreparedStatement ps = con.prepareStatement(sql)) {
                int ordenSecuencial = 0;

                for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                    Row row = sheet.getRow(i);
                    if (row == null) {
                        continue;
                    }

                    String dni = ExcelUtils.getCellString(row, colDni);
                    String nombre = ExcelUtils.getCellString(row, colNombre);
                    String estado = ExcelUtils.getCellString(row, colEstado);
                    String discapacitado = ExcelUtils.getCellString(row, colDiscapacitado);
                    String provincias = ExcelUtils.getCellString(row, colProvincias);

                    if (isBlank(dni) && isBlank(estado) && isBlank(provincias) && isBlank(nombre)) {
                        continue;
                    }

                    if (isBlank(dni)) {
                        insertIncidencia(summary, "TRAMO", file.getFileName().toString(), "fila " + (i + 1),
                                "Fila sin DNI/NIF", "WARN");
                        continue;
                    }

                    ordenSecuencial++;

                    int orden = ordenSecuencial;
                    if (colOrden != null) {
                        String ordenStr = ExcelUtils.getCellString(row, colOrden);
                        if (!isBlank(ordenStr)) {
                            try {
                                orden = parseInteger(ordenStr);
                            } catch (NumberFormatException e) {
                                insertIncidencia(summary, "TRAMO", file.getFileName().toString(), "fila " + (i + 1),
                                        "Valor de orden no numérico: " + ordenStr + ". Se usa orden secuencial", "WARN");
                            }
                        }
                    }

                    ps.setString(1, file.getFileName().toString());
                    ps.setInt(2, numeroTramo);
                    ps.setInt(3, orden);
                    ps.setString(4, dni);
                    ps.setString(5, nombre);
                    ps.setString(6, estado);
                    ps.setString(7, discapacitado);
                    ps.setString(8, provincias);
                    ps.executeUpdate();
                    insertadas++;
                }
            }
        }

        return insertadas;
    }

    private int importarPresentados(Path file, ImportSummary summary) throws IOException, SQLException {
        int insertadas = 0;

        try (Workbook wb = ExcelUtils.openWorkbook(file)) {
            Sheet sheet = wb.getSheetAt(0);
            Map<String, Integer> header = ExcelUtils.readHeaderMap(sheet.getRow(0));

            Integer colNif = firstPresent(header, "nif", "dni");
            Integer colPlazasSolicitadas = header.get("plazas_solicitadas");
            Integer colTelefono = firstPresent(header, "telefono", "teléfono");
            Integer colEmail = firstPresent(header, "email", "mail");
            Integer colNombre = header.get("nombre");
            Integer colApellido1 = firstPresent(header, "apellido1", "primer_apellido");
            Integer colApellido2 = firstPresent(header, "apellido2", "segundo_apellido");

            if (colNif == null || colPlazasSolicitadas == null) {
                insertIncidencia(summary, "PRESENTADOS", file.getFileName().toString(), null,
                        "Faltan columnas obligatorias: NIF y plazas_solicitadas", "ERROR");
                return 0;
            }

            String sql = """
                    INSERT INTO preferencia_plaza(dni, prioridad, codigo_plaza, descripcion, telefono, email, nombre)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """;

            try (PreparedStatement ps = con.prepareStatement(sql)) {
                for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                    Row row = sheet.getRow(i);
                    if (row == null) {
                        continue;
                    }

                    String dni = ExcelUtils.getCellString(row, colNif);
                    String plazasSolicitadas = ExcelUtils.getCellString(row, colPlazasSolicitadas);
                    String telefono = ExcelUtils.getCellString(row, colTelefono);
                    String email = ExcelUtils.getCellString(row, colEmail);
                    String nombreCompleto = construirNombreCompleto(
                            ExcelUtils.getCellString(row, colNombre),
                            ExcelUtils.getCellString(row, colApellido1),
                            ExcelUtils.getCellString(row, colApellido2));

                    if (isBlank(dni) && isBlank(plazasSolicitadas)) {
                        continue;
                    }

                    if (isBlank(dni)) {
                        insertIncidencia(summary, "PRESENTADOS", file.getFileName().toString(), "fila " + (i + 1),
                                "Fila sin NIF/DNI", "WARN");
                        continue;
                    }

                    if (isBlank(plazasSolicitadas)) {
                        continue;
                    }

                    String[] bloques = plazasSolicitadas.split("\\s*\\|\\s*");

                    for (String bloque : bloques) {
                        Matcher m = PREFERENCIA_PATTERN.matcher(bloque);
                        if (!m.find()) {
                            insertIncidencia(summary, "PRESENTADOS", file.getFileName().toString(), "fila " + (i + 1),
                                    "No se pudo interpretar la preferencia: " + bloque, "WARN");
                            continue;
                        }

                        int prioridad;
                        try {
                            prioridad = Integer.parseInt(m.group(1).trim());
                        } catch (NumberFormatException e) {
                            insertIncidencia(summary, "PRESENTADOS", file.getFileName().toString(), "fila " + (i + 1),
                                    "Prioridad no numérica en: " + bloque, "WARN");
                            continue;
                        }

                        String descripcion = safeTrim(m.group(2));
                        String codigoPlaza = safeTrim(m.group(3));

                        if (isBlank(codigoPlaza)) {
                            insertIncidencia(summary, "PRESENTADOS", file.getFileName().toString(), "fila " + (i + 1),
                                    "Código de plaza vacío en: " + bloque, "WARN");
                            continue;
                        }

                        ps.setString(1, dni);
                        ps.setInt(2, prioridad);
                        ps.setString(3, codigoPlaza);
                        ps.setString(4, descripcion);
                        ps.setString(5, telefono);
                        ps.setString(6, email);
                        ps.setString(7, nombreCompleto);
                        ps.executeUpdate();
                        insertadas++;
                    }
                }
            }
        }

        return insertadas;
    }

    private void importarParametros(Path file, ImportSummary summary) throws IOException, SQLException {
        try (Workbook wb = ExcelUtils.openWorkbook(file)) {
            Sheet sheet = wb.getSheetAt(0);
            Map<String, Integer> header = ExcelUtils.readHeaderMap(sheet.getRow(0));
            Row row = sheet.getRow(1);

            if (row == null) {
                insertIncidencia(summary, "PARAM", file.getFileName().toString(), null,
                        "El Excel parametros no contiene fila de datos", "ERROR");
                return;
            }

            String sql = """
                    INSERT INTO param(cuerpo, especialidad, tipo_agrupacion, motivo_ingreso, procedencia, subtipo_personal)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """;

            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, ExcelUtils.getCellString(row, header.get("cuerpo")));
                ps.setString(2, ExcelUtils.getCellString(row, header.get("especialidad")));
                ps.setString(3, ExcelUtils.getCellString(row, header.get("tipo_agrupacion")));
                ps.setString(4, ExcelUtils.getCellString(row, header.get("motivo_ingreso")));
                ps.setString(5, ExcelUtils.getCellString(row, header.get("procedencia")));
                ps.setString(6, ExcelUtils.getCellString(row, header.get("subtipo_personal")));
                ps.executeUpdate();
            }
        }
    }

    private int recalcularTotalPlazasProvincia() throws SQLException {
        try (PreparedStatement deletePs = con.prepareStatement("DELETE FROM total_plazas_provincia")) {
            deletePs.executeUpdate();
        }

        String sql = """
                INSERT INTO total_plazas_provincia (provincia, total_plazas)
                SELECT provincia, SUM(numero_plazas)
                FROM plaza
                WHERE provincia IS NOT NULL AND TRIM(provincia) <> ''
                GROUP BY provincia
                ORDER BY provincia
                """;

        try (PreparedStatement ps = con.prepareStatement(sql)) {
            return ps.executeUpdate();
        }
    }

    private void insertIncidencia(ImportSummary summary, String tipo, String fichero, String referencia,
            String descripcion, String severidad) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("""
                INSERT INTO incidencia(tipo, fichero, referencia, descripcion, severidad)
                VALUES (?, ?, ?, ?, ?)
                """)) {
            ps.setString(1, tipo);
            ps.setString(2, fichero);
            ps.setString(3, referencia);
            ps.setString(4, descripcion);
            ps.setString(5, severidad);
            ps.executeUpdate();
        }

        summary.incrementIncidencias();
        if ("ERROR".equalsIgnoreCase(severidad)) {
            summary.setHayErroresBloqueantes(true);
        }
    }

    private String construirNombreCompleto(String nombre, String apellido1, String apellido2) {
        StringBuilder sb = new StringBuilder();

        appendParteNombre(sb, nombre);
        appendParteNombre(sb, apellido1);
        appendParteNombre(sb, apellido2);

        return sb.toString().trim();
    }

    private void appendParteNombre(StringBuilder sb, String valor) {
        String limpio = safeTrim(valor);
        if (limpio == null || limpio.isBlank()) {
            return;
        }
        if (sb.length() > 0) {
            sb.append(' ');
        }
        sb.append(limpio);
    }

    private Integer firstPresent(Map<String, Integer> header, String... keys) {
        for (String key : keys) {
            Integer idx = header.get(key);
            if (idx != null) {
                return idx;
            }
        }
        return null;
    }

    private int extractLeadingNumber(String fileName) {
        Matcher m = Pattern.compile("^(\\d+)_.*\\.(xls|xlsx)$", Pattern.CASE_INSENSITIVE).matcher(fileName);
        if (!m.matches()) {
            return 0;
        }
        return Integer.parseInt(m.group(1));
    }

    private int parseInteger(String value) {
        String normalized = value.trim().replace(".0", "").replace(",", ".");
        if (normalized.matches("\\d+\\.\\d+")) {
            return (int) Double.parseDouble(normalized);
        }
        return Integer.parseInt(normalized);
    }

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private String safeTrim(String s) {
        return s == null ? null : s.trim();
    }

    public static class ImportSummary {
        private boolean plazasFileFound;
        private boolean presentadosFileFound;
        private boolean parametrosFileFound;
        private int tramoFilesFound;
        private int plazasInsertadas;
        private int tramosInsertados;
        private int preferenciasInsertadas;
        private int incidenciasInsertadas;
        private boolean hayErroresBloqueantes;

        public boolean isPlazasFileFound() { return plazasFileFound; }
        public void setPlazasFileFound(boolean v) { this.plazasFileFound = v; }

        public boolean isPresentadosFileFound() { return presentadosFileFound; }
        public void setPresentadosFileFound(boolean v) { this.presentadosFileFound = v; }

        public boolean isParametrosFileFound() { return parametrosFileFound; }
        public void setParametrosFileFound(boolean v) { this.parametrosFileFound = v; }

        public int getTramoFilesFound() { return tramoFilesFound; }
        public void setTramoFilesFound(int v) { this.tramoFilesFound = v; }

        public int getPlazasInsertadas() { return plazasInsertadas; }
        public void setPlazasInsertadas(int v) { this.plazasInsertadas = v; }

        public int getTramosInsertados() { return tramosInsertados; }
        public void setTramosInsertados(int v) { this.tramosInsertados = v; }

        public int getPreferenciasInsertadas() { return preferenciasInsertadas; }
        public void setPreferenciasInsertadas(int v) { this.preferenciasInsertadas = v; }

        public int getIncidenciasInsertadas() { return incidenciasInsertadas; }
        public void incrementIncidencias() { this.incidenciasInsertadas++; }

        public boolean hayDatosImportados() {
            return plazasInsertadas > 0 || tramosInsertados > 0 || preferenciasInsertadas > 0;
        }

        public boolean hayErroresBloqueantes() { return hayErroresBloqueantes; }
        public void setHayErroresBloqueantes(boolean v) { this.hayErroresBloqueantes = v; }
    }
}