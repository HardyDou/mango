package io.mango.auth.core.service.impl;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.mango.auth.api.enums.AuthCode;
import io.mango.auth.api.enums.ExternalAuthProvider;
import io.mango.auth.api.command.ChangeRequiredPasswordCommand;
import io.mango.auth.api.command.SendAuthCaptchaCommand;
import io.mango.auth.api.command.WecomLoginCommand;
import io.mango.authorization.api.AuthorizationQuery;
import io.mango.authorization.api.IAuthorizationProvider;
import io.mango.auth.api.command.LoginCommand;
import io.mango.auth.api.command.LoginTenantOptionsCommand;
import io.mango.auth.api.spi.LoginTenantProvider;
import io.mango.auth.api.vo.ButtonDisplayRuleVO;
import io.mango.auth.api.vo.LoginTenantVO;
import io.mango.auth.api.vo.LoginVO;
import io.mango.auth.api.vo.WecomLoginConfigVO;
import io.mango.common.result.CommonCode;
import io.mango.common.result.Require;
import io.mango.auth.core.service.IAuthService;
import io.mango.auth.core.service.IAuthProviderConfigService;
import io.mango.auth.core.store.TokenRevocationStore;
import io.mango.auth.core.store.PasswordResetTicketStore;
import io.mango.auth.core.service.WecomLoginClient;
import io.mango.auth.core.service.ExternalAccountLoginService;
import io.mango.identity.api.AuthIdentitySecurityProvider;
import io.mango.identity.api.AuthUserProvider;
import io.mango.identity.api.IdentityUserApi;
import io.mango.identity.api.TenantMemberProvider;
import io.mango.identity.api.query.ExternalIdentityQuery;
import io.mango.identity.api.vo.ExternalIdentityBindingVO;
import io.mango.identity.api.vo.AuthUserVO;
import io.mango.authorization.api.ITokenProvider;
import io.mango.authorization.api.vo.TokenPairVO;
import io.mango.infra.context.api.MangoContextHolder;
import io.mango.infra.context.api.MangoContextSnapshot;
import io.mango.notice.api.NoticeApi;
import io.mango.notice.api.command.NoticeJsonRequest;
import io.mango.notice.api.command.NoticeSendEventCommand;
import io.mango.notice.api.command.NoticeSiteMessageActionCommand;
import io.mango.notice.api.command.NoticeSiteMessageSubjectCommand;
import io.mango.notice.api.command.NoticeSiteMessageTargetCommand;
import io.mango.notice.api.enums.NoticePriority;
import io.mango.notice.api.enums.NoticeSiteMessageActionInteractionType;
import io.mango.notice.api.enums.NoticeSiteMessageTargetType;
import io.mango.auth.core.service.ILoginAdmissionService;
import io.mango.auth.core.support.AuthApiResponseAdapter;
import io.mango.captcha.api.CaptchaApi;
import io.mango.captcha.api.constant.CaptchaType;
import io.mango.captcha.api.dto.CaptchaSendRequest;
import io.mango.authorization.api.vo.AppLoginContextVO;
import io.mango.identity.api.vo.IdentityUserInfoVO;
import io.mango.identity.api.vo.TenantMemberVO;
import io.mango.identity.api.vo.TenantMemberOrgRelationVO;
import io.mango.infra.iplocation.api.IpLocation;
import io.mango.infra.iplocation.api.IpLocationResolver;
import io.mango.system.api.command.RecordLoginLogCommand;
import io.mango.system.api.spi.LoginLogRecorder;
import io.mango.org.api.OrgReferenceProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.lang.Nullable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 认证服务实现。
 * JWT 操作委托给 {@link ITokenProvider}。
 * 登录时通过 {@link IAuthorizationProvider} 加载授权快照。
 *
 * @author Mango
 */
@Slf4j
@Service
@RequiredArgsConstructor
@SuppressFBWarnings(value = {"EI_EXPOSE_REP2", "NP_NULL_ON_SOME_PATH_FROM_RETURN_VALUE"},
        justification = "Dependencies are shared Spring beans and Require.notNull throws before dereference")
public class AuthService implements IAuthService, ExternalAccountLoginService {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final int LOGIN_LOG_TEXT_LIMIT = 100;

    private final AuthUserProvider authUserProvider;
    private final IAuthorizationProvider authorizationProvider;
    private final ITokenProvider tokenService;
    private final PasswordEncoder passwordEncoder;
    private final AuthIdentitySecurityProvider authIdentitySecurityProvider;
    private final PasswordResetTicketStore passwordResetTicketStore;
    private final LoginAttemptTracker loginAttemptTracker;
    private final ObjectProvider<LoginTenantProvider> loginTenantProvider;
    private final ObjectProvider<TenantMemberProvider> tenantMemberProvider;
    private final ObjectProvider<OrgReferenceProvider> orgReferenceProvider;
    private final ObjectProvider<TokenRevocationStore> tokenRevocationStoreProvider;
    private final IdentityUserApi identityUserApi;
    private final WecomLoginClient wecomLoginClient;
    private final IAuthProviderConfigService authProviderConfigService;
    private final NoticeApi noticeApi;
    private final ObjectProvider<CaptchaApi> captchaApiProvider;
    private final ObjectProvider<LoginLogRecorder> loginLogRecorderProvider;
    private final ObjectProvider<IpLocationResolver> ipLocationResolverProvider;
    private final ApplicationEventPublisher eventPublisher;
    /** 无机构归属的账户类型：不要求选择机构与成员。 */
    private static final String CUSTOMER_ACTOR_TYPE = "CUSTOMER_USER";
    /** 演示用注册验证码：功能验证阶段固定值，接入短信/邮件后删除。 */
    private static final String LOGIN_METHOD_PASSWORD = "PASSWORD";
    private static final String LOGIN_METHOD_WECHAT = "WECHAT";
    private static final String DEMO_REGISTER_CAPTCHA = "123456";
    private static final String CUSTOMER_PARTY_TYPE = "CUSTOMER";
    /** 客户账号在身份表中的历史租户列取值。 */
    private static final String CUSTOMER_IDENTITY_TENANT_ID = "default";

