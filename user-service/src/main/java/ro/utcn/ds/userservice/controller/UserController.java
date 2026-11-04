package ro.utcn.ds.userservice.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import ro.utcn.ds.userservice.dto.request.UpdateProfileRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;
import ro.utcn.ds.userservice.api.UserApi;
import ro.utcn.ds.userservice.dto.request.CreateUserRequest;
import ro.utcn.ds.userservice.dto.request.UpdateUserRequest;
import ro.utcn.ds.userservice.dto.response.PageResponse;
import ro.utcn.ds.userservice.dto.response.UserResponse;
import ro.utcn.ds.userservice.service.UserService;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class UserController implements UserApi {

    private final UserService userService;

    @Override
    @PreAuthorize("hasAnyRole('ADMIN', 'CLIENT')")
    public ResponseEntity<UserResponse> getCurrentProfile(Authentication authentication) {
        return ResponseEntity.ok(userService.getUser(UUID.fromString(authentication.getName())));
    }

    @Override
    @PreAuthorize("hasAnyRole('ADMIN', 'CLIENT')")
    public ResponseEntity<UserResponse> updateCurrentProfile(UpdateProfileRequest request, Authentication authentication) {
        return ResponseEntity.ok(userService.updateProfile(UUID.fromString(authentication.getName()), request));
    }

    @Override
    @PreAuthorize("hasRole('ADMIN') or (hasRole('SERVICE') and #request.role().name() == 'CLIENT')")
    public ResponseEntity<UserResponse> createUser(CreateUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(userService.createUser(request));
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PageResponse<UserResponse>> getUsers(String search, Pageable pageable) {
        return ResponseEntity.ok(userService.getUsers(search, pageable));
    }

    @Override
    @PreAuthorize("hasAnyRole('ADMIN', 'SERVICE') or #id.toString() == authentication.name")
    public ResponseEntity<UserResponse> getUser(UUID id) {
        return ResponseEntity.ok(userService.getUser(id));
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponse> updateUser(UUID id, UpdateUserRequest request) {
        return ResponseEntity.ok(userService.updateUser(id, request));
    }

    @Override
    @PreAuthorize("hasAnyRole('ADMIN', 'SERVICE')")
    public ResponseEntity<Void> deleteUser(UUID id) {
        userService.deleteUser(id);

        return ResponseEntity.noContent().build();
    }

    @Override
    @PreAuthorize("hasRole('SERVICE')")
    public ResponseEntity<UserResponse> getUserByUsername(String username) {
        return ResponseEntity.ok(userService.getUserByUsername(username));
    }

    @Override
    @PreAuthorize("hasRole('SERVICE')")
    public ResponseEntity<UserResponse> getUserByEmail(String email) {
        return ResponseEntity.ok(userService.getUserByEmail(email));
    }
}
