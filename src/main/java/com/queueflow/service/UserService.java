package com.queueflow.service;

import com.queueflow.dto.RegisterRequest;
import com.queueflow.entity.User;
import com.queueflow.enums.Role;
import com.queueflow.exception.AppException;
import com.queueflow.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public User register(RegisterRequest request) {
        if (userRepository.existsByUsername(request.username())) {
            throw new AppException("Username '" + request.username() + "' is already taken.");
        }
        User user = User.builder()
                .fullName(request.fullName().trim())
                .username(request.username().trim())
                .password(passwordEncoder.encode(request.password()))
                .phone(request.phone() == null ? null : request.phone().trim())
                .role(Role.USER) // public registration always gets USER role
                .active(true)
                .build();
        return userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public User findByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new AppException("User not found: " + username));
    }
}
