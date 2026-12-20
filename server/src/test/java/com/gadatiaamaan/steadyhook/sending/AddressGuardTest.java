package com.gadatiaamaan.steadyhook.sending;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gadatiaamaan.steadyhook.TestSettings;
import java.net.InetAddress;
import java.net.UnknownHostException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AddressGuardTest {

    private final AddressGuard strict = new AddressGuard(TestSettings.withPrivateNetworks(false));
    private final AddressGuard relaxed = new AddressGuard(TestSettings.withPrivateNetworks(true));

    @ParameterizedTest
    @ValueSource(strings = {"127.0.0.1", "10.1.2.3", "172.16.0.1", "192.168.1.1", "169.254.169.254", "0.0.0.0",
            "100.64.0.1", "198.18.0.1", "224.0.0.1", "255.255.255.255", "::1", "fd00::1", "fe80::1",
            "::ffff:127.0.0.1", "64:ff9b::7f00:1", "2002:7f00:1::"})
    void recognizesPrivateAddresses(String address) throws UnknownHostException {
        assertThat(AddressGuard.isPublic(InetAddress.getByName(address))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"8.8.8.8", "1.1.1.1", "172.32.0.1", "100.128.0.1", "2606:4700:4700::1111"})
    void recognizesPublicAddresses(String address) throws UnknownHostException {
        assertThat(AddressGuard.isPublic(InetAddress.getByName(address))).isTrue();
    }

    @Test
    void refusesToLookUpAPrivateAddress() {
        assertThatThrownBy(() -> strict.resolve("localhost")).hasMessageContaining("not allowed");
        assertThatCode(() -> relaxed.resolve("localhost")).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://example.com", "ftp://example.com", "https://user:pass@example.com", "https://",
            "example.com", "https://exa mple.com"})
    void rejectsUnsafeUrls(String url) {
        assertThatThrownBy(() -> strict.checkUrl(url)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void acceptsHttpsAndAllowsHttpOnlyOnPrivateNetworks() {
        assertThatCode(() -> strict.checkUrl("https://example.com/hook")).doesNotThrowAnyException();
        assertThatCode(() -> relaxed.checkUrl("http://receiver:9000")).doesNotThrowAnyException();
    }
}
