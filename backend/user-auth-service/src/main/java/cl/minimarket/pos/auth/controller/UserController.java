package cl.minimarket.pos.auth.controller;

import cl.minimarket.pos.auth.dto.UserResponse;
import cl.minimarket.pos.auth.model.Role;
import cl.minimarket.pos.auth.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.EntityModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@Tag(name = "Usuarios", description = "Consulta de perfiles y gestión de usuarios")
public class UserController {

    private final UserService userService;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Listar usuarios", description = "Devuelve todos los usuarios registrados (solo ADMIN).")
    public ResponseEntity<CollectionModel<EntityModel<UserResponse>>> findAll() {
        List<EntityModel<UserResponse>> users = userService.findAll().stream()
                .map(this::toModel)
                .toList();
        CollectionModel<EntityModel<UserResponse>> collection = CollectionModel.of(
                users,
                linkTo(methodOn(UserController.class).findAll()).withSelfRel()
        );
        return ResponseEntity.ok(collection);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or authentication.principal.userId == #id")
    @Operation(summary = "Detalle de usuario", description = "Devuelve los datos del usuario (ADMIN o el propio usuario).")
    public ResponseEntity<EntityModel<UserResponse>> findById(@PathVariable Long id) {
        return ResponseEntity.ok(toModel(userService.findById(id)));
    }

    @GetMapping("/active")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Usuarios activos por rol", description = "Filtra usuarios activos según el rol (ADMIN o CASHIER).")
    public ResponseEntity<CollectionModel<EntityModel<UserResponse>>> findActiveByRole(
            @RequestParam(defaultValue = "CASHIER") Role role
    ) {
        List<EntityModel<UserResponse>> users = userService.findActiveByRole(role).stream()
                .map(this::toModel)
                .toList();
        CollectionModel<EntityModel<UserResponse>> collection = CollectionModel.of(
                users,
                linkTo(methodOn(UserController.class).findActiveByRole(role)).withSelfRel(),
                linkTo(methodOn(UserController.class).findAll()).withRel("all-users")
        );
        return ResponseEntity.ok(collection);
    }

    private EntityModel<UserResponse> toModel(UserResponse user) {
        return EntityModel.of(
                user,
                linkTo(methodOn(UserController.class).findById(user.id())).withSelfRel(),
                linkTo(methodOn(UserController.class).findAll()).withRel("users")
        );
    }
}