    private final ILoginAdmissionService loginAdmissionService;

    @Value("${mango.security.jwt.access-token-validity:7200}")
    private long accessTokenValiditySeconds;

    @Value("${mango.security.jwt.refresh-token-validity:604800}")
    private long refreshTokenValiditySeconds;

    @Override
    public LoginVO login(LoginCommand command) {
        Require.notNull(command, AuthCode.AUTH_REQUEST_INVALID);
        try {
            LoginVO response = doLogin(command);
            recordLoginLog(command, response, true, null, null);
            return response;
        } catch (io.mango.common.exception.BizException exception) {
            if (exception.getCode() == AuthCode.LOGIN_ATTEMPT_LOCKED.getCode()) {
                publishLoginLockedNotice(command);
            }
            recordLoginLog(command, null, false, exception.getMessage(), resolveRejectCode(exception.getCode()));
            return AuthApiResponseAdapter.rethrow(exception);
        }
    }

    private LoginVO doLogin(LoginCommand command) {
        String username = command.getUsername();
        // 0. 准入：应用必须存在、启用且配置了允许的账户类型。
        String appCode = requireAppCode(command.getAppCode());
        List<AppLoginContextVO> admissionContexts = loginAdmissionService.resolveContexts(appCode);
        String requestedActorType = normalize(command.getActorType());
        Require.isTrue(requestedActorType == null
                        || loginAdmissionService.permitsActorType(admissionContexts, requestedActorType),
                AuthCode.AUTH_REQUEST_INVALID, "账户类型不在应用允许范围内");
        String loginAttemptKey = loginAttemptKey(requestedActorType, username);
        Require.isFalse(loginAttemptTracker.isLockedOut(loginAttemptKey), AuthCode.LOGIN_ATTEMPT_LOCKED);

        // 1. 校验账号：只在应用允许的账户类型内定位。
        AuthUserVO user = locateUser(username, requestedActorType, admissionContexts);
        if (user == null) {
            loginAttemptTracker.recordFailedAttempt(loginAttemptKey);
            return Require.fail(AuthCode.LOGIN_ACCOUNT_OR_PASSWORD_INVALID);
        }
        loginAdmissionService.assertAllowed(admissionContexts, user.getActorType());
        loginAdmissionService.assertLoginMethod(appCode, LOGIN_METHOD_PASSWORD);
        command.setAppCode(appCode);
        command.setActorType(user.getActorType());
        authIdentitySecurityProvider.assertLoginAllowed(user);

        // 2. 校验密码。
        if (!passwordEncoder.matches(command.getPassword(), user.getPassword())) {
            authIdentitySecurityProvider.recordLoginFailure(user.getUserId());
            return Require.fail(AuthCode.LOGIN_ACCOUNT_OR_PASSWORD_INVALID);
        }

        // 3. 校验用户状态。
        Require.isTrue(user.getStatus() == 1, AuthCode.ACCOUNT_DISABLED);
        if (Boolean.TRUE.equals(user.getPasswordResetRequired())) {
            LoginVO response = buildPasswordResetRequiredLoginVO(user, command);
            log.info("User login requires password change: userId={}, username={}", user.getUserId(), username);
            return response;
        }
        loginAttemptTracker.clearAttempts(loginAttemptKey);
        authIdentitySecurityProvider.recordLoginSuccess(user.getUserId());

        // 4. 生成令牌。
        IdentityContext identityContext = resolveIdentityContext(user, command);
        Map<String, Object> claims = tokenClaims(identityContext, user.getUsername());
        String accessToken = issueAccessToken(user.getUserId(), user.getUsername(), claims, appCode);
        String refreshToken = issueRefreshToken(user.getUserId(), user.getUsername(), claims, appCode);

        // 5. 构造响应。
        LoginVO response = buildLoginVO(user, identityContext, accessToken, refreshToken);

        // 6. 加载角色和权限。
        loadUserRolesAndPermissions(user.getUserId(), identityContext, response);

        log.info("User logged in successfully: {}", username);
        return response;
    }

    @Override
    public AuthUserVO verifyBindingAccount(BindingCredentials credentials) {
        Require.notNull(credentials, AuthCode.LOGIN_ACCOUNT_OR_PASSWORD_INVALID);
        String username = credentials.username();
        Require.notBlank(username, AuthCode.LOGIN_ACCOUNT_OR_PASSWORD_INVALID);
        AuthUserVO user = authUserProvider.getByUsernameForAuth(username, "INTERNAL_USER");
        Require.notNull(user, AuthCode.LOGIN_ACCOUNT_OR_PASSWORD_INVALID);
        authIdentitySecurityProvider.assertLoginAllowed(user);
        Require.isTrue(passwordEncoder.matches(credentials.password(), user.getPassword()),
                AuthCode.LOGIN_ACCOUNT_OR_PASSWORD_INVALID);
        Require.isTrue(user.getStatus() == 1, AuthCode.ACCOUNT_DISABLED);
        Require.isFalse(Boolean.TRUE.equals(user.getPasswordResetRequired()),
                AuthCode.LOGIN_ACCOUNT_OR_PASSWORD_INVALID);
        resolveTenant(user.getUserId(), credentials.tenantId(), null);
        return user;
    }

