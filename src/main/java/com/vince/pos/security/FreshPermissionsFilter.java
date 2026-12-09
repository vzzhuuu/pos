package com.vince.pos.security;

import com.vince.pos.identity.CustomUserDetails;
import com.vince.pos.identity.CustomUserDetailsService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

// The session remembers WHO is signed in, but what they may do is read afresh from the database on every
// request. So editing a role, or removing a user, takes effect on their very next click, not at next login.
public class FreshPermissionsFilter extends OncePerRequestFilter {

    private final CustomUserDetailsService userDetailsService;

    public FreshPermissionsFilter(CustomUserDetailsService userDetailsService) {
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        Authentication current = SecurityContextHolder.getContext().getAuthentication();
        if (current != null && current.isAuthenticated() && current.getPrincipal() instanceof CustomUserDetails) {
            try {
                UserDetails fresh = userDetailsService.loadUserByUsername(current.getName());
                if (fresh.isEnabled()) {
                    SecurityContextHolder.getContext().setAuthentication(
                            UsernamePasswordAuthenticationToken.authenticated(fresh, null, fresh.getAuthorities()));
                } else {
                    endSession(request);   // deactivated while signed in
                }
            } catch (UsernameNotFoundException accountGone) {
                endSession(request);       // deleted while signed in
            }
        }
        chain.doFilter(request, response);
    }

    private void endSession(HttpServletRequest request) {
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
    }
}