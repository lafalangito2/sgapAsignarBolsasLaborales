package es.juntadeandalucia.bolsa.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;

public class PdfOficiosService {

    private static final String RESULTADO_ASIGNADO = "'ASIGNADO', 'ASIGNADO - INDULTADO'";

    private final Connection con;

    public PdfOficiosService(Connection con) {
        this.con = con;
    }

    public int generarOficios(Path baseDir) throws Exception {
        Path plantilla = baseDir.resolve("OFICIO.odt");
        if (!Files.exists(plantilla)) {
            throw new IOException("No existe OFICIO.odt en " + baseDir);
        }

        Path outDir = baseDir.resolve("oficios");
        Files.createDirectories(outDir);

        List<String> organismos = cargarOrganismosConAsignados();
        int generados = 0;

        for (String organismo : organismos) {
            List<FilaOficio> filasOriginales = cargarFilasOrganismo(organismo);
            List<FilaOficio> filas = generarFilasPrueba(filasOriginales, 250);

            if (filas.isEmpty()) {
                continue;
            }

            FilaOficio cabecera = filas.get(0);

            Map<String, String> vars = new LinkedHashMap<>();
            vars.put("cuerpo", firstNonBlank(cabecera.cuerpo, ""));
            vars.put("especialidad", firstNonBlank(cabecera.especialidad, ""));
            vars.put("codigo", firstNonBlank(cabecera.codigo, ""));
            vars.put("numero_plazas", String.valueOf(filas.size()));
            vars.put("localidad", firstNonBlank(cabecera.provincia, ""));
            vars.put("destino", firstNonBlank(cabecera.destino, ""));
            vars.put("nombre", firstNonBlank(cabecera.nombre, ""));
            vars.put("seleccion", firstNonBlank(cabecera.nombre, ""));
            vars.put("tipo", "");

            String contentXml = readZipEntry(plantilla, "content.xml");
            contentXml = reemplazarTabla(contentXml, filas);
            contentXml = aplicarVariables(contentXml, vars);

            Path tempOdt = outDir.resolve(normalizarNombreArchivo(organismo) + ".odt");
            Path pdfPath = outDir.resolve(normalizarNombreArchivo(organismo) + ".pdf");

            crearOdtDesdePlantilla(plantilla, tempOdt, contentXml);
            convertirOdtAPdf(tempOdt, outDir);

            Path convertido = outDir.resolve(tempOdt.getFileName().toString().replaceFirst("(?i)\\.odt$", ".pdf"));
            if (!convertido.equals(pdfPath) && Files.exists(convertido)) {
                Files.move(convertido, pdfPath, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }

            Files.deleteIfExists(tempOdt);
            generados++;
        }

        return generados;
    }

    private List<FilaOficio> generarFilasPrueba(List<FilaOficio> filasOriginales, int total) {
        List<FilaOficio> resultado = new ArrayList<>();

        FilaOficio base;
        if (filasOriginales != null && !filasOriginales.isEmpty()) {
            base = filasOriginales.get(0);
        } else {
            base = new FilaOficio();
            base.dni = "11111111A";
            base.codigo = "COD-PRUEBA";
            base.provincia = "SE";
            base.destino = "DESTINO DE PRUEBA";
            base.nombre = "NOMBRE APELLIDOS DE PRUEBA";
            base.cuerpo = "CUERPO DE PRUEBA";
            base.especialidad = "ESPECIALIDAD DE PRUEBA";
        }

        for (int i = 1; i <= total; i++) {
            FilaOficio fila = new FilaOficio();
            fila.dni = base.dni;
            fila.codigo = base.codigo + "-" + i;
            fila.provincia = base.provincia;
            fila.destino = base.destino;
            fila.nombre = base.nombre + " " + i;
            fila.cuerpo = base.cuerpo;
            fila.especialidad = base.especialidad;
            resultado.add(fila);
        }

        return resultado;
    }

    private List<String> cargarOrganismosConAsignados() throws Exception {
        String sql =
                "SELECT DISTINCT TRIM(COALESCE(p.organismo, '')) AS organismo " +
                "FROM asignaciones a " +
                "JOIN plaza p ON TRIM(p.codigo_plaza) = TRIM(a.codigo_plaza) " +
                "WHERE a.resultado_final IN (" + RESULTADO_ASIGNADO + ") " +
                "AND TRIM(COALESCE(p.organismo, '')) <> '' " +
                "ORDER BY TRIM(COALESCE(p.organismo, ''))";

        List<String> organismos = new ArrayList<>();
        try (PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                organismos.add(safe(rs.getString("organismo")));
            }
        }
        return organismos;
    }

