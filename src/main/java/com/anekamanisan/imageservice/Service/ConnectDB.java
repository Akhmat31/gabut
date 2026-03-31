package com.anekamanisan.imageservice.Service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

@Service
public class ConnectDB 
{

    private static final Logger log = LoggerFactory.getLogger(ConnectDB.class);
    private final DataSource dataSource;

    @Value("${spring.datasource.url}")
    private String dbUrl;
    @Value("${spring.datasource.username}")
    private String dbUser;

    public ConnectDB(DataSource dataSource) 
    {
        this.dataSource = dataSource;
    }

    /**
     * @return live {@link Connection}
     * @throws RuntimeException
     */
    public Connection getConnection()
    {
        try {
            Connection conn = dataSource.getConnection();
            log.debug("[DB]=> {}", dbUrl);
            return conn;
        } catch (SQLException e) {
            log.error("[ConnectDB] Failed to acquire connection: {}", e.getMessage());
            throw new RuntimeException("Database connection failed: " + e.getMessage(), e);
        }
    }
    public boolean isAlive()
    {
        try (Connection conn = dataSource.getConnection()) {
            boolean valid = conn.isValid(5);
            log.debug("health_alive={}", valid);
            return valid;
        } catch (SQLException e) {
            log.warn("failed: {}", e.getMessage());
            return false;
        }
    }
    public DataSource getDataSource()
    {
        return dataSource;
    }
}
