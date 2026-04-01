package es.juntadeandalucia.bolsa;

import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import es.juntadeandalucia.bolsa.db.ConnectionFactory;
import es.juntadeandalucia.bolsa.db.SchemaCreator;
import es.juntadeandalucia.bolsa.service.AsignacionService;
import es.juntadeandalucia.bolsa.service.ExportResultadoExcelService;
import es.juntadeandalucia.bolsa.service.ImportacionInicialService;
import es.juntadeandalucia.bolsa.service.ImportacionInicialService.ImportSummary;
import es.juntadeandalucia.bolsa.service.PdfCredencialesService;
import es.juntadeandalucia.bolsa.service.PdfOficiosService;
import es.juntadeandalucia.bolsa.util.TeeOutputStream;

public class App {

    public static void main(String[] args) {
        Path baseDir = Paths.get("").toAbsolutePath().normalize();
        Path dbPath = baseDir.resolve("asignacion.sqlite");
        Path logPath = baseDir.resolve("ejecucion_asignador.txt");
        Path excelSalidaPath = baseDir.resolve("resultado_asignacion.xlsx");

        PrintStream originalOut = System.out;
        PrintStream originalErr = System.err;

        try (OutputStream fileOut = Files.newOutputStream(logPath);
             TeeOutputStream teeOut = new TeeOutputStream(originalOut, fileOut);
             PrintStream dualPrint = new PrintStream(teeOut, true, "UTF-8")) {

            System.setOut(dualPrint);
            System.setErr(dualPrint);

            System.out.println("==================================================");
            System.out.println("INICIO PROCESO IMPORTACIÓN + ASIGNACIÓN");
            System.out.println("==================================================");
            System.out.println("[INFO] Directorio de ejecución: " + baseDir);
            System.out.println("[INFO] Base de datos SQLite: " + dbPath);
            System.out.println("[INFO] Log TXT: " + logPath);
            System.out.println("[INFO] Excel salida: " + excelSalidaPath);
            System.out.println("[INFO] Carpeta credenciales: " + baseDir.resolve("credenciales"));

            try (var con = ConnectionFactory.create(dbPath)) {
                System.out.println("[INFO] Conexión SQLite abierta");

                System.out.println("[INFO] Creando / reinicializando esquema...");
                SchemaCreator.createSchema(con);
                System.out.println("[OK] Esquema preparado");

                ImportacionInicialService importService = new ImportacionInicialService(baseDir, con);
                ImportSummary summary = importService.ejecutarImportacion();

                System.out.println("--------------------------------------------------");
                System.out.println("RESUMEN IMPORTACIÓN");
                System.out.println("--------------------------------------------------");
                System.out.println("Plazas encontradas:           " + yesNo(summary.isPlazasFileFound()));
                System.out.println("Presentados encontrado:       " + yesNo(summary.isPresentadosFileFound()));
                System.out.println("Parámetros encontrado:        " + yesNo(summary.isParametrosFileFound()));
                System.out.println("Nº archivos tramo detectados: " + summary.getTramoFilesFound());
                System.out.println("Registros plaza insertados:   " + summary.getPlazasInsertadas());
                System.out.println("Registros tramo insertados:   " + summary.getTramosInsertados());
                System.out.println("Preferencias insertadas:      " + summary.getPreferenciasInsertadas());
                System.out.println("Incidencias registradas:      " + summary.getIncidenciasInsertadas());
                System.out.println("--------------------------------------------------");

                System.out.println("[INFO] Iniciando algoritmo de asignación...");
                AsignacionService asignacionService = new AsignacionService(con);
                AsignacionService.AsignacionSummary asignacionSummary = asignacionService.ejecutarAsignacion();

                System.out.println("--------------------------------------------------");
                System.out.println("RESUMEN ASIGNACIÓN");
                System.out.println("--------------------------------------------------");
                System.out.println("DNI procesados:               " + asignacionSummary.getTotalProcesados());
                System.out.println("Asignados:                    " + asignacionSummary.getAsignados());
                System.out.println("Asignados indultados:         " + asignacionSummary.getAsignadosIndultados());
                System.out.println("Excluidos:                    " + asignacionSummary.getExcluidos());
                System.out.println("No asignados:                 " + asignacionSummary.getNoAsignados());
                System.out.println("No asignados num.plazas:      " + asignacionSummary.getNoAsignadosNumPlazas());
                System.out.println("No asignados no disponible:   " + asignacionSummary.getNoDisponibles());
                System.out.println("Errores de solicitud:         " + asignacionSummary.getErroresSolicitud());
                System.out.println("--------------------------------------------------");

                System.out.println("[INFO] Generando Excel de salida...");
                ExportResultadoExcelService exportService = new ExportResultadoExcelService(con);
                exportService.exportar(excelSalidaPath);
                System.out.println("[OK] Excel generado correctamente");

                System.out.println("[INFO] Generando PDFs de credenciales...");
                PdfCredencialesService pdfService = new PdfCredencialesService(con);
                int pdfs = pdfService.generarCredenciales(baseDir);
                System.out.println("[OK] PDFs de credenciales generados: " + pdfs);

                System.out.println("[INFO] Generando PDFs de oficio...");
                PdfOficiosService oficioService = new PdfOficiosService(con);
                int oficios = oficioService.generarOficios(baseDir);
                System.out.println("[OK] PDFs de oficio generados: " + oficios);

                con.commit();
                System.out.println("[OK] Commit final realizado");
            }

            System.out.println("==================================================");
            System.out.println("FIN PROCESO");
            System.out.println("==================================================");

        } catch (Exception e) {
            try {
                System.setOut(originalOut);
                System.setErr(originalErr);
            } catch (Exception ignored) {
            }
            System.err.println("[ERROR] Error general en el proceso:");
            e.printStackTrace();
        } finally {
            try {
                System.setOut(originalOut);
                System.setErr(originalErr);
            } catch (Exception ignored) {
            }
        }
    }

    private static String yesNo(boolean value) {
        return value ? "SÍ" : "NO";
    }
}