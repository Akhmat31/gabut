package com.anekamanisan.imageservice.Service;

//    CREATE TABLE server_gambar (
//      id_img      INT PRIMARY KEY AUTO_INCREMENT,
//      gambar      LONGBLOB,
//      session_usr INT UNIQUE
//    );

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import java.sql.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class Fetch
{
    private static final Logger log = LoggerFactory.getLogger(Fetch.class);
    private static final String SQL_LIST_ALL        = "select id_img, session_usr from server_gambar ORDER BY id_img ASC";
    private static final String SQL_GET_BY_ID       = "select id_img, gambar, session_usr from server_gambar WHERE id_img = ?";
    private static final String SQL_GET_BY_SESSION  = "select id_img, gambar, session_usr from server_gambar WHERE session_usr = ?";
    private static final String SQL_EXISTS_BY_ID    = "select COUNT(*) from server_gambar WHERE id_img = ?";

    private final ConnectDB connectDB;

    public Fetch(ConnectDB connectDB)
    {
        this.connectDB = connectDB;
    }
    /**
     * @return list of maps with index/key: id_img, session_usr
     */
    public List<Map<String, Object>> listAll()
    {
        List<Map<String, Object>> result = new ArrayList<>();

        try (Connection conn = connectDB.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_LIST_ALL);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                Map<String, Object> row = new HashMap<>();
                row.put("id_img",      rs.getInt("id_img"));
                row.put("session_usr", rs.getInt("session_usr"));
                result.add(row);
            }
            log.debug("Fetch = listAll() returned {} record/s", result.size());

        } catch (SQLException e) {
            log.error("Fetch = listAll() error: {}", e.getMessage());
            throw new RuntimeException("Err: " + e.getMessage(), e);
        }

        return result;
    }

    /**
     * @param idImg  the image primary key
     * @return id_img, gambar (byte[]), session_usr | null if not found
     */
    public Map<String, Object> getById(int idImg)
    {
        try (Connection conn = connectDB.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_GET_BY_ID)) {

            ps.setInt(1, idImg);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Map<String, Object> row = new HashMap<>();
                    row.put("id_img",      rs.getInt("id_img"));
                    row.put("gambar",      rs.getBytes("gambar"));
                    row.put("session_usr", rs.getInt("session_usr"));
                    log.debug("Fetch = getById({}) found", idImg);
                    return row;
                }
            }

        } catch (SQLException e) {
            log.error("Fetch = getById({}) error: {}", idImg, e.getMessage());
            throw new RuntimeException("Failed to fetch image by id: " + e.getMessage(), e);
        }

        log.warn("Fetch = getById({}) not foun", idImg);
        return null;
    }

    /**
     * @param sessionUsr
     * @return map with keys: id_img, gambar (byte[]), session_usr | null if not found
     */
    public Map<String, Object> getBySession(int sessionUsr)
    {
        try (Connection conn = connectDB.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_GET_BY_SESSION)) {

            ps.setInt(1, sessionUsr);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Map<String, Object> row = new HashMap<>();
                    row.put("id_img",      rs.getInt("id_img"));
                    row.put("gambar",      rs.getBytes("gambar"));
                    row.put("session_usr", rs.getInt("session_usr"));
                    log.debug("[Fetch] getBySession({}) found", sessionUsr);
                    return row;
                }
            }

        } catch (SQLException e) {
            log.error("Fetch = getBySession({}) error: {}", sessionUsr, e.getMessage());
            throw new RuntimeException("ERROR: " + e.getMessage(), e);
        }

        log.warn("Fetch = getBySession({}) - not found", sessionUsr);
        return null;
    }

    /**Quick existence check by id_img*/
    public boolean existsById(int idImg)
    {
        try (Connection conn = connectDB.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_EXISTS_BY_ID)) {

            ps.setInt(1, idImg);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1) > 0;
            }

        } catch (SQLException e) {
            log.error("Fetch = existsById({}) error: {}", idImg, e.getMessage());
        }
        return false;
    }
}
