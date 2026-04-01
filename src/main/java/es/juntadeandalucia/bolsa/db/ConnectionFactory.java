package es.juntadeandalucia.bolsa.db;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public final class ConnectionFactory {

    private ConnectionFactory() {
    }

    public static Connection create(Path sqlitePath) throws SQLException {
        String url = "jdbc:sqlite:" + sqlitePath.toAbsolutePath().normalize();
        Connection con = DriverManager.getConnection(url);
        con.setAutoCommit(false);
        return con;
    }
}