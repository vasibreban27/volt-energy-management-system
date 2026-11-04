package ro.utcn.ds.userservice.service;

import org.springframework.data.domain.Pageable;
import ro.utcn.ds.userservice.dto.request.CreateUserRequest;
import ro.utcn.ds.userservice.dto.request.UpdateUserRequest;
import ro.utcn.ds.userservice.dto.request.UpdateProfileRequest;
import ro.utcn.ds.userservice.dto.response.PageResponse;
import ro.utcn.ds.userservice.dto.response.UserResponse;
import ro.utcn.ds.userservice.exception.BusinessException;

import java.util.UUID;

/**
 * Provides user profile management operations.
 */
public interface UserService {

    /**
     * Creates a user profile after checking username and email uniqueness.
     * @param request validated user creation data
     * @return the persisted user profile
     * @throws BusinessException if the username or email is already in use
     */
    UserResponse createUser(CreateUserRequest request);

    /**
     * Returns a page of user profiles.
     *
     * @param pageable pagination and sorting configuration
     * @return the requested page and its pagination metadata
     * @throws BusinessException if the page size or sort field is unsupported
     */
    PageResponse<UserResponse> getUsers(String search, Pageable pageable);

    /**
     * Returns the profile of an existing user.
     * @param id the user identifier
     * @return the user profile
     * @throws BusinessException if the user does not exist
     */
    UserResponse getUser(UUID id);

    /**
     * Retrieves a profile for local credential verification by auth-service.
     * @param username the exact username supplied during login
     * @return the existing user profile
     * @throws BusinessException if the username does not exist
     */
    UserResponse getUserByUsername(String username);

    /**
     * Resolves an email without case sensitivity for Google account conflict checks.
     * @param email the email supplied by the verified identity provider
     * @return the existing profile
     * @throws BusinessException if the email does not belong to a profile
     */
    UserResponse getUserByEmail(String email);

    /**
     * Updates an existing user profile.
     * Uniqueness checks exclude the user being updated.
     * @param id      the user identifier
     * @param request validated replacement data for the editable fields
     * @return the updated user profile
     * @throws BusinessException if the user does not exist or a duplicate is found
     */
    UserResponse updateUser(UUID id, UpdateUserRequest request);

    UserResponse updateProfile(UUID id, UpdateProfileRequest request);

    /**
     * Deletes an existing user profile.
     * @param id the user identifier
     * @throws BusinessException if the user does not exist
     */
    void deleteUser(UUID id);
}
