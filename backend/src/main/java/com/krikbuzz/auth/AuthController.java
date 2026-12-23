package com.krikbuzz.auth;

import com.krikbuzz.security.JwtService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthController(
            JdbcTemplate jdbcTemplate,
            PasswordEncoder passwordEncoder,
            JwtService jwtService
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public record SignupRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(max = 80) String name
    ) {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {}

    @PostMapping("/signup")
    public ResponseEntity<?> signup(
            @Valid @RequestBody SignupRequest request
    ) {
        String email = request.email().trim().toLowerCase();

        try {
            Map<String, Object> user = jdbcTemplate.queryForMap(
                    """
                    INSERT INTO users (name, email, password_hash, role)
                    VALUES (?, ?, ?, 'FAN')
                    RETURNING id, name, email, role
                    """,
                    request.name().trim(),
                    email,
                    passwordEncoder.encode(request.password())
            );

            String token = jwtService.generateToken(
                    email,
                    user.get("role").toString()
            );

            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(Map.of("token", token, "user", user));

        } catch (DataIntegrityViolationException exception) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "Email already registered"));
        }
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(
            @Valid @RequestBody LoginRequest request
    ) {
        List<Map<String, Object>> users = jdbcTemplate.queryForList(
                """
                SELECT id, name, email, password_hash, role
                FROM users
                WHERE email = ?
                """,
                request.email().trim().toLowerCase()
        );

        if (users.isEmpty()) {
            return unauthorized();
        }

        Map<String, Object> user = users.get(0);

        String storedHash = (String) user.get("password_hash");

        if (!passwordEncoder.matches(request.password(), storedHash)) {
            return unauthorized();
        }

        String email = user.get("email").toString();
        String role = user.get("role").toString();

        String token = jwtService.generateToken(email, role);

        Map<String, Object> publicUser = new HashMap<>();
        publicUser.put("id", user.get("id"));
        publicUser.put("name", user.get("name"));
        publicUser.put("email", email);
        publicUser.put("role", role);

        return ResponseEntity.ok(
                Map.of("token", token, "user", publicUser)
        );
    }

    private ResponseEntity<Map<String, String>> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("error", "Invalid email or password"));
    }
}