package com.novelrealm.module.account.profile;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.novelrealm.module.account.user.UserResponse;
import com.novelrealm.platform.security.TokenService;

/** The signed-in user's own account, whose email is the name of the authentication: no user id is ever in the path. */
@RestController
@RequestMapping("/api/users/me")
class ProfileController {

    private static final String FILE_PART = "file";

    private final ProfileService profileService;
    private final TokenService tokenService;

    ProfileController(ProfileService profileService, TokenService tokenService) {
        this.profileService = profileService;
        this.tokenService = tokenService;
    }

    @GetMapping
    ResponseEntity<UserResponse> me(Authentication authentication) {
        return ResponseEntity.ok(profileService.ownProfile(authentication.getName()));
    }

    @PatchMapping
    ResponseEntity<UserResponse> updateMe(
            @Valid @RequestBody UpdateProfileRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(profileService.updateProfile(authentication.getName(), request));
    }

    /** The other devices are signed out; this one gets a new token, as a sliding renewal would give it. */
    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            Authentication authentication,
            HttpServletResponse response) {
        profileService.changePassword(authentication.getName(), request);
        tokenService.refresh(authentication.getName(), response);
    }

    /** Deletes the account, then signs the client out so that it needs no further call. */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteMe(Authentication authentication, HttpServletResponse response) {
        profileService.deleteAccount(authentication.getName());
        tokenService.revoke(response);
    }

    @PostMapping("/avatar")
    ResponseEntity<UserResponse> uploadAvatar(
            @RequestParam(FILE_PART) MultipartFile file,
            Authentication authentication) {
        return ResponseEntity.ok(profileService.replaceImage(authentication.getName(), ProfileImageKind.AVATAR, file));
    }

    @DeleteMapping("/avatar")
    ResponseEntity<UserResponse> deleteAvatar(Authentication authentication) {
        return ResponseEntity.ok(profileService.removeImage(authentication.getName(), ProfileImageKind.AVATAR));
    }

    @PostMapping("/banner")
    ResponseEntity<UserResponse> uploadBanner(
            @RequestParam(FILE_PART) MultipartFile file,
            Authentication authentication) {
        return ResponseEntity.ok(profileService.replaceImage(authentication.getName(), ProfileImageKind.BANNER, file));
    }

    @DeleteMapping("/banner")
    ResponseEntity<UserResponse> deleteBanner(Authentication authentication) {
        return ResponseEntity.ok(profileService.removeImage(authentication.getName(), ProfileImageKind.BANNER));
    }
}
