package com.novelrealm.module.account.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;

import com.novelrealm.module.account.user.UserResponse;
import com.novelrealm.platform.security.TokenService;

/** The public endpoints of the API: no token is needed to reach them, hence no security requirement in the contract. */
@RestController
@RequestMapping("/api/auth")
@SecurityRequirements
class AuthController {

    private final RegistrationService registrationService;
    private final AuthenticationService authenticationService;
    private final TokenService tokenService;

    AuthController(
            RegistrationService registrationService,
            AuthenticationService authenticationService,
            TokenService tokenService) {
        this.registrationService = registrationService;
        this.authenticationService = authenticationService;
        this.tokenService = tokenService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    UserResponse register(@Valid @RequestBody RegisterRequest request, HttpServletRequest httpRequest) {
        return registrationService.register(request, httpRequest);
    }

    /** Sets the token cookie for the web client and returns the token in the body for the mobile client. */
    @PostMapping("/login")
    ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse response) {
        return ResponseEntity.ok(authenticationService.login(request, httpRequest, response));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(HttpServletResponse response) {
        tokenService.revoke(response);
    }
}
