package com.krikbuzz.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class CurrentUserController {

    private final JdbcTemplate jdbcTemplate;

    public CurrentUserController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/me")
    public Map<String, Object> currentUser(Authentication authentication) {

        return jdbcTemplate.queryForMap(
                """
                SELECT id, name, email, role
                FROM users
                WHERE email = ?
                """,
                authentication.getName()
        );
    }
}