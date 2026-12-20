package com.asdf.minilog.security;

import com.asdf.minilog.service.RefreshTokenService;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtRequestFilter extends OncePerRequestFilter {
    private static final Logger logger = LoggerFactory.getLogger(JwtRequestFilter.class);

    private final UserDetailsService jwtUserDetailsService;
    private final JwtUtil jwtTokenUtil;
    private final ObjectProvider<RefreshTokenService> refreshTokenServiceProvider;

    @Autowired
    public JwtRequestFilter(
            UserDetailsService jwtUserDetailsService,
            JwtUtil jwtTokenUtil,
            ObjectProvider<RefreshTokenService> refreshTokenServiceProvider) {
        this.jwtUserDetailsService = jwtUserDetailsService;
        this.jwtTokenUtil = jwtTokenUtil;
        this.refreshTokenServiceProvider = refreshTokenServiceProvider;
    }

    @Override
    protected void doFilterInternal(
            jakarta.servlet.http.HttpServletRequest request,
            jakarta.servlet.http.HttpServletResponse response,
            jakarta.servlet.FilterChain filterChain)
            throws jakarta.servlet.ServletException, IOException {
        String requestTokenHeader = request.getHeader("Authorization");
        String username = null;
        String tokenId = null;
        String jwt = null;

        if (requestTokenHeader != null && requestTokenHeader.startsWith("Bearer ")) {
            jwt = requestTokenHeader.substring(7);
            try {
                username = jwtTokenUtil.getUsernameFromToken(jwt);
                tokenId = jwtTokenUtil.getTokenIdFromToken(jwt);
            } catch (ExpiredJwtException e) {
                logger.warn("JWT has expired: {}", e.getMessage());
            } catch (JwtException | IllegalArgumentException e) {
                logger.warn("Invalid JWT token: {}", e.getMessage());
            }
        }

        if (username != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            RefreshTokenService refreshTokenService =
                    refreshTokenServiceProvider != null
                            ? refreshTokenServiceProvider.getIfAvailable()
                            : null;
            if (refreshTokenService != null && refreshTokenService.isAccessTokenRevoked(tokenId)) {
                logger.warn("Rejected revoked JWT tokenId={}", tokenId);
            } else {
                try {
                    UserDetails userDetails =
                            this.jwtUserDetailsService.loadUserByUsername(username);

                    if (jwtTokenUtil.validateToken(jwt, userDetails)) {
                        UsernamePasswordAuthenticationToken usernamePasswordAuthenticationToken =
                                new UsernamePasswordAuthenticationToken(
                                        userDetails, null, userDetails.getAuthorities());

                        usernamePasswordAuthenticationToken.setDetails(
                                new WebAuthenticationDetailsSource().buildDetails(request));

                        SecurityContextHolder.getContext()
                                .setAuthentication(usernamePasswordAuthenticationToken);
                    } else {
                        logger.warn("JWT is not valid");
                    }
                } catch (UsernameNotFoundException | JwtException | IllegalArgumentException e) {
                    logger.warn("JWT authentication failed: {}", e.getMessage());
                }
            }
        }
        filterChain.doFilter(request, response);
    }
}
