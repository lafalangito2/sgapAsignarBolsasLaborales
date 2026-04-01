package es.juntadeandalucia.bolsa.db;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

public final class SchemaCreator {

    private SchemaCreator() {
    }

    public static void createSchema(Connection con) throws SQLException {
        try (Statement st = con.createStatement()) {

            st.executeUpdate("DROP TABLE IF EXISTS resultado_dni");
            st.executeUpdate("DROP TABLE IF EXISTS errores_solicitud");
            st.executeUpdate("DROP TABLE IF EXISTS asignaciones");
            st.executeUpdate("DROP TABLE IF EXISTS total_plazas_provincia");
            st.executeUpdate("DROP TABLE IF EXISTS incidencia");
            st.executeUpdate("DROP TABLE IF EXISTS param");
            st.executeUpdate("DROP TABLE IF EXISTS preferencia_plaza");
            st.executeUpdate("DROP TABLE IF EXISTS tramo_registro");
            st.executeUpdate("DROP TABLE IF EXISTS plaza");

            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS plaza (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    codigo_plaza TEXT NOT NULL,
                    provincia TEXT,
                    numero_plazas INTEGER NOT NULL,
                    localidad TEXT,
                    destino TEXT,
                    organismo TEXT,
                    tipo TEXT,
                    duracion TEXT,
                    observaciones TEXT,
                    denominacion TEXT,
                    cuerpo TEXT,
                    especialidad TEXT
                )
            """);

            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS tramo_registro (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    archivo_origen TEXT NOT NULL,
                    numero_tramo INTEGER NOT NULL,
                    orden_en_tramo INTEGER NOT NULL,
                    dni TEXT NOT NULL,
                    nombre TEXT,
                    estado TEXT,
                    discapacitado TEXT,
                    provincias TEXT
                )
            """);

            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS preferencia_plaza (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    dni TEXT NOT NULL,
                    prioridad INTEGER NOT NULL,
                    codigo_plaza TEXT NOT NULL,
                    descripcion TEXT,
                    telefono TEXT,
                    email TEXT,
                    nombre TEXT
                )
            """);

            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS param (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    cuerpo TEXT,
                    especialidad TEXT,
                    tipo_agrupacion TEXT,
                    motivo_ingreso TEXT,
                    procedencia TEXT,
                    subtipo_personal TEXT
                )
            """);

            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS incidencia (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    tipo TEXT NOT NULL,
                    fichero TEXT,
                    referencia TEXT,
                    descripcion TEXT NOT NULL,
                    severidad TEXT NOT NULL
                )
            """);

            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS total_plazas_provincia (
                    provincia TEXT PRIMARY KEY,
                    total_plazas INTEGER NOT NULL
                )
            """);

            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS asignaciones (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    dni TEXT NOT NULL,
                    codigo_plaza TEXT NOT NULL,
                    provincia TEXT,
                    numero_tramo INTEGER NOT NULL,
                    orden_en_tramo INTEGER NOT NULL,
                    resultado_final TEXT NOT NULL
                )
            """);

            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS errores_solicitud (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    dni TEXT NOT NULL,
                    numero_tramo INTEGER NOT NULL,
                    orden_en_tramo INTEGER NOT NULL,
                    prioridad INTEGER,
                    codigo_plaza TEXT,
                    tipo_error TEXT NOT NULL,
                    detalle TEXT
                )
            """);

            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS resultado_dni (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    dni TEXT NOT NULL,
                    numero_tramo INTEGER NOT NULL,
                    orden_en_tramo INTEGER NOT NULL,
                    resultado_final TEXT NOT NULL,
                    codigo_plaza_asignada TEXT,
                    provincia_asignada TEXT,
                    observacion TEXT
                )
            """);

            st.executeUpdate("DELETE FROM plaza");
            st.executeUpdate("DELETE FROM tramo_registro");
            st.executeUpdate("DELETE FROM preferencia_plaza");
            st.executeUpdate("DELETE FROM param");
            st.executeUpdate("DELETE FROM incidencia");
            st.executeUpdate("DELETE FROM total_plazas_provincia");
            st.executeUpdate("DELETE FROM asignaciones");
            st.executeUpdate("DELETE FROM errores_solicitud");
            st.executeUpdate("DELETE FROM resultado_dni");
        }

        con.commit();
    }
}