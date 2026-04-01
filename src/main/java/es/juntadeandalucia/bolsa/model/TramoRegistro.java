package es.juntadeandalucia.bolsa.model;

public class TramoRegistro {
    private Long id;
    private Long ejecucionId;
    private int numeroTramo;
    private int ordenEnTramo;
    private String dni;
    private String estado;
    private String nombreArchivoOrigen;

    public TramoRegistro() {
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

    public int getNumeroTramo() {
        return numeroTramo;
    }

    public void setNumeroTramo(int numeroTramo) {
        this.numeroTramo = numeroTramo;
    }

    public int getOrdenEnTramo() {
        return ordenEnTramo;
    }

    public void setOrdenEnTramo(int ordenEnTramo) {
        this.ordenEnTramo = ordenEnTramo;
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

    public String getNombreArchivoOrigen() {
        return nombreArchivoOrigen;
    }

    public void setNombreArchivoOrigen(String nombreArchivoOrigen) {
        this.nombreArchivoOrigen = nombreArchivoOrigen;
    }
}
