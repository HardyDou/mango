package io.mango.file.core.service.impl;

import io.mango.file.core.config.FileProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;

/**
 * 文件公开下载票据编解码器。
 * <p>
 * 票据 = {@code base64url(版本 │ 密钥标识 │ IV │ AES-256-GCM 密文与认证标签)}，密文内容为
 * {@code fileId │ tenantId │ 过期毫秒 │ 随机数}。加密使外部系统无法直接读取或篡改文件标识，
 * 认证标签保证文件标识与过期时间同时受保护。票据无状态，不需要服务端存储，也不需要清理。
 */
@Component
public class FilePublicUrlTokenCodec implements InitializingBean {

    /** 票据版本号。 */
    static final byte TOKEN_VERSION = 1;

    /** 票据密钥标识，用于密钥轮换。 */
    static final byte KEY_ID = 1;

    private static final Logger LOGGER = LoggerFactory.getLogger(FilePublicUrlTokenCodec.class);
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String KEY_ALGORITHM = "AES";
    private static final int HEADER_BYTES = 2;
    private static final int KEY_BYTES = 32;
    private static final int IV_BYTES = 12;
    private static final int TAG_BYTES = 16;
    private static final int TAG_BITS = TAG_BYTES * 8;
    private static final int NONCE_BYTES = 8;
    private static final int CLAIM_FIELDS = 4;
    private static final long MAX_EXPIRE_SECONDS = 86400L;
    private static final String FIELD_SEPARATOR = "|";
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();
    private static final SecureRandom RANDOM = new SecureRandom();

    private final FileProperties properties;

    public FilePublicUrlTokenCodec(FileProperties properties) {
        this.properties = properties;
    }

    @Override
    public void afterPropertiesSet() {
        if (!properties.getPublicUrl().isEnabled()) {
            return;
        }
        if (!StringUtils.hasText(properties.getPublicUrl().getSecret())) {
            LOGGER.warn("mango.file.public-url.secret 未配置，文件公开下载地址将不再签发（端点返回文件不存在）");
        }
    }

    /** 签发票据；未启用或未配置密钥时返回 {@code null}。 */
    public String issue(Long fileId, Long tenantId, Instant now) {
        if (fileId == null || tenantId == null || !properties.getPublicUrl().isEnabled()) {
            return null;
        }
        SecretKeySpec key = secretKey();
        if (key == null) {
            return null;
        }
        byte[] iv = new byte[IV_BYTES];
        RANDOM.nextBytes(iv);
        byte[] header = {TOKEN_VERSION, KEY_ID};
        String plaintext = fileId + FIELD_SEPARATOR + tenantId + FIELD_SEPARATOR
                + now.plusSeconds(expireSeconds()).toEpochMilli() + FIELD_SEPARATOR + nonce();
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(header);
            byte[] sealed = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] token = new byte[HEADER_BYTES + IV_BYTES + sealed.length];
            System.arraycopy(header, 0, token, 0, HEADER_BYTES);
            System.arraycopy(iv, 0, token, HEADER_BYTES, IV_BYTES);
            System.arraycopy(sealed, 0, token, HEADER_BYTES + IV_BYTES, sealed.length);
            return ENCODER.encodeToString(token);
        } catch (GeneralSecurityException e) {
            LOGGER.warn("文件公开下载票据签发失败", e);
            return null;
        }
    }

    /** 校验票据；任何一种不合法都返回空，由调用方统一按文件不存在处理。 */
    public Optional<Claim> verify(String token, Instant now) {
        SecretKeySpec key = secretKey();
        if (!StringUtils.hasText(token) || key == null) {
            return Optional.empty();
        }
        byte[] raw;
        try {
            raw = DECODER.decode(token.trim());
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        if (raw.length <= HEADER_BYTES + IV_BYTES + TAG_BYTES
                || raw[0] != TOKEN_VERSION || raw[1] != KEY_ID) {
            return Optional.empty();
        }
        byte[] header = Arrays.copyOfRange(raw, 0, HEADER_BYTES);
        byte[] iv = Arrays.copyOfRange(raw, HEADER_BYTES, HEADER_BYTES + IV_BYTES);
        byte[] sealed = Arrays.copyOfRange(raw, HEADER_BYTES + IV_BYTES, raw.length);
        String plaintext;
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(header);
            plaintext = new String(cipher.doFinal(sealed), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            return Optional.empty();
        }
        return claim(plaintext, now);
    }

    private Optional<Claim> claim(String plaintext, Instant now) {
        String[] fields = plaintext.split("\\" + FIELD_SEPARATOR, -1);
        if (fields.length != CLAIM_FIELDS) {
            return Optional.empty();
        }
        try {
            long expireMillis = Long.parseLong(fields[2]);
            if (expireMillis <= now.toEpochMilli()) {
                return Optional.empty();
            }
            return Optional.of(new Claim(Long.valueOf(fields[0]), Long.valueOf(fields[1]), expireMillis));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private SecretKeySpec secretKey() {
        String secret = properties.getPublicUrl().getSecret();
        if (!StringUtils.hasText(secret)) {
            return null;
        }
        byte[] key;
        try {
            key = Base64.getDecoder().decode(secret.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (key.length != KEY_BYTES) {
            return null;
        }
        return new SecretKeySpec(key, KEY_ALGORITHM);
    }

    private long expireSeconds() {
        long configured = properties.getPublicUrl().getExpireSeconds();
        if (configured <= 0) {
            return FileProperties.DEFAULT_PUBLIC_URL_EXPIRE_SECONDS;
        }
        return Math.min(configured, MAX_EXPIRE_SECONDS);
    }

    private String nonce() {
        byte[] nonce = new byte[NONCE_BYTES];
        RANDOM.nextBytes(nonce);
        return ENCODER.encodeToString(nonce);
    }

    /** 票据载荷。 */
    public record Claim(Long fileId, Long tenantId, long expireMillis) {
    }
}
