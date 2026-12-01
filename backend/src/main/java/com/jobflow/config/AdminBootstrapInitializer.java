package com.jobflow.config;

import com.jobflow.model.User;
import com.jobflow.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Bootstraps the initial administrator account from environment variables
 * ({@code JOBFLOW_ADMIN_EMAIL}, {@code JOBFLOW_ADMIN_NAME}, {@code JOBFLOW_ADMIN_PASSWORD})
 * if the user does not already exist.
 */
@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class AdminBootstrapInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapInitializer.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JobFlowProperties properties;

    public AdminBootstrapInitializer(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JobFlowProperties properties) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        String email = properties.getAdmin().getEmail();
        String password = properties.getAdmin().getPassword();
        String fullName = properties.getAdmin().getFullName();

        if (email == null || email.isBlank()) {
            return;
        }
        if (userRepository.findByEmailIgnoreCase(email).isPresent()) {
            return;
        }
        if (password == null || password.isBlank()) {
            log.warn("No JOBFLOW_ADMIN_PASSWORD configured and admin '{}' does not exist yet. "
                    + "Set JOBFLOW_ADMIN_PASSWORD in your environment to create the admin account.", email);
            return;
        }

        User admin = new User();
        admin.setEmail(email.trim().toLowerCase());
        admin.setFullName(fullName != null && !fullName.isBlank() ? fullName.trim() : "JobFlow Admin");
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setRole("ADMIN");
        userRepository.save(admin);

        log.info("Bootstrapped administrator user '{}'", admin.getEmail());
    }
}
