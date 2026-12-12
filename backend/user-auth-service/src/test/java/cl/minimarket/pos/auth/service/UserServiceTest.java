package cl.minimarket.pos.auth.service;

import cl.minimarket.pos.auth.dto.UserResponse;
import cl.minimarket.pos.auth.exception.UserNotFoundException;
import cl.minimarket.pos.auth.model.Role;
import cl.minimarket.pos.auth.model.User;
import cl.minimarket.pos.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private UserService userService;

    @Test
    void findAll_returnsMappedUsers() {
        User admin = User.builder()
                .id(1L).email("admin@minimarket.cl").username("admin")
                .fullName("Admin").role(Role.ADMIN).active(true).createdAt(OffsetDateTime.now()).build();
        when(userRepository.findAll()).thenReturn(List.of(admin));

        List<UserResponse> result = userService.findAll();

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().email()).isEqualTo("admin@minimarket.cl");
    }

    @Test
    void findById_returnsUserWhenExists() {
        User cashier = User.builder()
                .id(2L).email("cajero1@minimarket.cl").username("cajero1")
                .fullName("Cajero").role(Role.CASHIER).active(true).build();
        when(userRepository.findById(2L)).thenReturn(Optional.of(cashier));

        UserResponse result = userService.findById(2L);

        assertThat(result.id()).isEqualTo(2L);
        assertThat(result.role()).isEqualTo(Role.CASHIER);
    }

    @Test
    void findById_throwsWhenNotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.findById(99L))
                .isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void count_returnsRepositoryCount() {
        when(userRepository.count()).thenReturn(12L);

        assertThat(userService.count()).isEqualTo(12L);
    }
}
