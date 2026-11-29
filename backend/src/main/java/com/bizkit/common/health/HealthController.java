package com.bizkit.common.health;

import com.bizkit.common.error.ApiException;
import com.bizkit.common.error.ErrorCodes;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /api/health: proves the backend is up, can reach its database, and that
 * the frontend can call it without a CORS error.
 */
@RestController
public class HealthController {

    private final JdbcTemplate jdbc;

    public HealthController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/health")
    public HealthResponse health() {
        try {
            String database = jdbc.queryForObject("SELECT DB_NAME()", String.class);
            return new HealthResponse("UP", database);
        } catch (DataAccessException e) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, ErrorCodes.DATABASE_UNAVAILABLE,
                    "The backend can't reach the database. Check backend/.env and that SQL Server is running.");
        }
    }

    public record HealthResponse(String status, String database) {
    }
}
