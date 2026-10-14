package ro.utcn.ds.userservice.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
    public ResponseEntity<UserResponse> createUser(CreateUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(userService.createUser(request));
    }

    @Override
    public ResponseEntity<PageResponse<UserResponse>> getUsers(Pageable pageable) {
        return ResponseEntity.ok(userService.getUsers(pageable));
    }

    @Override
    public ResponseEntity<UserResponse> getUser(UUID id) {
        return ResponseEntity.ok(userService.getUser(id));
    }

    @Override
    public ResponseEntity<UserResponse> updateUser(UUID id, UpdateUserRequest request) {
        return ResponseEntity.ok(userService.updateUser(id, request));
    }

    @Override
    public ResponseEntity<Void> deleteUser(UUID id) {
        userService.deleteUser(id);

        return ResponseEntity.noContent().build();
    }
}