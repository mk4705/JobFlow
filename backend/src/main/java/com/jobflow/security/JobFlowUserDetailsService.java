package com.jobflow.security;

import com.jobflow.model.User;
import com.jobflow.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * Loads authenticated JobFlow users from PostgreSQL by email address.
 */
@Service
public class JobFlowUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public JobFlowUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + email));
        return new JobFlowUserPrincipal(user);
    }
}
