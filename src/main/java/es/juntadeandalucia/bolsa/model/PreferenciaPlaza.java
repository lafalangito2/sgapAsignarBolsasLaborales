package es.juntadeandalucia.bolsa.model;

public class PreferenciaPlaza {
    private Long id;
    private Long ejecucionId;
    private String dni;
    private int prioridad;
    private String codigoPlaza;

    public PreferenciaPlaza() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getEjecucionId() {
        return ejecucionId;
    }

    public void setEjecucionId(Long ejecucionId) {
        this.ejecucionId = ejecucionId;
    }

    public String getDni() {
        return dni;
    }

    public void setDni(String dni) {
        this.dni = dni;
    }

    public int getPrioridad() {
        return prioridad;
    }

    public void setPrioridad(int prioridad) {
        this.prioridad = prioridad;
    }

    public String getCodigoPlaza() {
        return codigoPlaza;
    }

    public void setCodigoPlaza(String codigoPlaza) {
        this.codigoPlaza = codigoPlaza;
    }
}
