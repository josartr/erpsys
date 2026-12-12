package cl.minimarket.pos.auth.controller;

import cl.minimarket.pos.auth.dto.UserResponse;
import cl.minimarket.pos.auth.exception.GlobalExceptionHandler;
import cl.minimarket.pos.auth.exception.UserNotFoundException;
import cl.minimarket.pos.auth.model.Role;
import cl.minimarket.pos.auth.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class UserControllerTest {

    private MockMvc mockMvc;

    @Mock
    private UserService userService;

    @InjectMocks
    private UserController userController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(userController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void findAll_returns200WithUsers() throws Exception {
        UserResponse admin = new UserResponse(1L, "admin@minimarket.cl", "admin", "Admin", Role.ADMIN, true, OffsetDateTime.now());
        when(userService.findAll()).thenReturn(List.of(admin));

        mockMvc.perform(get("/api/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].email").value("admin@minimarket.cl"));
    }

    @Test
    void findActiveByRole_returns200WithFilteredUsers() throws Exception {
        UserResponse cashier = new UserResponse(2L, "cajero1@minimarket.cl", "cajero1", "Cajero", Role.CASHIER, true, OffsetDateTime.now());
        when(userService.findActiveByRole(Role.CASHIER)).thenReturn(List.of(cashier));

        mockMvc.perform(get("/api/users/active").param("role", "CASHIER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].role").value("CASHIER"));
    }

    @Test
    void findById_returns404WhenNotFound() throws Exception {
        when(userService.findById(999L)).thenThrow(new UserNotFoundException("Usuario no encontrado"));

        mockMvc.perform(get("/api/users/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
