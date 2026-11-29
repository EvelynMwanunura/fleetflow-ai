package com.fleetflow.backend;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class SuperAdminBootstrap implements ApplicationRunner {

    private final Environment environment;
    private final ApplicationUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public SuperAdminBootstrap(
            Environment environment,
            ApplicationUserRepository userRepository,
            PasswordEncoder passwordEncoder) {
        this.environment = environment;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String email = environment.getProperty("FLEETFLOW_SUPER_ADMIN_EMAIL");
        String password = environment.getProperty("FLEETFLOW_SUPER_ADMIN_PASSWORD");
        if (email == null && password == null) {
            return;
        }
        if (email == null || password == null
                || password.length() < 12 || password.length() > 72) {
            throw new IllegalStateException(
                    "Both FLEETFLOW_SUPER_ADMIN_EMAIL and a 12-72 character "
                            + "FLEETFLOW_SUPER_ADMIN_PASSWORD are required.");
        }

        String normalizedEmail = AuthService.normalizeEmail(email);
        if (userRepository.existsByEmail(normalizedEmail)) {
            return;
        }
        userRepository.save(new ApplicationUser(
                null,
                normalizedEmail,
                "FleetFlow Platform Administrator",
                passwordEncoder.encode(password),
                UserRole.SUPER_ADMIN));
    }
}