    @Override
    public LoginVO loginExternalUser(ExternalLoginContext context) {
        Require.notNull(context, AuthCode.AUTH_REQUEST_INVALID);
        Long userId = context.userId();
        AuthUserVO user = authUserProvider.getByIdForAuth(userId);
        Require.notNull(user, AuthCode.CURRENT_USER_NOT_FOUND);
        authIdentitySecurityProvider.assertLoginAllowed(user);
        Require.isTrue(user.getStatus() == 1, AuthCode.ACCOUNT_DISABLED);
        Require.isFalse(Boolean.TRUE.equals(user.getPasswordResetRequired()),
                AuthCode.LOGIN_ACCOUNT_OR_PASSWORD_INVALID);
        String appCode = requireAppCode(context.appCode());
        List<AppLoginContextVO> admissionContexts = loginAdmissionService.resolveContexts(appCode);
        loginAdmissionService.assertAllowed(admissionContexts, user.getActorType());
        LoginCommand loginCommand = new LoginCommand();
        loginCommand.setTenantId(context.tenantId());
        loginCommand.setAppCode(appCode);
        loginCommand.setActorType(user.getActorType());
        loginCommand.setPartyType(user.getPartyType());
        loginCommand.setPartyId(user.getPartyId());
        IdentityContext identityContext = resolveIdentityContext(user, loginCommand);
        Map<String, Object> claims = tokenClaims(identityContext, user.getUsername());
        String accessToken = issueAccessToken(user.getUserId(), user.getUsername(), claims, appCode);
        String refreshToken = issueRefreshToken(user.getUserId(), user.getUsername(), claims, appCode);
        LoginVO response = buildLoginVO(user, identityContext, accessToken, refreshToken);
        loadUserRolesAndPermissions(user.getUserId(), identityContext, response);
        authIdentitySecurityProvider.recordLoginSuccess(user.getUserId());
        return response;
    }

    @Override
    public LoginVO changeRequiredPassword(ChangeRequiredPasswordCommand command) {
        try {
            PasswordResetTicketStore.TicketPayload ticket = passwordResetTicketStore.peek(command.getPasswordResetTicket());
            AuthUserVO user = authUserProvider.getByIdForAuth(ticket.userId());
            Require.notNull(user, AuthCode.CURRENT_USER_NOT_FOUND);
            io.mango.identity.api.command.ChangeRequiredPasswordCommand identityCommand =
                    new io.mango.identity.api.command.ChangeRequiredPasswordCommand();
            identityCommand.setUserId(ticket.userId());
            identityCommand.setNewPassword(command.getNewPassword());
            identityCommand.setConfirmPassword(command.getConfirmPassword());
            authIdentitySecurityProvider.changeRequiredPassword(identityCommand);
            passwordResetTicketStore.revoke(command.getPasswordResetTicket());
            AuthUserVO updatedUser = authUserProvider.getByIdForAuth(ticket.userId());
            String ticketAppCode = requireAppCode(ticket.appCode());
            loginAdmissionService.assertAllowed(
                    loginAdmissionService.resolveContexts(ticketAppCode),
                    updatedUser.getActorType());
            LoginCommand loginContext = new LoginCommand();
            loginContext.setTenantId(ticket.tenantId());
            loginContext.setTenantCode(ticket.tenantCode());
            loginContext.setAppCode(ticketAppCode);
            loginContext.setActorType(updatedUser.getActorType());
            loginContext.setPartyType(firstText(ticket.partyType(), updatedUser.getPartyType()));
            loginContext.setPartyId(firstNonNull(ticket.partyId(), updatedUser.getPartyId()));
            IdentityContext identityContext = resolveIdentityContext(updatedUser, loginContext);
            Map<String, Object> claims = tokenClaims(identityContext, updatedUser.getUsername());
            String accessToken = issueAccessToken(updatedUser.getUserId(), updatedUser.getUsername(),
                    claims, ticketAppCode);
            String refreshToken = issueRefreshToken(updatedUser.getUserId(), updatedUser.getUsername(),
                    claims, ticketAppCode);
            authIdentitySecurityProvider.recordLoginSuccess(updatedUser.getUserId());
            LoginVO response = buildLoginVO(updatedUser, identityContext, accessToken, refreshToken);
            loadUserRolesAndPermissions(updatedUser.getUserId(), identityContext, response);
            return response;
        } catch (IllegalArgumentException exception) {
            return Require.fail(AuthCode.AUTH_REQUEST_INVALID, exception.getMessage());
        }
    }

    @Override
    public LoginVO registerCustomer(io.mango.auth.api.command.RegisterCustomerCommand command) {
        Require.notNull(command, AuthCode.AUTH_REQUEST_INVALID);
        Require.isTrue(DEMO_REGISTER_CAPTCHA.equals(normalize(command.getCaptcha())),
                AuthCode.CAPTCHA_INVALID);
        String appCode = requireAppCode(command.getAppCode());
        loginAdmissionService.assertAllowed(
                loginAdmissionService.resolveContexts(appCode), CUSTOMER_ACTOR_TYPE);
        loginAdmissionService.assertLoginMethod(appCode, LOGIN_METHOD_PASSWORD);
        String username = normalize(command.getUsername());
        Require.notBlank(username, AuthCode.AUTH_REQUEST_INVALID, "用户名不能为空");
        io.mango.identity.api.command.CreateIdentityUserCommand create =
                new io.mango.identity.api.command.CreateIdentityUserCommand();
        create.setUsername(username);
        create.setPassword(command.getPassword());
        create.setNickname(firstText(command.getNickname(), username));
        create.setActorType(CUSTOMER_ACTOR_TYPE);
        create.setWithTenantMember(Boolean.FALSE);
        create.setPasswordResetRequired(Boolean.FALSE);
        create.setPartyType(CUSTOMER_PARTY_TYPE);
        create.setStatus(1);
        Long userId = createCustomerIdentity(create);
        Require.notNull(userId, AuthCode.AUTH_REQUEST_INVALID, "注册失败");
        LoginCommand loginCommand = new LoginCommand();
        loginCommand.setUsername(username);
        loginCommand.setPassword(command.getPassword());
        loginCommand.setActorType(CUSTOMER_ACTOR_TYPE);
        loginCommand.setAppCode(appCode);
        return doLogin(loginCommand);
    }

