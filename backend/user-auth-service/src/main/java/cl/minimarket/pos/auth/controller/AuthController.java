package cl.minimarket.pos.auth.controller;

import cl.minimarket.pos.auth.dto.AuthResponse;
import cl.minimarket.pos.auth.dto.LoginRequest;
import cl.minimarket.pos.auth.dto.RegisterRequest;
import cl.minimarket.pos.auth.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.hateoas.EntityModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "Autenticación", description = "Registro y login con emisión de JWT")
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    @Operation(summary = "Registrar usuario cajero", description = "Crea un nuevo usuario con rol CASHIER y devuelve un JWT.")
    public ResponseEntity<EntityModel<AuthResponse>> register(@Valid @RequestBody RegisterRequest request) {
        AuthResponse response = authService.register(request);
        EntityModel<AuthResponse> model = EntityModel.of(
                response,
                linkTo(methodOn(AuthController.class).register(null)).withSelfRel(),
                linkTo(methodOn(AuthController.class).login(null)).withRel("login"),
                linkTo(methodOn(UserController.class).findById(response.userId())).withRel("profile")
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(model);
    }

    @PostMapping("/login")
    @Operation(summary = "Iniciar sesión", description = "Valida credenciales y devuelve un token JWT firmado con HS256.")
    public ResponseEntity<EntityModel<AuthResponse>> login(@Valid @RequestBody LoginRequest request) {
        AuthResponse response = authService.login(request);
        EntityModel<AuthResponse> model = EntityModel.of(
                response,
                linkTo(methodOn(AuthController.class).login(null)).withSelfRel(),
                linkTo(methodOn(AuthController.class).register(null)).withRel("register"),
                linkTo(methodOn(UserController.class).findById(response.userId())).withRel("profile")
        );
        return ResponseEntity.ok(model);
    }
}