    private List<FilaOficio> cargarFilasOrganismo(String organismo) throws Exception {
        String sql =
                "SELECT " +
                "a.dni, " +
                "p.codigo_plaza, " +
                "p.provincia, " +
                "p.destino, " +
                "COALESCE(NULLIF(TRIM(pp.nombre), ''), NULLIF(TRIM(tr.nombre), ''), '') AS nombre, " +
                "COALESCE(NULLIF(TRIM(p.cuerpo), ''), NULLIF(TRIM(pa.cuerpo), ''), '') AS cuerpo, " +
                "COALESCE(NULLIF(TRIM(p.especialidad), ''), NULLIF(TRIM(pa.especialidad), ''), '') AS especialidad " +
                "FROM asignaciones a " +
                "JOIN plaza p ON TRIM(p.codigo_plaza) = TRIM(a.codigo_plaza) " +
                "LEFT JOIN tramo_registro tr ON TRIM(tr.dni) = TRIM(a.dni) " +
                "AND tr.numero_tramo = a.numero_tramo " +
                "AND tr.orden_en_tramo = a.orden_en_tramo " +
                "LEFT JOIN preferencia_plaza pp ON TRIM(pp.dni) = TRIM(a.dni) " +
                "AND TRIM(pp.codigo_plaza) = TRIM(a.codigo_plaza) " +
                "CROSS JOIN param pa " +
                "WHERE a.resultado_final IN (" + RESULTADO_ASIGNADO + ") " +
                "AND TRIM(COALESCE(p.organismo, '')) = TRIM(?) " +
                "ORDER BY p.codigo_plaza, nombre";

        List<FilaOficio> filas = new ArrayList<>();
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, organismo);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    FilaOficio fila = new FilaOficio();
                    fila.dni = safe(rs.getString("dni"));
                    fila.codigo = safe(rs.getString("codigo_plaza"));
                    fila.provincia = safe(rs.getString("provincia"));
                    fila.destino = safe(rs.getString("destino"));
                    fila.nombre = safe(rs.getString("nombre"));
                    fila.cuerpo = safe(rs.getString("cuerpo"));
                    fila.especialidad = safe(rs.getString("especialidad"));
                    filas.add(fila);
                }
            }
        }
        return filas;
    }

    private String reemplazarTabla(String contentXml, List<FilaOficio> filas) {
        String tableRegex = "(?s)<table:table table:name=\"Tabla3\" table:style-name=\"Tabla3\">.*?</table:table>";
        String nuevaTabla = construirTablaXml(filas);
        return contentXml.replaceFirst(tableRegex, Matcher.quoteReplacement(nuevaTabla));
    }

    private String construirTablaXml(List<FilaOficio> filas) {
        StringBuilder sb = new StringBuilder();

        sb.append("<table:table table:name=\"Tabla3\" table:style-name=\"Tabla3\">");

        sb.append("<table:table-column table:style-name=\"Tabla3.A\"/>");
        sb.append("<table:table-column table:style-name=\"Tabla3.B\"/>");
        sb.append("<table:table-column table:style-name=\"Tabla3.C\"/>");
        sb.append("<table:table-column table:style-name=\"Tabla3.D\"/>");
        sb.append("<table:table-column table:style-name=\"Tabla3.E\"/>");
        sb.append("<table:table-column table:style-name=\"Tabla3.F\" table:number-columns-repeated=\"3\"/>");

        sb.append("<table:table-row>");
        sb.append(cell("Tabla3.A1", "P15", "CÓDIGO"));
        sb.append(cell("Tabla3.A1", "P16", "PROVINCIA"));
        sb.append(cell("Tabla3.A1", "P16", "DESTINO"));
        sb.append(cell("Tabla3.D1", "P16", "SELECCIÓN"));
        sb.append(cell("Tabla3.E1", "P16", ""));
        sb.append(cell("Tabla3.E1", "P16", ""));
        sb.append(cell("Tabla3.E1", "P16", ""));
        sb.append(cell("Tabla3.E1", "P16", ""));
        sb.append("</table:table-row>");

        for (FilaOficio fila : filas) {
            sb.append("<table:table-row>");
            sb.append(cell("Tabla3.A2", "P17", fila.codigo));
            sb.append(cell("Tabla3.A2", "P18", fila.provincia));
            sb.append(cell("Tabla3.A2", "P18", fila.destino));
            sb.append(cell("Tabla3.D2", "P19", fila.nombre));
            sb.append(cell("Tabla3.E1", "P4", ""));
            sb.append(cell("Tabla3.E1", "P4", ""));
            sb.append(cell("Tabla3.E1", "P4", ""));
            sb.append(cell("Tabla3.E1", "P4", ""));
            sb.append("</table:table-row>");
        }

        sb.append("</table:table>");
        return sb.toString();
    }

    private String cell(String cellStyle, String paragraphStyle, String text) {
        return "<table:table-cell table:style-name=\"" + cellStyle + "\" office:value-type=\"string\">"
                + "<text:p text:style-name=\"" + paragraphStyle + "\">"
                + escapeXml(text)
                + "</text:p></table:table-cell>";
    }

    private String aplicarVariables(String contentXml, Map<String, String> vars) {
        String out = contentXml;
        for (Map.Entry<String, String> e : vars.entrySet()) {
            out = out.replace("${" + e.getKey() + "}", escapeXml(e.getValue()));
        }
        return out;
    }

    private void crearOdtDesdePlantilla(Path plantilla, Path outOdt, String nuevoContentXml) throws IOException {
        try (java.util.zip.ZipInputStream zis = new java.util.zip.ZipInputStream(Files.newInputStream(plantilla));
             java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(Files.newOutputStream(outOdt))) {

            java.util.zip.ZipEntry entry;
            byte[] buffer = new byte[8192];

            while ((entry = zis.getNextEntry()) != null) {
                java.util.zip.ZipEntry nueva = new java.util.zip.ZipEntry(entry.getName());
                zos.putNextEntry(nueva);

                if ("content.xml".equals(entry.getName())) {
                    zos.write(nuevoContentXml.getBytes(StandardCharsets.UTF_8));
                } else {
                    int len;
                    while ((len = zis.read(buffer)) > 0) {
                        zos.write(buffer, 0, len);
                    }
                }

                zos.closeEntry();
                zis.closeEntry();
            }
        }
    }

    private void convertirOdtAPdf(Path odtPath, Path outDir) throws IOException, InterruptedException {
        String soffice = localizarSoffice();

        ProcessBuilder pb = new ProcessBuilder(
                soffice,
                "--headless",
                "--convert-to", "pdf",
                "--outdir", outDir.toAbsolutePath().toString(),
                odtPath.toAbsolutePath().toString());

        pb.redirectErrorStream(true);
        Process p = pb.start();

        String salida;
        try (java.io.InputStream is = p.getInputStream()) {
            salida = new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }

        int rc = p.waitFor();
        if (rc != 0) {
            throw new IOException("LibreOffice devolvió código " + rc + ". Salida: " + salida);
        }
    }

    private String localizarSoffice() throws IOException {
        String configurable = System.getProperty("libreoffice.soffice");
        if (configurable != null && !configurable.isBlank()) {
            Path p = Path.of(configurable.trim());
            if (Files.exists(p)) {
                return p.toAbsolutePath().toString();
            }
        }

        String[] candidatos = new String[] {
                "C:\\Program Files\\LibreOffice\\program\\soffice.exe",
                "C:\\Program Files (x86)\\LibreOffice\\program\\soffice.exe",
                "D:\\Portables\\LibreOffice\\program\\soffice.exe"
        };

        for (String candidato : candidatos) {
            Path p = Path.of(candidato);
            if (Files.exists(p)) {
                return p.toAbsolutePath().toString();
            }
        }

        throw new IOException(
                "No se ha encontrado soffice.exe. " +
                "Instala LibreOffice o indica la ruta con -Dlibreoffice.soffice=\"C:\\\\ruta\\\\a\\\\soffice.exe\"");
    }

    private String readZipEntry(Path zipPath, String entryName) throws IOException {
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(zipPath.toFile(), StandardCharsets.UTF_8)) {
            java.util.zip.ZipEntry entry = zip.getEntry(entryName);
            if (entry == null) {
                throw new IOException("No existe la entrada " + entryName + " en " + zipPath.getFileName());
            }
            try (java.io.InputStream is = zip.getInputStream(entry)) {
                return new String(is.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
    }

    private String normalizarNombreArchivo(String nombre) {
        String out = safe(nombre);
        if (out.isBlank()) {
            return "OFICIO";
        }
        out = out.replaceAll("[\\\\/:*?\"<>|]", "_");
        out = out.replaceAll("\\s+", " ").trim();
        return out;
    }

    private String safe(String s) {
        return s == null ? "" : s.trim();
    }

    private String firstNonBlank(String first, String fallback) {
        return safe(first).isBlank() ? safe(fallback) : safe(first);
    }

    private String escapeXml(String s) {
        return safe(s)
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static class FilaOficio {
        private String dni;
        private String codigo;
        private String provincia;
        private String destino;
        private String nombre;
        private String cuerpo;
        private String especialidad;
    }
}