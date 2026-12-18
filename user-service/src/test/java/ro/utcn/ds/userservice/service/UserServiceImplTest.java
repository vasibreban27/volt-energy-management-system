package ro.utcn.ds.userservice.service;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import ro.utcn.ds.userservice.domain.User;
import ro.utcn.ds.userservice.domain.enums.Role;
import ro.utcn.ds.userservice.dto.request.CreateUserRequest;
import ro.utcn.ds.userservice.dto.request.UpdateUserRequest;
import ro.utcn.ds.userservice.dto.response.PageResponse;
import ro.utcn.ds.userservice.dto.response.UserResponse;
import ro.utcn.ds.userservice.exception.BusinessException;
import ro.utcn.ds.userservice.exception.ErrorMessages;
import ro.utcn.ds.userservice.mapper.UserMapper;
import ro.utcn.ds.userservice.repository.UserRepository;
import ro.utcn.ds.userservice.service.impl.UserServiceImpl;
import ro.utcn.ds.userservice.validation.UserValidator;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    private static final UUID USER_ID = UUID.fromString(
            "11111111-1111-4111-8111-111111111111"
    );

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserMapper userMapper;

    private UserServiceImpl userService;

    @BeforeEach
    void setUp() {
        UserValidator userValidator = new UserValidator(userRepository);

        userService = new UserServiceImpl(
                userRepository,
                userMapper,
                userValidator
        );
    }

    @Test
    void createUserReturnsTheSavedProfile() {
        CreateUserRequest request = createRequest();
        User newUser = user(null);
        User savedUser = user(USER_ID);
        UserResponse expected = response();

        when(userMapper.toEntity(request)).thenReturn(newUser);
        when(userRepository.saveAndFlush(newUser)).thenReturn(savedUser);
        when(userMapper.toResponse(savedUser)).thenReturn(expected);

        UserResponse actual = userService.createUser(request);

        assertThat(actual).isSameAs(expected);
        verify(userRepository).saveAndFlush(newUser);
    }

    @ParameterizedTest(name = "Create rejects duplicate {0}")
    @ValueSource(strings = {"username", "email"})
    void createUserRejectsDuplicateValuesBeforeSaving(String field) {
        CreateUserRequest request = createRequest();
        String expectedMessage;

        if (field.equals("username")) {
            when(userRepository.existsByUsernameIgnoreCase(request.username()))
                    .thenReturn(true);

            expectedMessage = ErrorMessages.USERNAME_ALREADY_EXISTS;
        } else {
            when(userRepository.existsByEmailIgnoreCase(request.email()))
                    .thenReturn(true);

            expectedMessage = ErrorMessages.EMAIL_ALREADY_EXISTS;
        }

        assertBusinessException(
                () -> userService.createUser(request),
                HttpStatus.CONFLICT,
                expectedMessage
        );

        verifyNoInteractions(userMapper);
        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @ParameterizedTest(name = "{0} rejects a missing user")
    @ValueSource(strings = {"get", "update"})
    void missingUserRaisesNotFoundWithoutModifyingData(String operation) {
        if (operation.equals("update")) {
            when(userRepository.findByIdForUpdate(USER_ID)).thenReturn(Optional.empty());
        } else {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());
        }

        ThrowingCallable action = switch (operation) {
            case "get" -> () -> userService.getUser(USER_ID);
            case "update" -> () -> userService.updateUser(
                    USER_ID,
                    updateRequest("new@example.com")
            );
            case "delete" -> () -> userService.deleteUser(USER_ID);
            default -> throw new IllegalArgumentException(operation);
        };

        assertBusinessException(
                action,
                HttpStatus.NOT_FOUND,
                ErrorMessages.USER_NOT_FOUND.formatted(USER_ID)
        );

        verifyNoInteractions(userMapper);
        verify(userRepository, never()).saveAndFlush(any(User.class));
        verify(userRepository, never()).delete(any(User.class));
    }

    @Test
    void deletingMissingProfileIsIdempotent() {
        when(userRepository.findByIdForUpdate(USER_ID)).thenReturn(Optional.empty());
        userService.deleteUser(USER_ID);
        verify(userRepository, never()).delete(any(User.class));
    }

    @Test
    void updateRejectsAnotherUsersEmailBeforeChangingTheEntity() {
        User existing = user(USER_ID);
        UpdateUserRequest request = updateRequest("taken@example.com");

        when(userRepository.findByIdForUpdate(USER_ID))
                .thenReturn(Optional.of(existing));

        when(userRepository.existsByEmailIgnoreCaseAndIdNot(request.email(), USER_ID))
                .thenReturn(true);

        assertBusinessException(
                () -> userService.updateUser(USER_ID, request),
                HttpStatus.CONFLICT,
                ErrorMessages.EMAIL_ALREADY_EXISTS
        );

        assertThat(existing.getFirstName()).isEqualTo("Vasile");
        assertThat(existing.getEmail()).isEqualTo("vasile@example.com");

        verify(userRepository).existsByUsernameIgnoreCaseAndIdNot(
                request.username(),
                USER_ID
        );

        verifyNoInteractions(userMapper);
        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void getUsersPreservesPageContentAndMetadata() {
        PageRequest pageable = PageRequest.of(
                1,
                2,
                Sort.by("username")
        );

        User existing = user(USER_ID);
        UserResponse expected = response();

        when(userRepository.findAll(pageable)).thenReturn(
                new PageImpl<>(List.of(existing), pageable, 3)
        );

        when(userMapper.toResponse(existing)).thenReturn(expected);

        PageResponse<UserResponse> actual = userService.getUsers(null, pageable);

        assertThat(actual.content()).containsExactly(expected);
        assertThat(actual.page()).isEqualTo(1);
        assertThat(actual.size()).isEqualTo(2);
        assertThat(actual.totalElements()).isEqualTo(3L);
        assertThat(actual.totalPages()).isEqualTo(2);
    }

    private void assertBusinessException(
            ThrowingCallable action,
            HttpStatus status,
            String message
    ) {
        assertThatThrownBy(action)
                .isInstanceOfSatisfying(
                        BusinessException.class,
                        exception -> assertThat(exception.getStatus())
                                .isEqualTo(status)
                )
                .hasMessage(message);
    }

    private CreateUserRequest createRequest() {
        return new CreateUserRequest(
                "vasile",
                "Vasile",
                "Breban",
                "vasile@example.com",
                Role.CLIENT
        );
    }

    private UpdateUserRequest updateRequest(String email) {
        return new UpdateUserRequest(
                "vasile",
                "Changed",
                "Breban",
                email,
                Role.CLIENT
        );
    }

    private UserResponse response() {
        return mock(UserResponse.class);
    }

    private User user(UUID id) {
        User user = new User();
        user.setId(id);
        user.setUsername("vasile");
        user.setFirstName("Vasile");
        user.setLastName("Breban");
        user.setEmail("vasile@example.com");
        user.setRole(Role.CLIENT);

        return user;
    }
}
