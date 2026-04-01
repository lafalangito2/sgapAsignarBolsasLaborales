package es.juntadeandalucia.bolsa.service;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

public class ExportResultadoExcelService {

    private final Connection con;

    public ExportResultadoExcelService(Connection con) {
        this.con = con;
    }

    public void exportar(Path excelPath) throws SQLException, IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            exportarTabla(workbook, "asignaciones", """
                    SELECT id, dni, codigo_plaza, provincia, numero_tramo, orden_en_tramo, resultado_final
                    FROM asignaciones
                    ORDER BY numero_tramo, orden_en_tramo, id
                    """);

            exportarTabla(workbook, "resultado_dni", """
                    SELECT id, dni, numero_tramo, orden_en_tramo, resultado_final,
                           codigo_plaza_asignada, provincia_asignada, observacion
                    FROM resultado_dni
                    ORDER BY numero_tramo, orden_en_tramo, id
                    """);

            autoSizeAllColumns(workbook.getSheet("asignaciones"));
            autoSizeAllColumns(workbook.getSheet("resultado_dni"));

            try (OutputStream os = Files.newOutputStream(excelPath)) {
                workbook.write(os);
            }
        }
    }

    private void exportarTabla(XSSFWorkbook workbook, String nombreHoja, String sql) throws SQLException {
        XSSFSheet sheet = workbook.createSheet(nombreHoja);

        try (PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            ResultSetMetaData meta = rs.getMetaData();
            int columnCount = meta.getColumnCount();

            Row headerRow = sheet.createRow(0);
            for (int c = 1; c <= columnCount; c++) {
                Cell cell = headerRow.createCell(c - 1);
                cell.setCellValue(meta.getColumnLabel(c));
            }

            int rowIndex = 1;
            while (rs.next()) {
                Row row = sheet.createRow(rowIndex++);
                for (int c = 1; c <= columnCount; c++) {
                    Cell cell = row.createCell(c - 1);
                    Object value = rs.getObject(c);
                    cell.setCellValue(value == null ? "" : String.valueOf(value));
                }
            }
        }
    }

    private void autoSizeAllColumns(XSSFSheet sheet) {
        if (sheet == null || sheet.getRow(0) == null) {
            return;
        }

        short lastCellNum = sheet.getRow(0).getLastCellNum();
        for (int i = 0; i < lastCellNum; i++) {
            sheet.autoSizeColumn(i);
        }
    }
}