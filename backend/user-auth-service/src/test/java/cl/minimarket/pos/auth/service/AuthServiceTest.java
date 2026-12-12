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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @InjectMocks
    private AuthService authService;

    @Test
    void register_createsCashierAndReturnsJwt() {
        RegisterRequest request = new RegisterRequest("juan@minimarket.cl", "juanp", "clave123", "Juan Perez");

        when(userRepository.existsByEmailIgnoreCase("juan@minimarket.cl")).thenReturn(false);
        when(userRepository.existsByUsernameIgnoreCase("juanp")).thenReturn(false);
        when(passwordEncoder.encode("clave123")).thenReturn("$2a$10$encoded");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(5L);
            return u;
        });
        when(jwtService.generateToken(any(User.class))).thenReturn("jwt-token-123");

        AuthResponse response = authService.register(request);

        assertThat(response.userId()).isEqualTo(5L);
        assertThat(response.email()).isEqualTo("juan@minimarket.cl");
        assertThat(response.role()).isEqualTo(Role.CASHIER);
        assertThat(response.token()).isEqualTo("jwt-token-123");
    }

    @Test
    void register_throwsWhenEmailAlreadyExists() {
        RegisterRequest request = new RegisterRequest("admin@minimarket.cl", "admin2", "clave123", "Dup");
        when(userRepository.existsByEmailIgnoreCase("admin@minimarket.cl")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(DuplicateEmailException.class);
    }

    @Test
    void login_returnsTokenWhenCredentialsValid() {
        User user = User.builder()
                .id(1L)
                .email("admin@minimarket.cl")
                .username("admin")
                .passwordHash("$2a$10$hash")
                .fullName("Administrador")
                .role(Role.ADMIN)
                .active(true)
                .build();

        when(userRepository.findByEmailIgnoreCase("admin@minimarket.cl")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("admin123", "$2a$10$hash")).thenReturn(true);
        when(jwtService.generateToken(user)).thenReturn("admin-jwt");

        AuthResponse response = authService.login(new LoginRequest("admin@minimarket.cl", "admin123"));

        assertThat(response.token()).isEqualTo("admin-jwt");
        assertThat(response.role()).isEqualTo(Role.ADMIN);
    }

    @Test
    void login_throwsWhenEmailDoesNotExist() {
        when(userRepository.findByEmailIgnoreCase("missing@minimarket.cl")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("missing@minimarket.cl", "123456")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void login_throwsWhenPasswordIncorrect() {
        User user = User.builder()
                .id(1L)
                .email("admin@minimarket.cl")
                .passwordHash("$2a$10$hash")
                .role(Role.ADMIN)
                .active(true)
                .build();

        when(userRepository.findByEmailIgnoreCase("admin@minimarket.cl")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrongpass", "$2a$10$hash")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest("admin@minimarket.cl", "wrongpass")))
                .isInstanceOf(InvalidCredentialsException.class);
    }
}
