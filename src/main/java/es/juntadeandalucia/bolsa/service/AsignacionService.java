package es.juntadeandalucia.bolsa.service;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

public class AsignacionService {

    private final Connection con;

    public AsignacionService(Connection con) {
        this.con = con;
    }

    public AsignacionSummary ejecutarAsignacion() throws SQLException {
        AsignacionSummary summary = new AsignacionSummary();

        List<TramoPersona> personas = cargarTramoOrdenado();
        System.out.println("[INFO] Registros de tramo a procesar: " + personas.size());

        for (TramoPersona persona : personas) {
            summary.totalProcesados++;
            procesarPersona(persona, summary);
        }

        return summary;
    }

    private void procesarPersona(TramoPersona persona, AsignacionSummary summary) throws SQLException {
        String dniNorm = normalizeDni(persona.dni);

        System.out.println("[INFO] Procesando DNI=" + dniNorm
                + " | tramo=" + persona.numeroTramo
                + " | orden=" + persona.ordenEnTramo
                + " | estado=" + persona.estado
                + " | provincias=" + persona.provincias);

        if (!"DISPONIBLE".equalsIgnoreCase(safe(persona.estado))) {
            insertarResultadoDni(dniNorm, persona.numeroTramo, persona.ordenEnTramo,
                    "NO ASIGNADO - NO DISPONIBLE", null, null, "ESTADO.NO.DISPONIBLE");
            summary.noDisponibles++;
            return;
        }

        List<Preferencia> preferencias = cargarPreferenciasPorDni(dniNorm);
        if (preferencias.isEmpty()) {
            insertarResultadoDni(dniNorm, persona.numeroTramo, persona.ordenEnTramo,
                    "EXCLUIDO", null, null, "NO HAY SOLICITUD DE PLAZAS");
            summary.excluidos++;
            return;
        }

        Set<String> provinciasPermitidas = parseProvincias(persona.provincias);
        List<String> observaciones = new ArrayList<>();
        boolean tieneErrorProvinciaNoPermitida = false;

        Set<String> codigosExigibles = obtenerCodigosPlazaExigiblesPorProvincias(provinciasPermitidas);
        Set<String> codigosSolicitadosValidos = new HashSet<>();

        for (Preferencia pref : preferencias) {
            Plaza plaza = buscarPlaza(pref.codigoPlaza);

            if (plaza == null) {
                insertarErrorSolicitud(dniNorm, persona.numeroTramo, persona.ordenEnTramo,
                        pref.prioridad, pref.codigoPlaza, "SOL.PLAZA.INEXISTENTE",
                        "La plaza solicitada no existe");
                summary.erroresSolicitud++;
                observaciones.add("SOL.PLAZA.INEXISTENTE:" + safe(pref.codigoPlaza));
                continue;
            }

            if (!plazaEsSolicitablePorProvincia(plaza, provinciasPermitidas)) {
                insertarErrorSolicitud(dniNorm, persona.numeroTramo, persona.ordenEnTramo,
                        pref.prioridad, pref.codigoPlaza, "SOL.PLAZA.PROV.NO_PERMITIDA",
                        "La provincia de la plaza no está entre las provincias permitidas del tramo");
                summary.erroresSolicitud++;
                tieneErrorProvinciaNoPermitida = true;
                observaciones.add("SOL.PLAZA.PROV.NO_PERMITIDA:" + safe(pref.codigoPlaza) + ":" + safe(plaza.provincia));
                continue;
            }

            if (plaza.codigoPlaza != null) {
                codigosSolicitadosValidos.add(plaza.codigoPlaza);
            }
        }

        Set<String> plazasFaltantes = new TreeSet<>(codigosExigibles);
        plazasFaltantes.removeAll(codigosSolicitadosValidos);

      if (!plazasFaltantes.isEmpty()) {
    String faltantesTxt = String.join(",", plazasFaltantes);

    String observacionBase = joinObservaciones(observaciones);
    String observacionCobertura = "PLAZAS_EXIGIBLES=" + codigosExigibles.size()
            + "; PLAZAS_SOLICITADAS_VALIDAS=" + codigosSolicitadosValidos.size()
            + "; PLAZAS_FALTANTES=" + faltantesTxt;

    String observacionFinal = mergeObservaciones(observacionBase, observacionCobertura);

    insertarResultadoDni(dniNorm, persona.numeroTramo, persona.ordenEnTramo,
            "EXCLUIDO", null, null, observacionFinal);
    summary.excluidos++;
    return;
}

        String codigoAsignado = null;
        String provinciaAsignada = null;

        for (Preferencia pref : preferencias) {
            Plaza plaza = buscarPlaza(pref.codigoPlaza);

            if (plaza == null) {
                continue;
            }

            if (!plazaEsSolicitablePorProvincia(plaza, provinciasPermitidas)) {
                continue;
            }

            if (plaza.numeroPlazas <= 0) {
                continue;
            }

            decrementarPlaza(plaza.codigoPlaza);

            codigoAsignado = plaza.codigoPlaza;
            provinciaAsignada = plaza.provincia;
            break;
        }

        if (codigoAsignado != null) {
            String resultado = tieneErrorProvinciaNoPermitida ? "ASIGNADO - INDULTADO" : "ASIGNADO";

            insertarAsignacion(dniNorm, codigoAsignado, provinciaAsignada,
                    persona.numeroTramo, persona.ordenEnTramo, resultado);

            insertarResultadoDni(dniNorm, persona.numeroTramo, persona.ordenEnTramo,
                    resultado, codigoAsignado, provinciaAsignada, joinObservaciones(observaciones));

            if (tieneErrorProvinciaNoPermitida) {
                summary.asignadosIndultados++;
            } else {
                summary.asignados++;
            }
            return;
        }

        if (tieneErrorProvinciaNoPermitida) {
            insertarResultadoDni(dniNorm, persona.numeroTramo, persona.ordenEnTramo,
                    "EXCLUIDO", null, null, joinObservaciones(observaciones));
            summary.excluidos++;
            return;
        }

        insertarResultadoDni(dniNorm, persona.numeroTramo, persona.ordenEnTramo,
                "NO ASIGNADO", null, null, joinObservaciones(observaciones));
        summary.noAsignados++;
    }

