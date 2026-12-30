package io.mango.infra.context.api;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MangoContextHeadersTest {

    @Test
    void all_containsEveryHeaderExactlyOnceInContractOrder() {
        assertEquals(List.of(
                "X-Mango-Request-Id", "X-Mango-Trace-Id", "X-Mango-Tenant-Id",
                "X-Mango-User-Id", "X-Mango-Member-Id", "X-Mango-Principal-Name",
                "X-Mango-Actor-Type", "X-Mango-Party-Type",
                "X-Mango-Party-Id", "X-Mango-App-Code", "X-Mango-Client-Ip"
        ), MangoContextHeaders.ALL);
        assertEquals(MangoContextHeaders.ALL.size(), MangoContextHeaders.ALL.stream().distinct().count());
    }

    @Test
    void principalName_roundTripsNonAsciiValue() {
        String encoded = MangoContextHeaders.encodePrincipalName("崔志华");

        assertEquals("b64:5bSU5b-X5Y2O", encoded);
        assertEquals("崔志华", MangoContextHeaders.decodePrincipalName(encoded));
    }

    @Test
    void principalName_keepsAsciiCompatibleAndDecodesLegacyRawValue() {
        assertEquals("admin", MangoContextHeaders.encodePrincipalName("admin"));
        assertEquals("崔志华", MangoContextHeaders.decodePrincipalName("崔志华"));
    }

    @Test
    void all_isImmutable() {
        assertThrows(UnsupportedOperationException.class,
                () -> MangoContextHeaders.ALL.add("X-Mango-Unknown"));
    }
}
