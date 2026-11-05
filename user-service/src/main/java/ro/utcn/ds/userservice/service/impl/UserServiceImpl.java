package ro.utcn.ds.userservice.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ro.utcn.ds.userservice.domain.User;
import ro.utcn.ds.userservice.dto.request.CreateUserRequest;
import ro.utcn.ds.userservice.dto.request.UpdateUserRequest;
import ro.utcn.ds.userservice.dto.request.UpdateProfileRequest;
import ro.utcn.ds.userservice.dto.response.PageResponse;
import ro.utcn.ds.userservice.dto.response.UserResponse;
import ro.utcn.ds.userservice.exception.BusinessException;
import ro.utcn.ds.userservice.exception.ErrorMessages;
import ro.utcn.ds.userservice.mapper.UserMapper;
import ro.utcn.ds.userservice.repository.UserRepository;
import ro.utcn.ds.userservice.repository.UserSpecifications;
import ro.utcn.ds.userservice.service.UserService;
import ro.utcn.ds.userservice.validation.UserValidator;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final UserValidator userValidator;

    @Override
    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        userValidator.validateUniqueness(
                request.username(),
                request.email(),
                null
        );

        User user = userMapper.toEntity(request);
        User savedUser = userRepository.saveAndFlush(user);

        log.info("Created user with id={}", savedUser.getId());

        return userMapper.toResponse(savedUser);
    }

    @Override
    public PageResponse<UserResponse> getUsers(String search, Pageable pageable) {
        userValidator.validatePageable(pageable);

        log.debug(
                "Retrieving users: page={}, size={}, sort={}",
                pageable.getPageNumber(),
                pageable.getPageSize(),
                pageable.getSort()
        );

        Page<User> users = search == null || search.isBlank()
                ? userRepository.findAll(pageable)
                : userRepository.findAll(UserSpecifications.matching(search), pageable);
        Page<UserResponse> page = users.map(userMapper::toResponse);

        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    @Override
    public UserResponse getUser(UUID id) {
        log.debug("Retrieving user with id={}", id);

        User user = findUserOrThrow(id);

        return userMapper.toResponse(user);
    }

    @Override
    public UserResponse getUserByUsername(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new BusinessException(
                        ErrorMessages.USERNAME_NOT_FOUND, HttpStatus.NOT_FOUND));
        return userMapper.toResponse(user);
    }

    @Override
    public UserResponse getUserByEmail(String email) {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new BusinessException(
                        ErrorMessages.EMAIL_NOT_FOUND, HttpStatus.NOT_FOUND));
        return userMapper.toResponse(user);
    }

    @Override
    @Transactional
    public UserResponse updateUser(UUID id, UpdateUserRequest request) {
        User user = findUserForUpdate(id);

        userValidator.validateUniqueness(
                request.username(),
                request.email(),
                id
        );

        userMapper.updateEntity(request, user);
        User savedUser = userRepository.saveAndFlush(user);

        log.info("Updated user with id={}", id);

        return userMapper.toResponse(savedUser);
    }

    @Override
    @Transactional
    public UserResponse updateProfile(UUID id, UpdateProfileRequest request) {
        User user = findUserForUpdate(id);
        userValidator.validateUniqueness(request.username(), request.email(), id);
        userMapper.updateProfile(request, user);
        return userMapper.toResponse(userRepository.saveAndFlush(user));
    }

    private User findUserForUpdate(UUID id) {
        return userRepository.findByIdForUpdate(id).orElseThrow(() -> new BusinessException(
                ErrorMessages.USER_NOT_FOUND.formatted(id), HttpStatus.NOT_FOUND));
    }

    @Override
    @Transactional
    public void deleteUser(UUID id) {
        userRepository.findByIdForUpdate(id).ifPresent(userRepository::delete);
        userRepository.flush();

        log.info("Deleted user with id={}", id);
    }

    private User findUserOrThrow(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new BusinessException(
                        ErrorMessages.USER_NOT_FOUND.formatted(id),
                        HttpStatus.NOT_FOUND
                ));
    }
}
