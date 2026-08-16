package kz.portfolio.payflow.auth;

import kz.portfolio.payflow.common.ConflictException;
import kz.portfolio.payflow.security.AuthenticatedUser;
import kz.portfolio.payflow.security.JwtService;
import kz.portfolio.payflow.user.AppUser;
import kz.portfolio.payflow.user.Role;
import kz.portfolio.payflow.user.UserRepository;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmailIgnoreCase(request.email())) {
            throw new ConflictException("EMAIL_ALREADY_EXISTS", "Пользователь с таким email уже существует");
        }
        AppUser saved = userRepository.save(new AppUser(
                request.email().trim(),
                passwordEncoder.encode(request.password()),
                request.fullName().trim(),
                Role.CLIENT));
        return response(AuthenticatedUser.from(saved));
    }

    public AuthResponse login(LoginRequest request) {
        var authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email().trim(), request.password()));
        return response((AuthenticatedUser) authentication.getPrincipal());
    }

    private AuthResponse response(AuthenticatedUser user) {
        return new AuthResponse(
                jwtService.generate(user),
                "Bearer",
                jwtService.expirationSeconds(),
                user.id(),
                user.role().name());
    }
}
