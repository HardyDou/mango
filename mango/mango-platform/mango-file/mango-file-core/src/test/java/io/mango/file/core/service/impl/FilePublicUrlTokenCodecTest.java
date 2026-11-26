package io.mango.file.core.service.impl;

import io.mango.file.core.config.FileProperties;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class FilePublicUrlTokenCodecTest {

    private static final String SECRET = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));
    private static final Long FILE_ID = 1001L;
    private static final Long TENANT_ID = 7L;
    private static final Instant NOW = Instant.parse("2026-11-26T00:00:00Z");

    @Test
    void issueAndVerify_roundTripKeepsFileAndTenant() {
        FilePublicUrlTokenCodec codec = codec(SECRET);

        String token = codec.issue(FILE_ID, TENANT_ID, NOW);
        Optional<FilePublicUrlTokenCodec.Claim> claim = codec.verify(token, NOW.plusSeconds(60));

        assertThat(token).isNotBlank();
        assertThat(claim).isPresent();
        assertThat(claim.get().fileId()).isEqualTo(FILE_ID);
        assertThat(claim.get().tenantId()).isEqualTo(TENANT_ID);
        assertThat(claim.get().expireMillis()).isEqualTo(NOW.plusSeconds(900).toEpochMilli());
    }

    @Test
    void issue_每次签发产生不同票据() {
        FilePublicUrlTokenCodec codec = codec(SECRET);

        String first = codec.issue(FILE_ID, TENANT_ID, NOW);
        String second = codec.issue(FILE_ID, TENANT_ID, NOW);

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void verify_expired_returnsEmpty() {
        FilePublicUrlTokenCodec codec = codec(SECRET);

        String token = codec.issue(FILE_ID, TENANT_ID, NOW);

        assertThat(codec.verify(token, NOW.plusSeconds(900))).isEmpty();
        assertThat(codec.verify(token, NOW.plusSeconds(901))).isEmpty();
    }

    @Test
    void verify_tamperedCiphertext_returnsEmpty() {
        FilePublicUrlTokenCodec codec = codec(SECRET);
        String token = codec.issue(FILE_ID, TENANT_ID, NOW);

        String tampered = flipCharacter(token, token.length() / 3);

        assertThat(codec.verify(tampered, NOW)).isEmpty();
    }

    @Test
    void verify_tamperedHeader_returnsEmpty() {
        FilePublicUrlTokenCodec codec = codec(SECRET);
        byte[] raw = Base64.getUrlDecoder().decode(codec.issue(FILE_ID, TENANT_ID, NOW));
        raw[0] = 9;

        String tampered = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);

        assertThat(codec.verify(tampered, NOW)).isEmpty();
    }

    @Test
    void verify_otherSecret_returnsEmpty() {
        String token = codec(SECRET).issue(FILE_ID, TENANT_ID, NOW);
        String otherSecret = Base64.getEncoder()
                .encodeToString("fedcba9876543210fedcba9876543210".getBytes(StandardCharsets.UTF_8));

        assertThat(codec(otherSecret).verify(token, NOW)).isEmpty();
    }

    @Test
    void verify_garbageToken_returnsEmpty() {
        FilePublicUrlTokenCodec codec = codec(SECRET);

        assertThat(codec.verify("not-a-token", NOW)).isEmpty();
        assertThat(codec.verify("", NOW)).isEmpty();
        assertThat(codec.verify(null, NOW)).isEmpty();
    }

    @Test
    void issue_withoutSecret_returnsNull() {
        FilePublicUrlTokenCodec codec = codec(null);

        assertThat(codec.issue(FILE_ID, TENANT_ID, NOW)).isNull();
        assertThat(codec.verify("anything", NOW)).isEmpty();
    }

    @Test
    void issue_whenDisabled_returnsNull() {
        FileProperties properties = properties(SECRET);
        properties.getPublicUrl().setEnabled(false);

        assertThat(new FilePublicUrlTokenCodec(properties).issue(FILE_ID, TENANT_ID, NOW)).isNull();
    }

    @Test
    void issue_expireSecondsAboveMaximum_isClampedToOneDay() {
        FileProperties properties = properties(SECRET);
        properties.getPublicUrl().setExpireSeconds(86400L * 7L);

        String token = new FilePublicUrlTokenCodec(properties).issue(FILE_ID, TENANT_ID, NOW);

        assertThat(new FilePublicUrlTokenCodec(properties).verify(token, NOW.plusSeconds(86399L))).isPresent();
        assertThat(new FilePublicUrlTokenCodec(properties).verify(token, NOW.plusSeconds(86400L))).isEmpty();
    }

    private FilePublicUrlTokenCodec codec(String secret) {
        return new FilePublicUrlTokenCodec(properties(secret));
    }

    private FileProperties properties(String secret) {
        FileProperties properties = new FileProperties();
        properties.getPublicUrl().setSecret(secret);
        return properties;
    }

    private String flipCharacter(String token, int index) {
        char current = token.charAt(index);
        char replacement = current == 'A' ? 'B' : 'A';
        return token.substring(0, index) + replacement + token.substring(index + 1);
    }
}
