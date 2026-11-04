package ro.utcn.ds.authservice.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;
import ro.utcn.ds.authservice.dto.request.CreateUserProfileRequest;
import ro.utcn.ds.authservice.dto.response.UserProfileResponse;
import ro.utcn.ds.authservice.domain.AuthAccount;
import ro.utcn.ds.authservice.dto.request.RegisterRequest;
import ro.utcn.ds.authservice.dto.request.CreateAccountRequest;
import ro.utcn.ds.authservice.dto.response.AuthUserResponse;

import java.util.UUID;

@Mapper(
        componentModel = MappingConstants.ComponentModel.SPRING,
        unmappedTargetPolicy = ReportingPolicy.ERROR
)
public interface AuthMapper {

    CreateUserProfileRequest toCreateUserProfileRequest(CreateAccountRequest request);

    @Mapping(target = "role", constant = "CLIENT")
    CreateUserProfileRequest toCreateUserProfileRequest(RegisterRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userId", source = "userId")
    @Mapping(target = "passwordHash", source = "passwordHash")
    @Mapping(target = "googleSubject", ignore = true)
    @Mapping(target = "enabled", constant = "true")
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    AuthAccount toLocalAuthAccount(UUID userId, String passwordHash);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "userId", source = "userId")
    @Mapping(target = "passwordHash", ignore = true)
    @Mapping(target = "googleSubject", source = "googleSubject")
    @Mapping(target = "enabled", constant = "true")
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    AuthAccount toGoogleAuthAccount(UUID userId, String googleSubject);

    AuthUserResponse toAuthUserResponse(UserProfileResponse profile);
}