    @Override
    public LoginVO loginByWecom(WecomLoginCommand command) {
        String tenantId = normalize(command.getTenantId());
        Require.notBlank(tenantId, AuthCode.INSTITUTION_REQUIRED, "企业微信登录前请先选择机构");
        MangoContextSnapshot previous = MangoContextHolder.get();
        try {
            MangoContextHolder.update(current -> current.withTenantId(tenantId));
            String appCode = requireAppCode(command.getAppCode());
            IAuthProviderConfigService.ResolvedProviderConfig loginConfig =
                    resolveWecomLoginConfig(tenantId, appCode, command.getChannelConfigId());
            String wecomUserId = wecomLoginClient.getUserId(
                    loginConfig.providerTenantId(), loginConfig.secret(), command.getCode());
            ExternalIdentityQuery query = new ExternalIdentityQuery();
            query.setAppCode(appCode);
            query.setProvider("WECOM");
            query.setCorpId(loginConfig.providerTenantId());
            query.setExternalUserId(wecomUserId);
            ExternalIdentityBindingVO binding = AuthApiResponseAdapter.nullableData(
                    identityUserApi.findExternalIdentity(query));
            Require.notNull(binding, AuthCode.WECOM_ACCOUNT_UNBOUND);
            Require.notNull(binding.getUserId(), AuthCode.WECOM_ACCOUNT_UNBOUND);
            AuthUserVO user = authUserProvider.getByIdForAuth(binding.getUserId());
            Require.notNull(user, AuthCode.CURRENT_USER_NOT_FOUND);
            authIdentitySecurityProvider.assertLoginAllowed(user);
            Require.isTrue(user.getStatus() == 1, AuthCode.ACCOUNT_DISABLED);
            Require.isFalse(Boolean.TRUE.equals(user.getPasswordResetRequired()), AuthCode.LOGIN_ACCOUNT_OR_PASSWORD_INVALID);
            loginAdmissionService.assertAllowed(
                    loginAdmissionService.resolveContexts(appCode), user.getActorType());
            loginAdmissionService.assertLoginMethod(appCode, LOGIN_METHOD_WECHAT);

            LoginCommand loginContext = new LoginCommand();
            loginContext.setTenantId(tenantId);
            loginContext.setTenantCode(command.getTenantCode());
            loginContext.setActorType(user.getActorType());
            loginContext.setPartyType(user.getPartyType());
            loginContext.setPartyId(user.getPartyId());
            loginContext.setAppCode(appCode);
            IdentityContext identityContext = resolveIdentityContext(user, loginContext);
            Map<String, Object> claims = tokenClaims(identityContext, user.getUsername());
            String accessToken = issueAccessToken(user.getUserId(), user.getUsername(), claims, appCode);
            String refreshToken = issueRefreshToken(user.getUserId(), user.getUsername(), claims, appCode);
            LoginVO response = buildLoginVO(user, identityContext, accessToken, refreshToken);
            loadUserRolesAndPermissions(user.getUserId(), identityContext, response);
            authIdentitySecurityProvider.recordLoginSuccess(user.getUserId());
            log.info("User logged in by WeCom successfully: userId={}", user.getUserId());
            return response;
        } finally {
            MangoContextHolder.set(previous);
        }
    }

    @Override
    public WecomLoginConfigVO getWecomLoginConfig(String tenantId, String appCode) {
        String requiredAppCode = requireAppCode(appCode);
        String normalizedTenantId = normalize(tenantId);
        Require.notBlank(normalizedTenantId, AuthCode.INSTITUTION_REQUIRED, "请先选择机构");
        MangoContextSnapshot previous = MangoContextHolder.get();
        try {
            MangoContextHolder.update(current -> current.withTenantId(normalizedTenantId));
            IAuthProviderConfigService.ResolvedProviderConfig providerConfig =
                    resolveWecomLoginConfig(normalizedTenantId, requiredAppCode, null);
            WecomLoginConfigVO config = new WecomLoginConfigVO();
            config.setChannelConfigId(providerConfig.id());
            config.setCorpId(providerConfig.providerTenantId());
            config.setAgentId(providerConfig.agentId());
            config.setRedirectUri(providerConfig.redirectUris().getFirst());
            return config;
        } finally {
            MangoContextHolder.set(previous);
        }
    }

    @Override
    public List<LoginTenantVO> listLoginTenants(LoginTenantOptionsCommand command) {
        AuthUserVO user = authUserProvider.getByUsernameForAuth(command.getUsername(), command.getActorType());
        Require.notNull(user, AuthCode.LOGIN_ACCOUNT_OR_PASSWORD_INVALID);
        authIdentitySecurityProvider.assertLoginAllowed(user);
        Require.isTrue(user.getStatus() == 1, AuthCode.ACCOUNT_DISABLED);

        LoginTenantProvider provider = loginTenantProvider.getIfAvailable();
        Require.notNull(provider, AuthCode.INSTITUTION_PROVIDER_UNAVAILABLE);
        List<LoginTenantVO> tenants = provider.listEnabledByUser(user.getUserId());
        Require.notEmpty(tenants, AuthCode.LOGIN_INSTITUTION_EMPTY);
        return tenants;
    }

    private IAuthProviderConfigService.ResolvedProviderConfig resolveWecomLoginConfig(
            String tenantId, String appCode, Long configId) {
        IAuthProviderConfigService.ResolvedProviderConfig config = authProviderConfigService.requireAvailable(
                new IAuthProviderConfigService.ProviderSelection(tenantId, appCode, ExternalAuthProvider.WECOM));
        Require.isTrue(configId == null || configId.equals(config.id()), AuthCode.WECOM_CONFIG_UNAVAILABLE);
        return config;
    }

