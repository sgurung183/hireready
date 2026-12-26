package com.hireready.hireready.service;

import com.hireready.hireready.dto.request.LoginRequest;
import com.hireready.hireready.dto.request.RegisterRequest;
import com.hireready.hireready.dto.response.AuthResponse;
import com.hireready.hireready.entity.Role;
import com.hireready.hireready.entity.User;
import com.hireready.hireready.entity.VisaStatus;
import com.hireready.hireready.exception.DuplicateEmailException;
import com.hireready.hireready.exception.InvalidCredentialsException;
import com.hireready.hireready.exception.InvalidRequestException;
import com.hireready.hireready.repository.UserRepository;
import com.hireready.hireready.security.JwtUtil;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;

@Service
public class AuthService {

    private final UserRepository userRepository; // to save user to the repo
    private final PasswordEncoder passwordEncoder; //to encode the password
    private final JwtUtil jwtUtil; //to generate a token
    private final String unknownUserPassword; //compared against when the email has no account

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtUtil jwtUtil) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.unknownUserPassword = passwordEncoder.encode("no account has this password");
    }

    public AuthResponse register(RegisterRequest request) {
        // BCrypt can only hash 72 bytes, which is fewer than 72 characters for accented letters or emoji
        if (request.getPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new InvalidRequestException("password: must be at most 72 bytes long");
        }
        String email = normalize(request.getEmail());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateEmailException("Email already registered");
        }
        //mapping the DTO to the user object
        User newUser = User.builder()
                .fullName(request.getFullName())
                .email(email)
                .password(passwordEncoder.encode(request.getPassword()))
                .visaStatus(request.getVisaStatus())
                .role(Role.USER)
                .build();
        try {
            userRepository.save(newUser); //save the user in the db
        } catch (DataIntegrityViolationException e) {
            // someone registered the same email between our check and this save
            throw new DuplicateEmailException("Email already registered");
        }
        String userToken = jwtUtil.generateToken(newUser.getEmail()); //generate the token for the new user
        //creating the response DTO
        return AuthResponse.builder()
                .fullName(newUser.getFullName())
                .email(newUser.getEmail())
                .token(userToken)
                .visaStatus(newUser.getVisaStatus())
                .build();
    }
    public AuthResponse login(LoginRequest request) {

        // accounts created before emails were lowercased may still be stored exactly as typed
        Optional<User> found = userRepository.findByEmail(request.getEmail())
                .or(() -> userRepository.findByEmail(normalize(request.getEmail())));
        //we match the request password and the encoded password which is saved in the db
        //in the db you do not store the raw password
        //an unknown email gets the same answer, after the same work, so nobody can tell which emails have accounts
        String storedPassword = found.map(User::getPassword).orElse(unknownUserPassword);
        boolean passwordMatches = passwordEncoder.matches(request.getPassword(), storedPassword);
        if (found.isEmpty() || !passwordMatches) {
            throw new InvalidCredentialsException("Invalid email or password");
        }
        User user = found.get();
        String token = jwtUtil.generateToken(user.getEmail());
        return AuthResponse.builder()
                .token(token)
                .email(user.getEmail())
                .fullName(user.getFullName())
                .visaStatus(user.getVisaStatus())
                .build();
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
