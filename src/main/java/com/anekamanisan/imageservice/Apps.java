package com.anekamanisan.imageservice;

import com.anekamanisan.imageservice.Service.ConnectDB;
import com.anekamanisan.imageservice.Service.Fetch;
import com.anekamanisan.imageservice.Service.Middleware;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@SpringBootApplication
@RestController
public class Apps {

    private static final Logger log = LoggerFactory.getLogger(Apps.class);

    private final ConnectDB connectDB;
    private final Fetch     fetch;
    private final Middleware middleware;

    public Apps(ConnectDB connectDB, Fetch fetch, Middleware middleware)
    {
        this.connectDB  = connectDB;
        this.fetch      = fetch;
        this.middleware = middleware;
    }
    private MediaType sniffMime(byte[] data)
    {
        if (data.length < 4) return MediaType.APPLICATION_OCTET_STREAM;
        // JPEG  — FF D8 FF
        if ((data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8 && (data[2] & 0xFF) == 0xFF)
        {
           return MediaType.IMAGE_JPEG;
        }
        // PNG   — 89 50 4E 47
        if ((data[0] & 0xFF) == 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G')
        {
           return MediaType.IMAGE_PNG;
        }
        // GIF   — 47 49 46
        if (data[0] == 'G' && data[1] == 'I' && data[2] == 'F')
        {
           return MediaType.IMAGE_GIF;
        }
        // WEBP  — 52 49 46 46 ... 57 45 42 50
        if (data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F')
        {
           return MediaType.parseMediaType("image/webp");
        }
        return MediaType.APPLICATION_OCTET_STREAM;
    }
    public static void main(String[] args)
    {
        SpringApplication.run(Apps.class, args);
        System.out.println("Image Service  -  anekamanisan  [2026-03-30]");
    }
    /**
     * GET /health
     * Returns DB conn
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health()
    {
        boolean alive = connectDB.isAlive();
        Map<String, Object> body = Map.of(
                "status",    alive ? "UP" : "DOWN",
                "db_alive",  alive,
                "service",   "image-service",
                "timestamp", System.currentTimeMillis()
        );
        HttpStatus status = alive ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
        log.info("/health — db_alive={}", alive);
        return ResponseEntity.status(status).body(body);
    }
    /**
     * POST /auth/token
     * { "session_usr": <int> }
     */
    @PostMapping("/auth/token")
    public ResponseEntity<Map<String, Object>> issueToken(@RequestBody Map<String, Object> body)
    {
        Object raw = body.get("session_usr");
        if (raw == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "session_usr is required"));
        }
        int sessionUsr;
        try {
            sessionUsr = Integer.parseInt(raw.toString());
        } catch (NumberFormatException e) {
            return ResponseEntity.badRequest().body(Map.of("error", "session_usr must be an integer"));
        }
        String token = middleware.generateToken(sessionUsr);
        log.info("/auth/token issued for session_usr={}", sessionUsr);
        return ResponseEntity.ok(Map.of(
                "token",       token,
                "session_usr", sessionUsr,
                "type",        "Bearer"
        ));
    }
    /**
     * GET /images
     */
    @GetMapping("/images")
    public ResponseEntity<Map<String, Object>> listImages(HttpServletRequest request)
    {
        int sessionUsr = resolveSession(request);
        log.info("GET /images — requested by session_usr={}", sessionUsr);

        List<Map<String, Object>> rows = fetch.listAll();
        return ResponseEntity.ok(Map.of(
                "count",  rows.size(),
                "images", rows
        ));
    }

    /**
     * GET /images/{id}
     * Content-Type <bytes> (JPEG / PNG / GIF / WEBP / fallback).
     */
    @GetMapping("/images/{id}")
    public ResponseEntity<byte[]> getImageById(@PathVariable int id, HttpServletRequest request) 
    {
        int sessionUsr = resolveSession(request);
        log.info("GET /images/{} — session_usr={}", id, sessionUsr);
        
        Map<String, Object> row = fetch.getById(id);
        if (row == null) {
            return ResponseEntity.notFound().build();
        }
        byte[] data = (byte[]) row.get("gambar");
        if (data == null || data.length == 0) {
            return ResponseEntity.noContent().build();
        }
        return buildImageResponse(data);
    }
    /**
     * GET /images/session/{usr}
     */
    @GetMapping("/images/session/{usr}")
    public ResponseEntity<byte[]> getImageBySession(@PathVariable int usr, HttpServletRequest request)
    {
        int sessionUsr = resolveSession(request);
        log.info("GET /images/session/{} — caller session_usr={}", usr, sessionUsr);

        Map<String, Object> row = fetch.getBySession(usr);
        if (row == null) {
            return ResponseEntity.notFound().build();
        }
        byte[] data = (byte[]) row.get("gambar");
        if (data == null || data.length == 0) {
            return ResponseEntity.noContent().build();
        }
        return buildImageResponse(data);
    }
    /**
     * Read session_usr attribute placed by Middleware.
     * Falls back to -1 if somehow absent (should never happen after auth).
     */
    private int resolveSession(HttpServletRequest request)
    {
        Object attr = request.getAttribute(Middleware.SESSION_USER_KEY);
        if (attr instanceof Integer i) return i;
        if (attr instanceof Long l)    return l.intValue();
        return -1;
    }
    /**
     * Sniff the MIME type from the leading magic bytes and return a proper image response.
     */
    private ResponseEntity<byte[]> buildImageResponse(byte[] data)
    {
        MediaType mime = sniffMime(data);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(mime);
        headers.setContentLength(data.length);
        headers.setCacheControl(CacheControl.maxAge(java.time.Duration.ofMinutes(10)));
        return new ResponseEntity<>(data, headers, HttpStatus.OK);
    }
}
