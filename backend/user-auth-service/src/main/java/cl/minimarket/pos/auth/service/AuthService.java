package cl.minimarket.pos.auth.service;

import cl.minimarket.pos.auth.dto.AuthResponse;
import cl.minimarket.pos.auth.dto.LoginRequest;
import cl.minimarket.pos.auth.dto.RegisterRequest;
import cl.minimarket.pos.auth.exception.DuplicateEmailException;
import cl.minimarket.pos.auth.exception.InvalidCredentialsException;
import cl.minimarket.pos.auth.model.Role;
import cl.minimarket.pos.auth.model.User;
import cl.minimarket.pos.auth.repository.UserRepository;
import cl.minimarket.pos.auth.security.JwtService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        String username = (request.username() != null && !request.username().isBlank())
                ? request.username().trim().toLowerCase()
                : email.substring(0, email.indexOf('@'));

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateEmailException("Ya existe un usuario registrado con el email: " + email);
        }
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new DuplicateEmailException("Ya existe un usuario registrado con el username: " + username);
        }

        User user = User.builder()
                .email(email)
                .username(username)
                .passwordHash(passwordEncoder.encode(request.password()))
                .fullName(request.fullName().trim())
                .role(Role.CASHIER)
                .active(true)
                .build();

        User saved = userRepository.save(user);
        String token = jwtService.generateToken(saved);
        log.info("Usuario registrado id={} email={} role={}", saved.getId(), saved.getEmail(), saved.getRole());

        return new AuthResponse(
                token,
                saved.getId(),
                saved.getEmail(),
                saved.getUsername(),
                saved.getFullName(),
                saved.getRole()
        );
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new InvalidCredentialsException("Credenciales inválidas"));

        if (!Boolean.TRUE.equals(user.getActive())
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            log.warn("Intento de login fallido para email={}", email);
            throw new InvalidCredentialsException("Credenciales inválidas");
        }

        String token = jwtService.generateToken(user);
        log.info("Login exitoso userId={} email={} role={}", user.getId(), user.getEmail(), user.getRole());

        return new AuthResponse(
                token,
                user.getId(),
                user.getEmail(),
                user.getUsername(),
                user.getFullName(),
                user.getRole()
        );
    }
}
