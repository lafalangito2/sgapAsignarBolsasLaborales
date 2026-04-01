package es.juntadeandalucia.bolsa.service;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;

public class PdfCredencialesService {

    private final Connection con;

    public PdfCredencialesService(Connection con) {
        this.con = con;
    }

    public int generarCredenciales(Path baseDir) throws Exception {
        Path outDir = baseDir.resolve("credenciales");
        Files.createDirectories(outDir);

        int generados = 0;
        String sql = """
                SELECT
                    rd.dni,
                    tr.nombre,
                    rd.codigo_plaza_asignada,
                    p.provincia,
                    p.destino,
                    p.organismo,
                    p.localidad,
                    p.duracion,
                    p.tipo,
                    p.denominacion,
                    pa.cuerpo,
                    pa.especialidad,
                    pa.tipo_agrupacion,
                    pa.motivo_ingreso,
                    pa.procedencia,
                    pa.subtipo_personal,
                    (
                        SELECT pp.telefono
                        FROM preferencia_plaza pp
                        WHERE UPPER(TRIM(pp.dni)) = UPPER(TRIM(rd.dni))
                        ORDER BY pp.prioridad
                        LIMIT 1
                    ) AS telefono,
                    (
                        SELECT pp.email
                        FROM preferencia_plaza pp
                        WHERE UPPER(TRIM(pp.dni)) = UPPER(TRIM(rd.dni))
                        ORDER BY pp.prioridad
                        LIMIT 1
                    ) AS email
                FROM resultado_dni rd
                JOIN tramo_registro tr
                  ON UPPER(TRIM(tr.dni)) = UPPER(TRIM(rd.dni))
                 AND tr.numero_tramo = rd.numero_tramo
                 AND tr.orden_en_tramo = rd.orden_en_tramo
                JOIN plaza p
                  ON p.codigo_plaza = rd.codigo_plaza_asignada
                CROSS JOIN param pa
                WHERE rd.resultado_final IN ('ASIGNADO', 'ASIGNADO - INDULTADO')
                ORDER BY rd.numero_tramo, rd.orden_en_tramo
                """;

        try (PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                String dni = safe(rs.getString("dni"));
                String tipo = safe(rs.getString("tipo"));

                Path plantilla = resolverPlantilla(baseDir, tipo);
                String plantillaHtml = Files.readString(plantilla, StandardCharsets.UTF_8);
                plantillaHtml = normalizarHtmlParaPdf(plantillaHtml);

                String fechaFirma = formatearFechaEspanol(LocalDate.now());

                Map<String, String> vars = new LinkedHashMap<>();
                vars.put("nombre", safe(rs.getString("nombre")));
                vars.put("dni", dni);
                vars.put("cuerpo", safe(rs.getString("cuerpo")));
                vars.put("especialidad", safe(rs.getString("especialidad")));
                vars.put("denominacion", safe(rs.getString("denominacion")));
                vars.put("codigo", safe(rs.getString("codigo_plaza_asignada")));
                vars.put("destino", safe(rs.getString("destino")));
                vars.put("organismo", safe(rs.getString("organismo")));
                vars.put("localidad", safe(rs.getString("localidad")));
                vars.put("duracion", safe(rs.getString("duracion")));
                vars.put("tipo_agrupacion", safe(rs.getString("tipo_agrupacion")));
                vars.put("motivo_ingreso", safe(rs.getString("motivo_ingreso")));
                vars.put("procedencia", safe(rs.getString("procedencia")));
                vars.put("subtipo_personal", safe(rs.getString("subtipo_personal")));
                vars.put("tlf", safe(rs.getString("telefono")));
                vars.put("mail", safe(rs.getString("email")));
                vars.put("tipo", tipo);
                vars.put("fecha_firma", fechaFirma);

                String html = aplicarPlantilla(plantillaHtml, vars);
                html = normalizarHtmlParaPdf(html);
                html = aplicarMargenPdf(html);

                String organismo = safe(rs.getString("organismo"));
                String nombreCarpeta = normalizarNombreCarpeta(organismo);
                if (nombreCarpeta.isBlank()) {
                    nombreCarpeta = "SIN_ORGANISMO";
                }

                Path organismoDir = outDir.resolve(nombreCarpeta);
                Files.createDirectories(organismoDir);

                Path pdfPath = organismoDir.resolve(dni + ".pdf");
                renderHtmlToPdf(html, plantilla.getParent(), pdfPath);
                generados++;
            }
        }