    @Override
    public LoginVO refreshToken(String refreshToken) {
        String oldRefreshToken = refreshToken;
        if (oldRefreshToken != null && oldRefreshToken.startsWith(BEARER_PREFIX)) {
            oldRefreshToken = oldRefreshToken.substring(BEARER_PREFIX.length());
        }
        if (isRevoked(oldRefreshToken)) {
            log.warn("Refresh token has been revoked");
            return Require.fail(AuthCode.REFRESH_TOKEN_INVALID);
        }

        // 0. 准入先于续期：续期会拉黑旧令牌，账户类型已不允许任何应用时必须在这之前拦住。
        String refreshActorType = tokenService.getClaim(oldRefreshToken, "actorType");
        Require.notBlank(refreshActorType, AuthCode.AUTH_REQUEST_INVALID, "刷新令牌缺少账户类型");
        Require.isFalse(loginAdmissionService.accessibleAppCodes(refreshActorType).isEmpty(),
                AuthCode.AUTH_SUBJECT_TYPE_NOT_ALLOWED);

        // 1. 校验并刷新令牌（此处只为校验与旧令牌防重放，新令牌按最新可用应用重新签发）。
        Require.notNull(tokenService.refresh(oldRefreshToken), AuthCode.REFRESH_TOKEN_INVALID);

        // 2. 从旧刷新令牌中读取用户 ID，此时旧令牌仍处于有效状态。
        Long userId = tokenService.getUserId(oldRefreshToken);
        Require.notNull(userId, AuthCode.REFRESH_TOKEN_INVALID);

        // 3. 加载用户。
        AuthUserVO user = authUserProvider.getByIdForAuth(userId);
        Require.notNull(user, AuthCode.REFRESH_TOKEN_INVALID);
        Require.isTrue(user.getStatus() == 1, AuthCode.ACCOUNT_DISABLED);

        IdentityContext identityContext = resolveIdentityContext(user, oldRefreshToken);
        Map<String, Object> refreshedClaims = tokenClaims(identityContext, user.getUsername());
        String refreshAppCode = identityContext.appCode();
        String accessToken = issueAccessToken(user.getUserId(), user.getUsername(), refreshedClaims, refreshAppCode);
        String newRefreshToken = issueRefreshToken(user.getUserId(), user.getUsername(), refreshedClaims,
                refreshAppCode);
        // 4. 构造响应。
        LoginVO response = buildLoginVO(user, identityContext, accessToken, newRefreshToken);

        // 5. 加载角色和权限。
        loadUserRolesAndPermissions(user.getUserId(), identityContext, response);
        revoke(oldRefreshToken, refreshTokenValiditySeconds);

        return response;
    }


    @Override
    public void logout(String token) {
        if (token != null && token.startsWith(BEARER_PREFIX)) {
            token = token.substring(BEARER_PREFIX.length());
        }
        Long userId = tokenService.getUserId(token);
        revoke(token, Math.max(accessTokenValiditySeconds, refreshTokenValiditySeconds));
        log.info("User logged out: userId={}", userId);
    }

    @Override
    public boolean validateToken(String token) {
        if (token == null || token.isEmpty()) {
            return false;
        }
        if (token.startsWith(BEARER_PREFIX)) {
            token = token.substring(BEARER_PREFIX.length());
        }
        return tokenService.validateToken(token) && !isRevoked(token);
    }

    @Override
    public LoginVO info(String authorization) {
        String token = stripBearer(authorization);
        Long userId = tokenService.getUserId(token);
        Require.notNull(userId, AuthCode.ACCESS_TOKEN_INVALID);
        IdentityUserInfoVO userInfo = AuthApiResponseAdapter.requireIdentityData(
                identityUserApi.getUserInfoById(userId));
        LoginVO response = new LoginVO();
        response.setUserId(userInfo.getUserId());
        response.setMemberId(resolveLong(tokenService.getClaim(token, "memberId"), null));
        response.setUsername(userInfo.getUsername());
        response.setNickname(userInfo.getNickname());
        response.setActorType(firstText(tokenService.getClaim(token, "actorType"), userInfo.getActorType()));
        response.setPartyType(firstText(tokenService.getClaim(token, "partyType"), userInfo.getPartyType()));
        response.setPartyId(resolveLong(tokenService.getClaim(token, "partyId"), userInfo.getPartyId()));
        String appCode = tokenService.getClaim(token, "appCode");
        String tenantId = tokenService.getClaim(token, "tenantId");
        response.setTenantId(tenantId);
        response.setTenantCode(tokenService.getClaim(token, "tenantCode"));
        response.setTenantName(tokenService.getClaim(token, "tenantName"));
        response.setAppCode(appCode);
        populateOrganizationLabels(response);
        if (response.getMemberId() == null) {
            // 机构无关账号（如客户账号）没有机构成员身份，不加载租户内角色与权限。
            response.setRoles(List.of());
            response.setPermissions(List.of());
            response.setButtonRules(List.of());
            return response;
        }
        var snapshot = authorizationProvider.load(AuthorizationQuery.member(response.getMemberId())
                .withTenantId(tenantId)
                .withSystemCode(appCode)
                .withActorType(response.getActorType())
                .withParty(response.getPartyType(), response.getPartyId()));
        response.setRoles(snapshot.roleCodes().stream().toList());
        response.setPermissions(snapshot.permissionCodes().stream().toList());
        response.setButtonRules(snapshot.buttonRules().stream().map(this::toLoginButtonRule).toList());
        return response;
    }

    @Override
    public String sendCaptcha(SendAuthCaptchaCommand command) {
        CaptchaApi captchaApi = captchaApiProvider.getIfAvailable();
        Require.notNull(captchaApi, AuthCode.CAPTCHA_SERVICE_UNAVAILABLE);
        CaptchaSendRequest request = new CaptchaSendRequest();
        request.setType(CaptchaType.valueOf(command.getType().name()));
        request.setTarget(command.getTarget());
        request.setBusinessType(command.getBusinessType());
        request.setExpireSeconds(command.getExpireSeconds());
        return AuthApiResponseAdapter.requireCaptchaData(captchaApi.send(request));
    }

    public Long getUserIdFromToken(String token) {
        if (token == null || token.isEmpty()) {
            return null;
        }
        if (token.startsWith(BEARER_PREFIX)) {
            token = token.substring(BEARER_PREFIX.length());
        }
        // 提取用户 ID 前先校验令牌，避免篡改或过期令牌被利用。
        if (!tokenService.validateToken(token) || isRevoked(token)) {
            return null;
        }
        return tokenService.getUserId(token);
    }

    private String stripBearer(String token) {
        if (token != null && token.startsWith(BEARER_PREFIX)) {
            return token.substring(BEARER_PREFIX.length());
        }
        return token;
    }

