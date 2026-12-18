package ro.utcn.ds.authservice.service.impl;

import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ro.utcn.ds.authservice.client.UserServiceClient;
import ro.utcn.ds.authservice.domain.AuthAccount;
import ro.utcn.ds.authservice.domain.enums.Role;
import ro.utcn.ds.authservice.dto.request.CreateUserProfileRequest;
import ro.utcn.ds.authservice.dto.response.UserProfileResponse;
import ro.utcn.ds.authservice.exception.BusinessException;
import ro.utcn.ds.authservice.exception.ErrorMessages;
import ro.utcn.ds.authservice.helper.AuthHelper;
import ro.utcn.ds.authservice.mapper.AuthMapper;
import ro.utcn.ds.authservice.repository.AuthAccountRepository;
import ro.utcn.ds.authservice.service.AuthService;
import ro.utcn.ds.authservice.service.GoogleAuthService;
import ro.utcn.ds.authservice.service.AccountLifecycle;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class GoogleAuthServiceImpl implements GoogleAuthService {

    private final AuthAccountRepository accountRepository;
    private final UserServiceClient userServiceClient;
    private final AuthService authService;
    private final AuthHelper authHelper;
    private final AuthMapper authMapper;
    private final Validator validator;
    private final AccountLifecycle lifecycle;

    @Override
    @Transactional
    public AuthService.Session login(OidcIdToken idToken) {
        if (!Boolean.TRUE.equals(idToken.getEmailVerified()) || idToken.getEmail() == null
                || idToken.getEmail().isBlank()) {
            throw new BusinessException(ErrorMessages.GOOGLE_EMAIL_NOT_VERIFIED, HttpStatus.UNAUTHORIZED);
        }
        String subject = idToken.getSubject();
        if (subject == null || subject.isBlank() || subject.length() > 255) {
            throw new BusinessException(ErrorMessages.GOOGLE_AUTHENTICATION_FAILED, HttpStatus.UNAUTHORIZED);
        }
        AuthAccount account = accountRepository.findByGoogleSubject(subject).orElse(null);
        if (account != null) {
            if (!account.isEnabled()) {
                throw new BusinessException(ErrorMessages.UNAUTHORIZED, HttpStatus.UNAUTHORIZED);
            }
            return authService.issueTokens(authHelper.getExistingProfile(account.getUserId()));
        }
        if (userServiceClient.findByEmail(idToken.getEmail()) != null) {
            throw new BusinessException(ErrorMessages.GOOGLE_EMAIL_CONFLICT, HttpStatus.CONFLICT);
        }
        return register(idToken);
    }

    private AuthService.Session register(OidcIdToken idToken) {
        CreateUserProfileRequest request = new CreateUserProfileRequest(
                "google_" + UUID.randomUUID(), idToken.getGivenName(), idToken.getFamilyName(),
                idToken.getEmail(), Role.CLIENT);
        if (!validator.validate(request).isEmpty()) {
            throw new BusinessException(ErrorMessages.GOOGLE_PROFILE_INCOMPLETE, HttpStatus.BAD_REQUEST);
        }
        UserProfileResponse profile = userServiceClient.createUser(request);
        try {
            lifecycle.requireCreatable(profile.id());
            accountRepository.saveAndFlush(authMapper.toGoogleAuthAccount(profile.id(), idToken.getSubject()));
            return authService.issueTokens(profile);
        } catch (RuntimeException exception) {
            try {
                userServiceClient.deleteUser(profile.id());
            } catch (RuntimeException cleanupException) {
                log.error("Google registration profile cleanup failed: userId={}", profile.id());
            }
            throw exception;
        }
    }
}
