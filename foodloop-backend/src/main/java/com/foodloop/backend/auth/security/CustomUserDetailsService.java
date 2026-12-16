package com.foodloop.backend.auth.security;

import com.foodloop.backend.auth.validation.AuthInputNormalizer;
import com.foodloop.backend.user.entity.User;
import com.foodloop.backend.user.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Spring Security UserDetailsService implementation retrieving users by email from PostgreSQL.
 */
@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        String normalizedEmail = AuthInputNormalizer.normalizeEmail(email);
        Optional<User> found = email != null ? userRepository.findByEmail(email) : Optional.empty();
        if (found.isEmpty() && normalizedEmail != null && !normalizedEmail.equals(email)) {
            found = userRepository.findByEmail(normalizedEmail);
        }
        if (found.isEmpty() && normalizedEmail != null) {
            found = userRepository.findFirstByEmailIgnoreCase(normalizedEmail);
        }
        User user = found.orElseThrow(() -> new UsernameNotFoundException("User not found with email"));

        return CustomUserDetails.fromUser(user);
    }
}