    /**
     * 加载用户角色和权限到登录响应。
     * 登录和刷新令牌流程复用该逻辑。
     */
    private void loadUserRolesAndPermissions(Long userId, IdentityContext identityContext, LoginVO response) {
        if (identityContext.memberId() == null && identityContext.tenantId() == null) {
            response.setRoles(List.of());
            response.setPermissions(List.of());
            response.setButtonRules(List.of());
            return;
        }
        MangoContextSnapshot previous = MangoContextHolder.get();
        try {
            MangoContextHolder.update(current -> current.withSecurity(
                    userId,
                    identityContext.memberId(),
                    identityContext.tenantId(),
                    response.getUsername(),
                    identityContext.actorType(),
                    identityContext.partyType(),
                    identityContext.partyId(),
                    identityContext.appCode()));
            var query = AuthorizationQuery.member(identityContext.memberId())
                    .withTenantId(identityContext.tenantId())
                    .withSystemCode(identityContext.appCode())
                    .withActorType(identityContext.actorType())
                    .withParty(identityContext.partyType(), identityContext.partyId());
            var snapshot = authorizationProvider.load(query);
            response.setRoles(snapshot.roleCodes().stream().toList());
            response.setPermissions(snapshot.permissionCodes().stream().toList());
            response.setButtonRules(snapshot.buttonRules().stream()
                    .map(this::toLoginButtonRule)
                    .toList());
        } finally {
            MangoContextHolder.set(previous);
        }
    }

    private ButtonDisplayRuleVO toLoginButtonRule(io.mango.authorization.api.vo.ButtonDisplayRuleVO source) {
        ButtonDisplayRuleVO target = new ButtonDisplayRuleVO();
        target.setCode(source.getCode());
        target.setButtonType(source.getButtonType());
        target.setDisplayRule(source.getDisplayRule());
        return target;
    }

