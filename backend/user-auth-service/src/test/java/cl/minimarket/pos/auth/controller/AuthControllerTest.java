package cl.minimarket.pos.auth.controller;

import cl.minimarket.pos.auth.dto.AuthResponse;
import cl.minimarket.pos.auth.dto.LoginRequest;
import cl.minimarket.pos.auth.dto.RegisterRequest;
import cl.minimarket.pos.auth.exception.GlobalExceptionHandler;
import cl.minimarket.pos.auth.exception.InvalidCredentialsException;
import cl.minimarket.pos.auth.model.Role;
import cl.minimarket.pos.auth.service.AuthService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private AuthService authService;

    @InjectMocks
    private AuthController authController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(authController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void register_returns201WithToken() throws Exception {
        AuthResponse response = new AuthResponse("jwt-1", 3L, "nuevo@minimarket.cl", "nuevo", "Nuevo Cajero", Role.CASHIER);
        when(authService.register(any(RegisterRequest.class))).thenReturn(response);

        RegisterRequest request = new RegisterRequest("nuevo@minimarket.cl", "nuevo", "clave123", "Nuevo Cajero");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value("jwt-1"))
                .andExpect(jsonPath("$.role").value("CASHIER"));
    }

    @Test
    void login_returns200WithToken() throws Exception {
        AuthResponse response = new AuthResponse("jwt-admin", 1L, "admin@minimarket.cl", "admin", "Admin", Role.ADMIN);
        when(authService.login(any(LoginRequest.class))).thenReturn(response);

        LoginRequest request = new LoginRequest("admin@minimarket.cl", "admin123");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("jwt-admin"))
                .andExpect(jsonPath("$.email").value("admin@minimarket.cl"));
    }

    @Test
    void login_returns401WhenCredentialsInvalid() throws Exception {
        when(authService.login(any(LoginRequest.class)))
                .thenThrow(new InvalidCredentialsException("Credenciales inválidas"));

        LoginRequest request = new LoginRequest("admin@minimarket.cl", "wrong");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }
}
