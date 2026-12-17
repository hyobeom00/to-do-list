package com.asdf.minilog.security.oauth2;

import com.asdf.minilog.entity.Role;
import com.asdf.minilog.entity.User;
import com.asdf.minilog.repository.UserRepository;
import com.asdf.minilog.security.MinilogGrantedAuthority;
import com.asdf.minilog.security.MinilogUserDetails;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * OAuth2 소셜 로그인 시 제공자(구글·카카오·네이버)로부터 받은 사용자 정보를 Minilog 회원으로 연동하는 서비스.
 *
 * <p>처리 흐름:
 *
 * <ol>
 *   <li>Spring Security가 인가 코드(Authorization Code)를 액세스 토큰으로 교환한 뒤 사용자 정보 API를 호출
 *   <li>{@link OAuth2UserInfoFactory}로 제공자별 상이한 JSON 응답을 {@link OAuth2UserInfo}로 정규화
 *   <li>{@code (provider, providerId)}로 기존 회원을 조회하고, 최초 로그인이라면 {@code ROLE_AUTHOR} 권한으로 자동 회원가입
 *   <li>{@link MinilogUserDetails}({@code UserDetails} + {@code OAuth2User})로 변환해 성공 핸들러에 전달
 * </ol>
 */
@Service
public class CustomOAuth2UserService extends DefaultOAuth2UserService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public CustomOAuth2UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User oAuth2User = fetchOAuth2User(userRequest);
        String registrationId = userRequest.getClientRegistration().getRegistrationId();
        return processOAuth2User(registrationId, oAuth2User.getAttributes());
    }

    // 단위 테스트에서 외부 OAuth2 HTTP 호출 없이 사용자 정보 처리 로직만 검증할 수 있도록 분리
    protected OAuth2User fetchOAuth2User(OAuth2UserRequest userRequest) {
        return super.loadUser(userRequest);
    }

    MinilogUserDetails processOAuth2User(String registrationId, Map<String, Object> attributes) {
        OAuth2UserInfo userInfo = OAuth2UserInfoFactory.of(registrationId, attributes);
        if (userInfo.getProviderId() == null || userInfo.getProviderId().isBlank()) {
            throw new OAuth2AuthenticationException(
                    new OAuth2Error("invalid_user_info"),
                    "OAuth2 제공자로부터 사용자 고유 ID를 받지 못했습니다: " + registrationId);
        }

        User user =
                userRepository
                        .findByProviderAndProviderId(
                                userInfo.getProvider(), userInfo.getProviderId())
                        .orElseGet(() -> registerOAuth2User(userInfo));

        List<GrantedAuthority> authorities =
                user.getRoles().stream()
                        .map(MinilogGrantedAuthority::new)
                        .map(GrantedAuthority.class::cast)
                        .toList();

        return new MinilogUserDetails(
                user.getId(), user.getUsername(), user.getPassword(), authorities, attributes);
    }

    // 최초 소셜 로그인 시 ROLE_AUTHOR 권한으로 자동 가입 (비밀번호는 무작위 UUID로 BCrypt 인코딩)
    private User registerOAuth2User(OAuth2UserInfo userInfo) {
        String username = userInfo.getProvider() + "_" + userInfo.getProviderId();
        User newUser =
                User.builder()
                        .username(username)
                        .password(passwordEncoder.encode(UUID.randomUUID().toString()))
                        .provider(userInfo.getProvider())
                        .providerId(userInfo.getProviderId())
                        .email(userInfo.getEmail())
                        .roles(Set.of(Role.ROLE_AUTHOR))
                        .build();
        return userRepository.save(newUser);
    }
}