    private void publishLoginLockedNotice(LoginCommand command) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("username", command.getUsername());
        params.put("clientIp", command.getClientIp());
        params.put("loginTime", LocalDateTime.now().toString());
        NoticeSiteMessageTargetCommand target = routeTarget("system:user", params);
        NoticeSendEventCommand event = new NoticeSendEventCommand();
        event.setTenantId(firstText(command.getTenantId(), MangoContextHolder.tenantId()));
        event.setBizType("auth.login.locked");
        event.setBizId(command.getUsername());
        event.setParams(NoticeJsonRequest.of(params));
        event.setMessageScene("auth.login.locked");
        event.setMessageSubject(subject("AUTH_LOGIN_LOCK", command.getUsername(), command.getUsername()));
        event.setMessageTarget(target);
        event.setMessageData(NoticeJsonRequest.of(params));
        event.setMessageActions(List.of(routeAction("VIEW_USER", "查看账号", target)));
        event.setPriority(NoticePriority.HIGH);
        event.setIdempotentKey("auth.login.locked:" + command.getUsername() + ":" + command.getClientIp());
        eventPublisher.publishEvent(event);
    }

    private NoticeSiteMessageSubjectCommand subject(String type, String id, String name) {
        NoticeSiteMessageSubjectCommand subject = new NoticeSiteMessageSubjectCommand();
        subject.setSubjectType(type);
        subject.setSubjectId(id);
        subject.setSubjectName(name);
        return subject;
    }

    private NoticeSiteMessageTargetCommand routeTarget(String key, Map<String, Object> params) {
        NoticeSiteMessageTargetCommand target = new NoticeSiteMessageTargetCommand();
        target.setTargetType(NoticeSiteMessageTargetType.ROUTE);
        target.setTargetKey(key);
        target.setParams(NoticeJsonRequest.of(params));
        return target;
    }

    private NoticeSiteMessageActionCommand routeAction(
            String code, String label, NoticeSiteMessageTargetCommand target) {
        NoticeSiteMessageActionCommand action = new NoticeSiteMessageActionCommand();
        action.setActionCode(code);
        action.setActionLabel(label);
        action.setInteractionType(NoticeSiteMessageActionInteractionType.ROUTE);
        action.setTarget(target);
        return action;
    }

    private void recordLoginLog(
            LoginCommand command, LoginVO response, boolean success, String failureMessage, String rejectCode) {
        LoginLogRecorder recorder = loginLogRecorderProvider.getIfAvailable();
        if (recorder == null) {
            return;
        }
        try {
            RecordLoginLogCommand loginLog = new RecordLoginLogCommand();
            String tenantId = command.getTenantId();
            Long userId = null;
            String loginType = "PASSWORD";
            if (response != null) {
                tenantId = response.getTenantId();
                userId = response.getUserId();
                loginType = response.getActorType();
            }
            loginLog.setTenantId(firstText(tenantId, "default"));
            loginLog.setUserId(userId);
            loginLog.setUsername(command.getUsername());
            loginLog.setLoginType(firstText(command.getActorType(), loginType));
            loginLog.setAppCode(response != null ? response.getAppCode() : command.getAppCode());
            loginLog.setRejectCode(rejectCode);
            loginLog.setDetailMsg(failureMessage == null ? null : truncate(failureMessage, 512));
            loginLog.setIp(command.getClientIp());
            loginLog.setLocation(resolveLocation(command.getClientIp()));
            loginLog.setBrowser(truncate(firstText(command.getUserAgent(), "未知"), LOGIN_LOG_TEXT_LIMIT));
            loginLog.setOs("未知");
            populateLoginResult(loginLog, success, failureMessage);
            loginLog.setLoginTime(LocalDateTime.now());
            recorder.record(loginLog);
        } catch (RuntimeException exception) {
            log.warn("Failed to record login log for {}", command.getUsername(), exception);
        }
    }

    private String resolveRejectCode(int code) {
        for (AuthCode authCode : AuthCode.values()) {
            if (authCode.getCode() == code) {
                return authCode.name();
            }
        }
        return "AUTH_FAILED";
    }

    private void populateLoginResult(RecordLoginLogCommand loginLog, boolean success, String failureMessage) {
        if (success) {
            loginLog.setStatus(1);
            loginLog.setMsg(CommonCode.SUCCESS.getMessage());
            return;
        }
        loginLog.setStatus(0);
        loginLog.setMsg(failureMessage);
    }

    private String resolveLocation(String clientIp) {
        IpLocationResolver resolver = ipLocationResolverProvider.getIfAvailable();
        if (resolver == null) {
            return "未知";
        }
        IpLocation location = resolver.resolve(clientIp);
        if (location == null) {
            return "未知";
        }
        return location.displayText();
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    private LoginVO buildLoginVO(AuthUserVO user, IdentityContext identityContext,
                                 String accessToken, String refreshToken) {
        LoginVO response = new LoginVO();
        response.setAccessToken(accessToken);
        response.setRefreshToken(refreshToken);
        response.setExpiresIn(accessTokenValiditySeconds);
        response.setTokenType("Bearer");
        response.setUserId(user.getUserId());
        response.setMemberId(identityContext.memberId());
        response.setUsername(user.getUsername());
        response.setNickname(user.getNickname());
        response.setActorType(identityContext.actorType());
        response.setPartyType(identityContext.partyType());
        response.setPartyId(identityContext.partyId());
        response.setTenantId(identityContext.tenantId());
        response.setTenantCode(identityContext.tenantCode());
        response.setTenantName(identityContext.tenantName());
        response.setAppCode(identityContext.appCode());
        response.setPasswordResetRequired(Boolean.FALSE);
        populateOrganizationLabels(response);
        return response;
    }

    private LoginVO buildPasswordResetRequiredLoginVO(AuthUserVO user, LoginCommand command) {
        LoginVO response = new LoginVO();
        response.setUserId(user.getUserId());
        response.setUsername(user.getUsername());
        response.setNickname(user.getNickname());
        response.setActorType(firstText(command.getActorType(), user.getActorType()));
        response.setPartyType(firstText(command.getPartyType(), user.getPartyType()));
        response.setPartyId(firstNonNull(command.getPartyId(), user.getPartyId()));
        response.setAppCode(requireAppCode(command.getAppCode()));
        response.setPasswordResetRequired(Boolean.TRUE);
        response.setLoginAction("CHANGE_PASSWORD");
        LoginTenantVO tenant = isInstitutionless(response.getActorType())
                ? null
                : resolveTenant(user.getUserId(), command.getTenantId(), command.getTenantCode());
        if (tenant != null) {
            response.setMemberId(tenant.getMemberId());
            response.setTenantId(tenant.getTenantId());
            response.setTenantCode(tenant.getTenantCode());
            response.setTenantName(tenant.getTenantName());
        }
        populateOrganizationLabels(response);
        response.setPasswordResetTicket(passwordResetTicketStore.issue(new PasswordResetTicketStore.TicketPayload(
                user.getUserId(),
                tenant == null ? null : tenant.getTenantId(),
                tenant == null ? null : tenant.getTenantCode(),
                response.getAppCode(),
                response.getActorType(),
                response.getPartyType(),
                response.getPartyId())));
        return response;
    }

    private void populateOrganizationLabels(LoginVO response) {
        response.setCompanyName(response.getTenantName());
        if (response.getMemberId() == null) {
            return;
        }
        TenantMemberProvider memberProvider = tenantMemberProvider.getIfAvailable();
        OrgReferenceProvider organizationProvider = orgReferenceProvider.getIfAvailable();
        if (memberProvider == null || organizationProvider == null) {
            return;
        }
        TenantMemberVO member = memberProvider.getMember(response.getMemberId());
        if (member == null || member.getPrimaryOrgId() == null) {
            return;
        }
        Long tenantId = resolveLong(response.getTenantId(), member.getTenantId());
        response.setDepartmentName(organizationProvider.resolveOrgName(tenantId, member.getPrimaryOrgId()));
        List<String> departmentNames = memberProvider.listUserOrgRelations(tenantId, response.getUserId()).stream()
                .map(TenantMemberOrgRelationVO::getOrgId)
                .map(orgId -> organizationProvider.resolveOrgName(tenantId, orgId))
                .filter(name -> name != null && !name.isBlank())
                .distinct()
                .toList();
        response.setDepartmentNames(departmentNames);
    }

    private AuthUserVO locateUser(String username, String requestedActorType, List<AppLoginContextVO> contexts) {
        if (requestedActorType != null) {
            return authUserProvider.getByUsernameForAuth(username, requestedActorType);
        }
        for (String actorType : loginAdmissionService.allowedActorTypes(contexts)) {
            AuthUserVO candidate = authUserProvider.getByUsernameForAuth(username, actorType);
            if (candidate != null) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * 客户账号不归属任何机构，但身份表仍要求租户列非空（历史列默认 default），
     * 因此创建时显式以 default 上下文写入，避免空租户插入失败。
     */
    private Long createCustomerIdentity(io.mango.identity.api.command.CreateIdentityUserCommand create) {
        MangoContextSnapshot previous = MangoContextHolder.get();
        try {
            MangoContextHolder.update(current -> current.withTenantId(CUSTOMER_IDENTITY_TENANT_ID));
            return AuthApiResponseAdapter.requireIdentityData(identityUserApi.create(create));
        } finally {
            MangoContextHolder.set(previous);
        }
    }

    private boolean isInstitutionless(String actorType) {
        return CUSTOMER_ACTOR_TYPE.equalsIgnoreCase(normalize(actorType));
    }

    /**
     * 组装令牌声明：身份声明 + 该账户类型当前可访问的应用。
     * <p>可用应用在每次签发时重新计算，应用停用或类型调整在续期时生效。</p>
     */
    private String issueAccessToken(Long userId, String username, Map<String, Object> claims, String appCode) {
        return tokenService.generateAccessToken(userId, username, claims,
                loginAdmissionService.accessTokenTtlSeconds(appCode));
    }

    private String issueRefreshToken(Long userId, String username, Map<String, Object> claims, String appCode) {
        return tokenService.generateRefreshToken(userId, username, claims,
                loginAdmissionService.refreshTokenTtlSeconds(appCode));
    }

    private Map<String, Object> tokenClaims(IdentityContext identityContext, String username) {
        Map<String, Object> claims = identityContext.toClaims(username);
        List<String> apps = loginAdmissionService.accessibleAppCodes(identityContext.actorType());
        if (!apps.isEmpty()) {
            claims.put("apps", apps);
        }
        return claims;
    }

    private String requireAppCode(String appCode) {
        Require.notBlank(appCode, AuthCode.AUTH_REQUEST_INVALID, "应用编码不能为空");
        return appCode.trim();
    }

    private IdentityContext resolveIdentityContext(AuthUserVO user, LoginCommand command) {
        String actorType = firstText(command.getActorType(), user.getActorType());
        String partyType = firstText(command.getPartyType(), user.getPartyType());
        String appCode = requireAppCode(command.getAppCode());
        if (isInstitutionless(actorType)) {
            return new IdentityContext(actorType, partyType,
                    firstNonNull(command.getPartyId(), user.getPartyId()),
                    null, null, null, null, appCode);
        }
        LoginTenantVO tenant = resolveTenant(user.getUserId(), command.getTenantId(), command.getTenantCode());
        Long partyId = resolvePartyId(command.getPartyId(), user.getPartyId(), partyType, tenant.getTenantId());
        return new IdentityContext(actorType, partyType, partyId,
                tenant.getMemberId(),
                tenant.getTenantId(),
                tenant.getTenantCode(),
                tenant.getTenantName(),
                appCode);
    }

    private IdentityContext resolveIdentityContext(AuthUserVO user, String refreshToken) {
        Long partyId = resolveLong(tokenService.getClaim(refreshToken, "partyId"), user.getPartyId());
        String tokenActorType = firstText(tokenService.getClaim(refreshToken, "actorType"), user.getActorType());
        if (isInstitutionless(tokenActorType)) {
            return new IdentityContext(tokenActorType,
                    firstText(tokenService.getClaim(refreshToken, "partyType"), user.getPartyType()),
                    partyId, null, null, null, null,
                    requireAppCode(tokenService.getClaim(refreshToken, "appCode")));
        }
        Long memberId = resolveLong(tokenService.getClaim(refreshToken, "memberId"), null);
        String tenantId = normalize(tokenService.getClaim(refreshToken, "tenantId"));
        Require.notBlank(tenantId, AuthCode.REFRESH_TOKEN_INSTITUTION_CONTEXT_MISSING);
        LoginTenantVO tenant = resolveTenant(user.getUserId(), tenantId, tokenService.getClaim(refreshToken, "tenantCode"));
        Require.isTrue(memberId == null || memberId.equals(tenant.getMemberId()),
                AuthCode.REFRESH_TOKEN_MEMBER_CONTEXT_MISMATCH);
        return new IdentityContext(
                firstText(tokenService.getClaim(refreshToken, "actorType"), user.getActorType()),
                firstText(tokenService.getClaim(refreshToken, "partyType"), user.getPartyType()),
                partyId,
                tenant.getMemberId(),
                tenant.getTenantId(),
                tenant.getTenantCode(),
                tenant.getTenantName(),
                requireAppCode(tokenService.getClaim(refreshToken, "appCode")));
    }

    private LoginTenantVO resolveTenant(Long userId, @Nullable String tenantId, @Nullable String tenantCode) {
        String resolvedTenantId = normalize(tenantId);
        String resolvedTenantCode = normalize(tenantCode);
        Require.isFalse(resolvedTenantId == null && resolvedTenantCode == null, AuthCode.INSTITUTION_REQUIRED);
        LoginTenantProvider provider = loginTenantProvider.getIfAvailable();
        Require.notNull(provider, AuthCode.INSTITUTION_PROVIDER_UNAVAILABLE);
        LoginTenantVO tenant;
        if (resolvedTenantId != null) {
            tenant = provider.getEnabledByUserAndTenantId(userId, resolvedTenantId);
        } else {
            tenant = provider.getEnabledByUserAndTenantCode(userId, resolvedTenantCode);
        }
        Require.notNull(tenant, AuthCode.INSTITUTION_ACCESS_DENIED);
        Require.notNull(tenant.getMemberId(), AuthCode.INSTITUTION_MEMBER_REQUIRED);
        return tenant;
    }

    private Long resolvePartyId(Long commandPartyId, Long userPartyId, String partyType, String tenantId) {
        if (commandPartyId != null) {
            return commandPartyId;
        }
        if ("INTERNAL_ORG".equals(partyType)) {
            Long parsedTenantId = resolveLong(tenantId, null);
            if (parsedTenantId != null) {
                return parsedTenantId;
            }
        }
        return userPartyId;
    }

    private String firstText(String preferred, String fallback) {
        String value = normalize(preferred);
        if (value != null) {
            return value;
        }
        return normalize(fallback);
    }

    private String loginAttemptKey(String actorType, String username) {
        return firstText(actorType, "INTERNAL_USER").toUpperCase() + ":" + firstText(username, "").toLowerCase();
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private <T> T firstNonNull(T preferred, T fallback) {
        if (preferred != null) {
            return preferred;
        }
        return fallback;
    }

    private Long resolveLong(String value, Long fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private record IdentityContext(String actorType,
                                   String partyType,
                                   Long partyId,
                                   Long memberId,
                                   String tenantId,
                                   String tenantCode,
                                   String tenantName,
                                   String appCode) {
        Map<String, Object> toClaims(String username) {
            java.util.LinkedHashMap<String, Object> claims = new java.util.LinkedHashMap<>();
            claims.put("username", username);
            putIfPresent(claims, "actorType", actorType);
            putIfPresent(claims, "partyType", partyType);
            putIfPresent(claims, "partyId", partyId);
            putIfPresent(claims, "memberId", memberId);
            putIfPresent(claims, "tenantId", tenantId);
            putIfPresent(claims, "tenantCode", tenantCode);
            putIfPresent(claims, "tenantName", tenantName);
            putIfPresent(claims, "appCode", appCode);
            return claims;
        }

        private void putIfPresent(Map<String, Object> claims, String key, Object value) {
            if (value != null) {
                claims.put(key, value);
            }
        }
    }

    private boolean isRevoked(String token) {
        TokenRevocationStore store = tokenRevocationStoreProvider.getIfAvailable();
        return store != null && store.isRevoked(token);
    }

    private void revoke(String token, long ttlSeconds) {
        TokenRevocationStore store = tokenRevocationStoreProvider.getIfAvailable();
        if (store != null) {
            store.revoke(token, ttlSeconds);
        }
    }
}
