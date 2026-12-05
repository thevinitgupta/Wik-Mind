package com.wikmind.service.auth.handler;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;

import java.io.IOException;

@Component
public class OAuth2AuthenticationFailureHandler
        implements AuthenticationFailureHandler {
    @Value("${LOGIN_FAILURE_URL:http://localhost:3000/login?error=true}")
    private String loginFailureUrl;

    @Override
    public void onAuthenticationFailure(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException exception)
            throws IOException {

        response.sendRedirect(loginFailureUrl);
    }
}
