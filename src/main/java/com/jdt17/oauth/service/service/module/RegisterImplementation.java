package com.jdt17.oauth.service.service.module;

import com.jdt17.oauth.service.components.runtime.exception.CoreThrowHandler;
import com.jdt17.oauth.service.data.module.UserDTO;
import com.jdt17.oauth.service.data.request.OauthRegisterRequest;
import com.jdt17.oauth.service.data.request.RequestWrapperDTO;
import com.jdt17.oauth.service.data.response.RestApiError;
import com.jdt17.oauth.service.data.response.RestApiResponse;
import com.jdt17.oauth.service.data.response.module.OauthRegisterResponse;
import com.jdt17.oauth.service.service.repository.OauthRepository;
import com.jdt17.oauth.service.service.utility.OauthJWTUtility;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class RegisterImplementation implements RegisterInterface {
    private static final int ATT_ACCESS_TTL_SECONDS = 90;

    private final RedisTemplate<String, Object> redisTemplate;

    private final OauthJWTUtility oauthJWTUtility;

    private final OauthRepository oauthRepository;

    private final BCryptPasswordEncoder passwordEncoder;

    private final MessageSource messageSource;


    @Override
    public RestApiResponse<OauthRegisterResponse> register(RequestWrapperDTO<OauthRegisterRequest> requestWrapperDTO) throws CoreThrowHandler {

        OauthRegisterResponse oauthRegisterResponse = new OauthRegisterResponse();

        OauthRegisterRequest request = requestWrapperDTO.getRequest();
        if (oauthRepository.existsByUsersEmail(request.getOauthRegisterRequestEmail())) {
            throw new CoreThrowHandler(RestApiError.EMAIL_ALREADY_EXISTS, messageSource);
        }
        String hashedPassword = passwordEncoder.encode(request.getOauthRegisterRequestPassword());
        UserDTO newUser = UserDTO.builder()
                .usersEmail(request.getOauthRegisterRequestEmail())
                .usersCredentials(hashedPassword)
                .usersFullname(request.getOauthRegisterRequestFullName())
                .usersStatus(true)
                .usersCreatedDate(LocalDateTime.now())
                .usersUpdatedDate(LocalDateTime.now())
                .build();

        UserDTO savedUser = oauthRepository.save(newUser);

        log.info("[RegisterImplementation:REGISTER] New user registered: {}", savedUser.getUsersEmail());
        String jwt = oauthJWTUtility.generateOAUTHToken(savedUser, ATT_ACCESS_TTL_SECONDS, requestWrapperDTO.getRequestRemoteIp());

        oauthRegisterResponse.setAuthToken(jwt);
        oauthRegisterResponse.setUsersFullName(savedUser.getUsersFullname());

        return RestApiResponse.<OauthRegisterResponse>builder()
                .restApiResponseHttpCode(HttpStatus.OK.value())
                .restApiResponseResult(oauthRegisterResponse)
                .restApiResponseMessage("REGISTRATION SUCCESSFUL")
                .build();
    }
}
