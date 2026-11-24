package com.vince.pos.identity;

import com.vince.pos.shared.exception.ValidationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class CurrentUserService {

    private final UserRepository userRepository;

    public CurrentUserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    // The user making this request, looked up from the session. Refuses if there is none
    // (not logged in, or the account was deleted while the session was still alive).
    public User require() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            throw new ValidationException("You must be logged in");
        }
        return userRepository.findByUsername(auth.getName())
                .orElseThrow(() -> new ValidationException("You must be logged in"));
    }
}