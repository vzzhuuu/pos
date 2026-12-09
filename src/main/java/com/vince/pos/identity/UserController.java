package com.vince.pos.identity;

import com.vince.pos.security.LoginThrottle;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.core.AuthenticationException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import com.vince.pos.shared.exception.ValidationException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final UserService userService;
    private final AuthenticationManager authenticationManager;
    private final LoginThrottle loginThrottle;

    public UserController(UserService userService, AuthenticationManager authenticationManager,
                          LoginThrottle loginThrottle) {
        this.userService = userService;
        this.authenticationManager = authenticationManager;
        this.loginThrottle = loginThrottle;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('MANAGE_USERS')")
    public List<User> getAll() {
        return userService.getAll();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('MANAGE_USERS')")
    public User getById(@PathVariable Long id) {
        return userService.getById(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('MANAGE_USERS')")
    public User post(@RequestBody User user) {
        return userService.create(user);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('MANAGE_USERS')")
    public User put(@PathVariable Long id, @RequestBody User user) {
        return userService.update(id, user);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('MANAGE_USERS')")
    public void delete(@PathVariable Long id) {
        userService.delete(id);
    }

    @PutMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('MANAGE_USERS')")
    public User deactivate(@PathVariable Long id) {
        return userService.setActive(id, false);
    }

    @PutMapping("/{id}/reactivate")
    @PreAuthorize("hasAuthority('MANAGE_USERS')")
    public User reactivate(@PathVariable Long id) {
        return userService.setActive(id, true);
    }

    @PostMapping("/login")
    public User login(@RequestBody Map<String, String> credentials, HttpServletRequest request, HttpServletResponse response) {
        String username = credentials.get("username");
        // Count failures per username AND computer, so someone else's wrong guesses can't lock the real user out
        String throttleKey = username + "@" + request.getRemoteAddr();
        if (loginThrottle.isLocked(throttleKey)) {
            throw new ValidationException("Too many failed logins. Try again in a few minutes");
        }

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(username, credentials.get("password")));
        } catch (AuthenticationException e) {
            loginThrottle.recordFailure(throttleKey);
            throw e;
        }
        loginThrottle.recordSuccess(throttleKey);

        // Start a fresh session id at login, so a session id planted beforehand is useless
        if (request.getSession(false) != null) {
            request.changeSessionId();
        }

        SecurityContextHolder.getContext().setAuthentication(authentication);

        SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();
        securityContextRepository.saveContext(SecurityContextHolder.getContext(), request, response);

        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
        return userDetails.getUser();
    }
}
