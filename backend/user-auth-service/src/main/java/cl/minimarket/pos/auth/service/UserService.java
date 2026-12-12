package cl.minimarket.pos.auth.service;

import cl.minimarket.pos.auth.dto.UserResponse;
import cl.minimarket.pos.auth.exception.UserNotFoundException;
import cl.minimarket.pos.auth.model.Role;
import cl.minimarket.pos.auth.model.User;
import cl.minimarket.pos.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<UserResponse> findAll() {
        List<UserResponse> users = userRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
        log.info("Listado de usuarios consultado total={}", users.size());
        return users;
    }

    @Transactional(readOnly = true)
    public UserResponse findById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException("Usuario no encontrado con id: " + id));
        return toResponse(user);
    }

    @Transactional(readOnly = true)
    public List<UserResponse> findActiveByRole(Role role) {
        return userRepository.findByActiveTrueAndRoleOrderByIdAsc(role).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public long count() {
        return userRepository.count();
    }

    private UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getUsername(),
                user.getFullName(),
                user.getRole(),
                user.getActive(),
                user.getCreatedAt()
        );
    }
}
