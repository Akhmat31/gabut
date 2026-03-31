package com.anekamanisan.imageservice.Service;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;

@Component
public class Middleware extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(Middleware.class);
    public static final String SESSION_USER_KEY = "session_usr";

    @Value("${app.jwt.secret}")
    private String jwtSecret;
    @Value("${app.jwt.expiration-ms}")
    private long jwtExpirationMs;
    @Value("${app.cors.allowed-origin}")
    private String allowedOrigin;   // http://localhost:3000


    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException 
    {

        String method = request.getMethod();
        String origin = request.getHeader("Origin");

        if (origin != null && !origin.equals(allowedOrigin)) {
            log.warn("Blocked origin: {}", origin);
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.getWriter().write("{\"error\":\"Origin not allowed\"}");
            return;
        }
        // cors
        response.setHeader("Access-Control-Allow-Origin",      allowedOrigin);
        response.setHeader("Access-Control-Allow-Methods",     "GET, OPTIONS");
        response.setHeader("Access-Control-Allow-Headers",     "Authorization, Content-Type");
        response.setHeader("Access-Control-Allow-Credentials", "true");

        if ("OPTIONS".equalsIgnoreCase(method)) {
            response.setStatus(HttpServletResponse.SC_OK);
            return;
        }
        String authHeader = request.getHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            log.warn("[Middleware] Missing or malformed Authorization header");
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"Authorization header required\"}");
            return;
        }
        String token = authHeader.substring(7);
        Claims claims;
        
        try {
            claims = parseJwt(token);
        } catch (ExpiredJwtException e) {
            log.warn("JWT expired");
            sendError(response, HttpServletResponse.SC_UNAUTHORIZED, "Token expired");
            return;
        } catch (JwtException e) {
            log.warn("JWT invalid: {}", e.getMessage());
            sendError(response, HttpServletResponse.SC_UNAUTHORIZED, "Invalid token");
            return;
        }
        Integer sessionUsr = null;
        Object rawSessionUsr = claims.get(SESSION_USER_KEY);

        if (rawSessionUsr instanceof Integer i)  sessionUsr = i;
        else if (rawSessionUsr instanceof Long l) sessionUsr = l.intValue();
        else if (rawSessionUsr instanceof String s) {
            try { sessionUsr = Integer.parseInt(s); } catch (NumberFormatException ignored) {}
        }

        if (sessionUsr == null) {
            log.warn("JWT missing session_usr claim");
            sendError(response, HttpServletResponse.SC_UNAUTHORIZED, "session_usr claim missing");
            return;
        }

        HttpSession session = request.getSession(false);

        if (session == null) {
            session = request.getSession(true);
            session.setAttribute(SESSION_USER_KEY, sessionUsr);
            log.debug("New session created for session_usr={}", sessionUsr);
        } else {
            Object storedUsr = session.getAttribute(SESSION_USER_KEY);
            if (storedUsr == null) {
                session.setAttribute(SESSION_USER_KEY, sessionUsr);
            } else if (!storedUsr.equals(sessionUsr)) {
                log.warn("[Middleware] Session mismatch: stored={} jwt={}", storedUsr, sessionUsr);
                sendError(response, HttpServletResponse.SC_FORBIDDEN, "Session mismatch");
                return;
            }
        }
        request.setAttribute(SESSION_USER_KEY, sessionUsr);

        log.debug("[Middleware] Access granted — session_usr={}", sessionUsr);
        chain.doFilter(request, response);
    }
    public Claims parseJwt(String token)
    {
        return Jwts.parserBuilder().setSigningKey(signingKey()).build().parseClaimsJws(token).getBody();
    }
    public String generateToken(int sessionUsr)
    {
        Date now    = new Date();
        Date expiry = new Date(now.getTime() + jwtExpirationMs);

        return Jwts.builder().setSubject(String.valueOf(sessionUsr)).claim(SESSION_USER_KEY, sessionUsr).setIssuedAt(now).setExpiration(expiry).signWith(signingKey(), SignatureAlgorithm.HS256).compact();
    }
    private Key signingKey()
    {
        byte[] keyBytes = jwtSecret.getBytes(StandardCharsets.UTF_8);
        return Keys.hmacShaKeyFor(keyBytes);
    }
    private void sendError(HttpServletResponse response, int status, String message) throws IOException 
    {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"" + message + "\"}");
    }
    /**Skip the middleware filter for the health-check and token-issu*/
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request)
    {
        String path = request.getServletPath();
        return path.equals("/health") || path.equals("/auth/token");
    }
}
