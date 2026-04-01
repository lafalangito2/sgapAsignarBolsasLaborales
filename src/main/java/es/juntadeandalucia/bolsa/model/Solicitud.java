package es.juntadeandalucia.bolsa.model;

public class Solicitud {
    private Long id;
    private Long ejecucionId;
    private String dni;
    private String estado;
    private String provinciasParticipa;

    public Solicitud() {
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

    public String getEstado() {
        return estado;
    }

    public void setEstado(String estado) {
        this.estado = estado;
    }

    public String getProvinciasParticipa() {
        return provinciasParticipa;
    }

    public void setProvinciasParticipa(String provinciasParticipa) {
        this.provinciasParticipa = provinciasParticipa;
    }
}
