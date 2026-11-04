package ro.utcn.ds.userservice.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import ro.utcn.ds.userservice.dto.request.UpdateProfileRequest;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import ro.utcn.ds.userservice.dto.request.CreateUserRequest;
import ro.utcn.ds.userservice.dto.request.UpdateUserRequest;
import ro.utcn.ds.userservice.dto.response.PageResponse;
import ro.utcn.ds.userservice.dto.response.UserResponse;

import java.util.UUID;

@Tag(name = "Users", description = "User profile management operations for administrators")
@RequestMapping("/api/users")
public interface UserApi {

    @Operation(summary = "Get the current user's profile")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Current profile"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    @GetMapping("/me")
    ResponseEntity<UserResponse> getCurrentProfile(@Parameter(hidden = true) Authentication authentication);

    @Operation(summary = "Update the current user's personal details", description = "The authenticated user ID is taken from the JWT. Role and credentials remain unchanged.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Profile updated"),
            @ApiResponse(responseCode = "400", description = "Invalid personal details"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "CSRF validation failed"),
            @ApiResponse(responseCode = "409", description = "Username or email already used")
    })
    @PutMapping("/me")
    ResponseEntity<UserResponse> updateCurrentProfile(@Valid @RequestBody UpdateProfileRequest request,
                                                     @Parameter(hidden = true) Authentication authentication);


    @Operation(summary = "Resolve a profile by email", description = "Internal auth-service operation")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User retrieved successfully"),
            @ApiResponse(responseCode = "404", description = "Email does not exist")
    })
    @GetMapping("/by-email")
    ResponseEntity<UserResponse> getUserByEmail(@RequestParam("email") String email);

    @Operation(summary = "Resolve a profile by username", description = "Internal auth-service operation")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User retrieved successfully"),
            @ApiResponse(responseCode = "404", description = "Username does not exist")
    })
    @GetMapping("/by-username")
    ResponseEntity<UserResponse> getUserByUsername(@RequestParam("username") String username);

    @Operation(
            summary = "Create a user",
            description = """
                    Creates a user profile with the supplied role.
                    Username and email must be unique.
                    The ID and audit timestamps are generated automatically.
                    Authentication credentials are managed separately by Auth Service.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "User created successfully"),
            @ApiResponse(responseCode = "400", description = "Malformed request body or invalid profile fields"),
            @ApiResponse(responseCode = "409", description = "Username or email is already in use"),
            @ApiResponse(responseCode = "415", description = "Unsupported request content type"),
            @ApiResponse(responseCode = "500", description = "Unexpected error while creating the user")
    })
    @PostMapping
    ResponseEntity<UserResponse> createUser(
            @Valid @RequestBody CreateUserRequest request
    );

    @Operation(
            summary = "List users",
            description = """
                    Returns a paginated list of user profiles.
                    Page numbering starts at 0.
                    Default page size is 20; maximum page size is 100.
                    Default sorting is username ascending.
                    Supported sort fields: username, firstName, lastName,
                    email, role.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Users retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Unsupported page size or sort field"),
            @ApiResponse(responseCode = "500", description = "Unexpected error while retrieving users")
    })
    @GetMapping
    ResponseEntity<PageResponse<UserResponse>> getUsers(
            @Parameter(description = "Case-insensitive search by full name, username or email; maximum 100 characters")
            @RequestParam(name = "search", required = false) String search,
            @ParameterObject
            @PageableDefault(size = 20, sort = "username")
            Pageable pageable
    );

    @Operation(
            summary = "Get a user",
            description = "Returns the profile of the user identified by the supplied UUID."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "User ID is not a valid UUID"),
            @ApiResponse(responseCode = "404", description = "No user exists with the supplied ID"),
            @ApiResponse(responseCode = "500", description = "Unexpected error while retrieving the user")
    })
    @GetMapping("/{id}")
    ResponseEntity<UserResponse> getUser(
            @Parameter(description = "User UUID", required = true)
            @PathVariable("id") UUID id
    );

    @Operation(
            summary = "Update a user",
            description = """
                    Replaces the editable profile fields and role.
                    All editable fields must be supplied.
                    Username and email must remain unique.
                    The user's existing username and email are allowed.
                    The ID and creation timestamp remain unchanged.
                    """
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User updated successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid UUID, malformed body or invalid profile fields"),
            @ApiResponse(responseCode = "404", description = "The user to update does not exist"),
            @ApiResponse(responseCode = "409", description = "Username or email belongs to another user"),
            @ApiResponse(responseCode = "415", description = "Unsupported request content type"),
            @ApiResponse(responseCode = "500", description = "Unexpected error while updating the user")
    })
    @PutMapping("/{id}")
    ResponseEntity<UserResponse> updateUser(
            @Parameter(description = "User UUID", required = true)
            @PathVariable("id") UUID id,
            @Valid @RequestBody UpdateUserRequest request
    );

    @Operation(
            summary = "Delete a user",
            description = "Deletes the user profile identified by the supplied UUID."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "User deleted successfully"),
            @ApiResponse(responseCode = "400", description = "User ID is not a valid UUID"),
            @ApiResponse(responseCode = "404", description = "The user to delete does not exist"),
            @ApiResponse(responseCode = "500", description = "Unexpected error while deleting the user")
    })
    @DeleteMapping("/{id}")
    ResponseEntity<Void> deleteUser(
            @Parameter(description = "User UUID", required = true)
            @PathVariable("id") UUID id
    );
}
