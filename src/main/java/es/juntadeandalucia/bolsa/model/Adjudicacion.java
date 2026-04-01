package es.juntadeandalucia.bolsa.model;

public class Adjudicacion {
    private Long id;
    private Long ejecucionId;
    private String dni;
    private String codigoPlaza;
    private Integer numeroTramo;
    private Integer ordenEnTramo;
    private Integer prioridadElegida;
    private String provincia;
    private String motivo;

    public Adjudicacion() {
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

    public String getCodigoPlaza() {
        return codigoPlaza;
    }

    public void setCodigoPlaza(String codigoPlaza) {
        this.codigoPlaza = codigoPlaza;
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

    public Integer getPrioridadElegida() {
        return prioridadElegida;
    }

    public void setPrioridadElegida(Integer prioridadElegida) {
        this.prioridadElegida = prioridadElegida;
    }

    public String getProvincia() {
        return provincia;
    }

    public void setProvincia(String provincia) {
        this.provincia = provincia;
    }

    public String getMotivo() {
        return motivo;
    }

    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }
}
