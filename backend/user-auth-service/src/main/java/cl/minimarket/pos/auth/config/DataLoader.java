package cl.minimarket.pos.auth.config;

import cl.minimarket.pos.auth.model.Role;
import cl.minimarket.pos.auth.model.User;
import cl.minimarket.pos.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.datafaker.Faker;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Slf4j
@Component
@Profile("dev")
@RequiredArgsConstructor
public class DataLoader implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        if (userRepository.count() > 2) {
            log.info("DataLoader omitido: ya existen {} usuarios en la base de datos", userRepository.count());
            return;
        }

        Faker faker = new Faker(Locale.of("es", "CL"));
        String encodedPassword = passwordEncoder.encode("cajero123");
        int created = 0;

        for (int i = 1; i <= 10; i++) {
            String email = "cajero.dev" + i + "@minimarket.cl";
            String username = "cajero_dev_" + i;
            if (!userRepository.existsByEmailIgnoreCase(email) && !userRepository.existsByUsernameIgnoreCase(username)) {
                User user = User.builder()
                        .email(email)
                        .username(username)
                        .passwordHash(encodedPassword)
                        .fullName(faker.name().fullName())
                        .role(Role.CASHIER)
                        .active(true)
                        .build();
                userRepository.save(user);
                created++;
            }
        }
        log.info("DataLoader (perfil dev) generó {} usuarios CASHIER de prueba", created);
    }
}
