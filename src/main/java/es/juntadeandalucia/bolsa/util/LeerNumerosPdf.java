package es.juntadeandalucia.bolsa.util;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

public class LeerNumerosPdf {

    public static void main(String[] args) throws Exception {
        Path pdf = Path.of("plazas_impresas.pdf");

        List<Long> numeros = extraerValoresNumericos(pdf);

        for (Long n : numeros) {
            System.out.println(n);
        }
    }

    public static List<Long> extraerValoresNumericos(Path pdfPath) throws IOException {
        List<Long> resultado = new ArrayList<>();

        try (PDDocument doc = Loader.loadPDF(pdfPath.toFile())) {
            PDFTextStripper stripper = new PDFTextStripper();
            String texto = stripper.getText(doc);

            String[] lineas = texto.split("\\R");

            for (String linea : lineas) {
                String valor = linea.trim();

                if (valor.matches("\\d+")) {
                    resultado.add(Long.parseLong(valor));
                }
            }
        }

        return resultado;
    }
}