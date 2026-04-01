package es.juntadeandalucia.bolsa.model;

import java.util.ArrayList;
import java.util.List;

public class ResultadoAsignacion {
    private final List<Adjudicacion> adjudicaciones = new ArrayList<>();
    private final List<Incidencia> incidencias = new ArrayList<>();

    public List<Adjudicacion> getAdjudicaciones() {
        return adjudicaciones;
    }

    public List<Incidencia> getIncidencias() {
        return incidencias;
    }
}
