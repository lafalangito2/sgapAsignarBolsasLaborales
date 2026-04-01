package es.juntadeandalucia.bolsa.model;

public class NoAdjudicacion {
    private Long id;
    private Long ejecucionId;
    private String dni;
    private Integer numeroTramo;
    private Integer ordenEnTramo;
    private String motivo;
    private String detalle;

    public NoAdjudicacion() {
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

    public Integer getNumeroTramo() {
        return numeroTramo;
    }

    public void setNumeroTramo(Integer numeroTramo) {
        this.numeroTramo = numeroTramo;
    }

    public Integer getOrdenEnTramo() {
        return ordenEnTramo;
    }

    public void setOrdenEnTramo(Integer ordenEnTramo) {
        this.ordenEnTramo = ordenEnTramo;
    }

    public String getMotivo() {
        return motivo;
    }

    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }

    public String getDetalle() {
        return detalle;
    }

    public void setDetalle(String detalle) {
        this.detalle = detalle;
    }
}