    private List<TramoPersona> cargarTramoOrdenado() throws SQLException {
        List<TramoPersona> result = new ArrayList<>();

        String sql = """
                SELECT dni, numero_tramo, orden_en_tramo, estado, provincias
                FROM tramo_registro
                ORDER BY numero_tramo ASC, orden_en_tramo ASC
                """;

        try (PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                TramoPersona t = new TramoPersona();
                t.dni = rs.getString("dni");
                t.numeroTramo = rs.getInt("numero_tramo");
                t.ordenEnTramo = rs.getInt("orden_en_tramo");
                t.estado = rs.getString("estado");
                t.provincias = rs.getString("provincias");
                result.add(t);
            }
        }

        return result;
    }

    private List<Preferencia> cargarPreferenciasPorDni(String dniNorm) throws SQLException {
        List<Preferencia> result = new ArrayList<>();

        String sql = """
                SELECT dni, prioridad, codigo_plaza
                FROM preferencia_plaza
                ORDER BY prioridad ASC
                """;

        try (PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                String dniBd = normalizeDni(rs.getString("dni"));
                if (!dniNorm.equals(dniBd)) {
                    continue;
                }

                Preferencia p = new Preferencia();
                p.dni = dniBd;
                p.prioridad = rs.getInt("prioridad");
                p.codigoPlaza = trimToNull(rs.getString("codigo_plaza"));
                result.add(p);
            }
        }

        return result;
    }

    private Plaza buscarPlaza(String codigoPlaza) throws SQLException {
        if (codigoPlaza == null || codigoPlaza.isBlank()) {
            return null;
        }

        String sql = """
                SELECT codigo_plaza, provincia, numero_plazas
                FROM plaza
                WHERE codigo_plaza = ?
                LIMIT 1
                """;

        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, codigoPlaza);

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }

                Plaza p = new Plaza();
                p.codigoPlaza = rs.getString("codigo_plaza");
                p.provincia = rs.getString("provincia");
                p.numeroPlazas = rs.getInt("numero_plazas");
                return p;
            }
        }
    }

    private void decrementarPlaza(String codigoPlaza) throws SQLException {
        String sql = """
                UPDATE plaza
                SET numero_plazas = CASE
                    WHEN numero_plazas > 0 THEN numero_plazas - 1
                    ELSE 0
                END
                WHERE codigo_plaza = ?
                """;

        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, codigoPlaza);
            ps.executeUpdate();
        }
    }

    private Set<String> obtenerCodigosPlazaExigiblesPorProvincias(Set<String> provinciasPermitidas) throws SQLException {
        Set<String> result = new HashSet<>();

        if (provinciasPermitidas == null || provinciasPermitidas.isEmpty()) {
            return result;
        }

        String sql = """
                SELECT codigo_plaza
                FROM plaza
                WHERE provincia = ?
                """;

        for (String provincia : provinciasPermitidas) {
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, provincia);

                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String codigo = trimToNull(rs.getString("codigo_plaza"));
                        if (codigo != null) {
                            result.add(codigo);
                        }
                    }
                }
            }
        }

        return result;
    }

    private boolean plazaEsSolicitablePorProvincia(Plaza plaza, Set<String> provinciasPermitidas) {
        if (plaza == null) {
            return false;
        }

        String provinciaPlaza = normalizeProvincia(plaza.provincia);
        return provinciaPlaza != null && provinciasPermitidas.contains(provinciaPlaza);
    }

    private void insertarAsignacion(String dni, String codigoPlaza, String provincia,
            int numeroTramo, int ordenEnTramo, String resultadoFinal) throws SQLException {

        String sql = """
                INSERT INTO asignaciones(dni, codigo_plaza, provincia, numero_tramo, orden_en_tramo, resultado_final)
                VALUES (?, ?, ?, ?, ?, ?)
                """;

        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, dni);
            ps.setString(2, codigoPlaza);
            ps.setString(3, provincia);
            ps.setInt(4, numeroTramo);
            ps.setInt(5, ordenEnTramo);
            ps.setString(6, resultadoFinal);
            ps.executeUpdate();
        }
    }

    private void insertarErrorSolicitud(String dni, int numeroTramo, int ordenEnTramo,
            Integer prioridad, String codigoPlaza, String tipoError, String detalle) throws SQLException {

        String sql = """
                INSERT INTO errores_solicitud(dni, numero_tramo, orden_en_tramo, prioridad, codigo_plaza, tipo_error, detalle)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """;

        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, dni);
            ps.setInt(2, numeroTramo);
            ps.setInt(3, ordenEnTramo);
            if (prioridad == null) {
                ps.setNull(4, java.sql.Types.INTEGER);
            } else {
                ps.setInt(4, prioridad);
            }
            ps.setString(5, codigoPlaza);
            ps.setString(6, tipoError);
            ps.setString(7, detalle);
            ps.executeUpdate();
        }
    }

    private void insertarResultadoDni(String dni, int numeroTramo, int ordenEnTramo,
            String resultadoFinal, String codigoPlazaAsignada, String provinciaAsignada, String observacion) throws SQLException {

        String sql = """
                INSERT INTO resultado_dni(dni, numero_tramo, orden_en_tramo, resultado_final, codigo_plaza_asignada, provincia_asignada, observacion)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """;

        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, dni);
            ps.setInt(2, numeroTramo);
            ps.setInt(3, ordenEnTramo);
            ps.setString(4, resultadoFinal);
            ps.setString(5, codigoPlazaAsignada);
            ps.setString(6, provinciaAsignada);
            ps.setString(7, observacion);
            ps.executeUpdate();
        }
    }

    private Set<String> parseProvincias(String provinciasRaw) {
        Set<String> result = new HashSet<>();
        if (provinciasRaw == null || provinciasRaw.trim().isEmpty()) {
            return result;
        }

        String[] parts = provinciasRaw.split(",");
        for (String part : parts) {
            String p = normalizeProvincia(part);
            if (p != null && !p.isBlank()) {
                result.add(p);
            }
        }
        return result;
    }

    private String normalizeProvincia(String value) {
        if (value == null) {
            return null;
        }
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizeDni(String value) {
        if (value == null) {
            return null;
        }
        String s = value.trim().toUpperCase(Locale.ROOT);
        s = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        s = s.replace(" ", "");
        return s;
    }

    private String safe(String s) {
        return s == null ? "" : s.trim();
    }

    private String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private String joinObservaciones(List<String> observaciones) {
        if (observaciones == null || observaciones.isEmpty()) {
            return null;
        }
        return String.join(" | ", observaciones);
    }

    private String mergeObservaciones(String a, String b) {
        if (a == null || a.isBlank()) {
            return b;
        }
        if (b == null || b.isBlank()) {
            return a;
        }
        return a + " | " + b;
    }

    private static class TramoPersona {
        String dni;
        int numeroTramo;
        int ordenEnTramo;
        String estado;
        String provincias;
    }

    private static class Preferencia {
        String dni;
        int prioridad;
        String codigoPlaza;
    }

    private static class Plaza {
        String codigoPlaza;
        String provincia;
        int numeroPlazas;
    }

    public static class AsignacionSummary {
        private int totalProcesados;
        private int asignados;
        private int asignadosIndultados;
        private int excluidos;
        private int noAsignados;
        private int noAsignadosNumPlazas;
        private int noDisponibles;
        private int erroresSolicitud;

        public int getTotalProcesados() {
            return totalProcesados;
        }

        public int getAsignados() {
            return asignados;
        }

        public int getAsignadosIndultados() {
            return asignadosIndultados;
        }

        public int getExcluidos() {
            return excluidos;
        }

        public int getNoAsignados() {
            return noAsignados;
        }

        public int getNoAsignadosNumPlazas() {
            return noAsignadosNumPlazas;
        }

        public int getNoDisponibles() {
            return noDisponibles;
        }

        public int getErroresSolicitud() {
            return erroresSolicitud;
        }
    }
}