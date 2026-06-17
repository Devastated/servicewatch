package ru.ngueu.servicewatch.service;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import ru.ngueu.servicewatch.domain.AppUser;
import ru.ngueu.servicewatch.dto.LoginRequest;
import ru.ngueu.servicewatch.dto.LoginResponse;
import ru.ngueu.servicewatch.exception.NotFoundException;
import ru.ngueu.servicewatch.repository.UserRepository;
import ru.ngueu.servicewatch.security.JwtService;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final JwtService jwtService;

    public AuthService(AuthenticationManager authenticationManager,
                       UserRepository userRepository,
                       JwtService jwtService) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.jwtService = jwtService;
    }

    public LoginResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password()));
        UserDetails principal = (UserDetails) authentication.getPrincipal();
        AppUser user = userRepository.findByUsername(principal.getUsername())
                .orElseThrow(() -> new NotFoundException("Пользователь не найден"));
        String token = jwtService.generateToken(principal);
        return new LoginResponse(token, "Bearer", jwtService.getExpirationSeconds(),
                user.getUsername(), user.getRole().name());
    }
}
