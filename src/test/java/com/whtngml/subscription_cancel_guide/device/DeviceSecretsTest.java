package com.whtngml.subscription_cancel_guide.device;

import com.whtngml.subscription_cancel_guide.domain.DeviceSource;
import com.whtngml.subscription_cancel_guide.domain.IdentifierKind;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class DeviceSecretsTest {

    @Test
    void codeIsSixDigits() {
        for (int i = 0; i < 20; i++) {
            assertThat(DeviceSecrets.newCode()).matches("\\d{6}");
        }
    }

    @Test
    void tokenIsLongAndRandom() {
        String first = DeviceSecrets.newToken();
        assertThat(first.length()).isGreaterThanOrEqualTo(43);
        assertThat(first).isNotEqualTo(DeviceSecrets.newToken());
    }

    @Test
    void hashMatchesOnlyTheSameRaw() {
        String hash = DeviceSecrets.hash("123456");
        assertThat(hash).hasSize(64).doesNotContain("123456");
        assertThat(DeviceSecrets.matches("123456", hash)).isTrue();
        assertThat(DeviceSecrets.matches("123457", hash)).isFalse();
        assertThat(DeviceSecrets.matches(null, hash)).isFalse();
    }

    @Test
    void normalizesIdentifiers() {
        assertThat(IdentifierKind.normalize(IdentifierKind.WEB_DOMAIN, " https://www.Netflix.com/ ")).isEqualTo("netflix.com");
        assertThat(IdentifierKind.normalize(IdentifierKind.WEB_DOMAIN, "http://tving.com")).isEqualTo("tving.com");
        assertThat(IdentifierKind.normalize(IdentifierKind.ANDROID_PACKAGE, " com.netflix.mediaclient ")).isEqualTo("com.netflix.mediaclient");
    }

    @Test
    void sourceKinds() {
        assertThat(DeviceSource.ANDROID.kinds()).isEqualTo(Set.of(IdentifierKind.ANDROID_PACKAGE));
        assertThat(DeviceSource.BROWSER.kinds()).isEqualTo(Set.of(IdentifierKind.WEB_DOMAIN));
        assertThat(DeviceSource.WINDOWS.kinds()).isEqualTo(Set.of(IdentifierKind.WINDOWS_PROCESS, IdentifierKind.WEB_DOMAIN));
        assertThat(DeviceSource.MAC.kinds()).isEqualTo(Set.of(IdentifierKind.MAC_BUNDLE_ID, IdentifierKind.WEB_DOMAIN));
        assertThat(DeviceSource.IOS_SHORTCUT.kinds()).isEqualTo(Set.of(IdentifierKind.IOS_APP_NAME));
    }
}
