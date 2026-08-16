package kz.portfolio.payflow.config;

import kz.portfolio.payflow.user.AppUser;
import kz.portfolio.payflow.user.Role;
import kz.portfolio.payflow.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminInitializer.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;

    public AdminInitializer(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${payflow.admin.email:}") String email,
            @Value("${payflow.admin.password:}") String password) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (email.isBlank()) {
            return;
        }
        if (password.length() < 8) {
            throw new IllegalStateException("ADMIN_PASSWORD must contain at least 8 characters");
        }
        if (!userRepository.existsByEmailIgnoreCase(email)) {
            userRepository.save(new AppUser(
                    email.trim(), passwordEncoder.encode(password), "PayFlow Administrator", Role.ADMIN));
            log.info("Demo administrator {} created", email);
        }
    }
}
