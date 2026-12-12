package util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;

public class DBConnection {

    private static String URL;
    private static String USER;
    private static String PASSWORD;

    static {
        Properties props = new Properties();
        try {
            InputStream input = DBConnection.class
                    .getClassLoader()
                    .getResourceAsStream("util/db.properties");
            if (input == null) {
                var propertiesPath = Paths.get("src", "util", "db.properties");
                if (Files.exists(propertiesPath)) {
                    input = Files.newInputStream(propertiesPath);
                }
            }
            if (input != null) {
                try (InputStream config = input) {
                    props.load(config);
                }
            }
        } catch (Exception e) {
            System.err.println("Could not load database properties: " + e.getMessage());
        }
        URL = setting("DB_URL", props.getProperty("db.url"));
        USER = setting("DB_USER", props.getProperty("db.user"));
        PASSWORD = setting("DB_PASSWORD", props.getProperty("db.password"));
    }

    public static Connection getConnection() {
        Connection con = null;
        try {
            if (URL == null || URL.isBlank() || USER == null || PASSWORD == null) {
                throw new SQLException("Set DB_URL, DB_USER, and DB_PASSWORD or configure src/util/db.properties");
            }
            Class.forName("com.mysql.cj.jdbc.Driver");
            con = DriverManager.getConnection(URL, USER, PASSWORD);
        } catch (ClassNotFoundException e) {
            System.err.println("MySQL Connector/J is missing from the classpath");
        } catch (SQLException e) {
            System.err.println("Database connection failed: " + e.getMessage());
        }
        return con;
    }

    private static String setting(String environmentName, String fallback) {
        String value = System.getenv(environmentName);
        return value == null || value.isBlank() ? fallback : value;
    }
}