        return generados;
    }

    private Path resolverPlantilla(Path baseDir, String tipo) throws IOException {
        String nombrePlantilla = safe(tipo);

        if (nombrePlantilla.isBlank()) {
            throw new IOException("La plaza asignada no tiene tipo informado");
        }

        Path plantilla = baseDir.resolve(nombrePlantilla + ".html");
        if (!Files.exists(plantilla)) {
            throw new IOException("No existe la plantilla " + nombrePlantilla + ".html en " + baseDir);
        }

        return plantilla;
    }

    private String aplicarPlantilla(String html, Map<String, String> vars) {
        String out = html;
        for (Map.Entry<String, String> e : vars.entrySet()) {
            out = out.replace("${" + e.getKey() + "}", escapeHtml(e.getValue()));
        }
        return out;
    }

    private String normalizarHtmlParaPdf(String html) {
        if (html == null) {
            return "";
        }

        String out = html;

        if (!out.isEmpty() && out.charAt(0) == '\uFEFF') {
            out = out.substring(1);
        }

        out = out.replaceFirst("(?is)^\\s*<\\?xml[^>]*\\?>\\s*", "");

        int firstTag = out.indexOf('<');
        if (firstTag > 0) {
            out = out.substring(firstTag);
        }

        out = out.replaceFirst("(?is)^\\s*<!doctype[^>]*>\\s*", "");

        if (!out.matches("(?is).*<html[^>]*\\sxmlns\\s*=\\s*\"http://www\\.w3\\.org/1999/xhtml\"[^>]*>.*")) {
            if (out.matches("(?is).*<html[^>]*lang\\s*=\\s*\"[^\"]+\"[^>]*>.*")) {
                out = out.replaceFirst(
                        "(?is)<html([^>]*?)lang\\s*=\\s*\"([^\"]+)\"([^>]*)>",
                        "<html xmlns=\"http://www.w3.org/1999/xhtml\"$1lang=\"$2\"$3>"
                );
            } else {
                out = out.replaceFirst(
                        "(?is)<html([^>]*)>",
                        "<html xmlns=\"http://www.w3.org/1999/xhtml\"$1>"
                );
            }
        }

        out = out.replaceAll("(?i)<meta([^>/]*?)>", "<meta$1 />");
        out = out.replaceAll("(?i)<img([^>/]*?)>", "<img$1 />");
        out = out.replaceAll("(?i)<br>", "<br />");
        out = out.replaceAll("(?i)<hr>", "<hr />");
        out = out.replaceAll("(?i)<link([^>/]*?)>", "<link$1 />");

        return out;
    }

    private void renderHtmlToPdf(String html, Path baseDir, Path pdfPath) throws IOException {
        try (OutputStream os = Files.newOutputStream(pdfPath)) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.withHtmlContent(html, baseDir.toUri().toString());
            builder.toStream(os);
            builder.run();
        } catch (Exception e) {
            throw new IOException("Error generando PDF " + pdfPath.getFileName(), e);
        }
    }

    private String safe(String s) {
        return s == null ? "" : s.trim();
    }

    private String escapeHtml(String s) {
        return safe(s)
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private String aplicarMargenPdf(String html) {
        if (html == null || html.isBlank()) {
            return html;
        }

        String reglaPage = """
            <style>
              @page {
                size: A4;
                margin: 14mm 16mm 14mm 16mm;
              }
            </style>
            """;

        if (html.matches("(?is).*<head[^>]*>.*</head>.*")) {
            return html.replaceFirst("(?is)<head([^>]*)>", "<head$1>" + reglaPage);
        }

        return reglaPage + html;
    }

    private String normalizarNombreCarpeta(String nombre) {
        String out = safe(nombre);

        if (out.isBlank()) {
            return "";
        }

        out = out.replaceAll("[\\\\/:*?\"<>|]", "_");
        out = out.replaceAll("\\s+", " ").trim();
        out = out.replaceAll("[\\.\\s]+$", "");

        return out;
    }

    private String formatearFechaEspanol(LocalDate fecha) {
        Locale localeEs = new Locale("es", "ES");
        String mes = fecha.getMonth().getDisplayName(TextStyle.FULL, localeEs);
        return fecha.getDayOfMonth() + " de " + mes + " de " + fecha.getYear();
    }
}