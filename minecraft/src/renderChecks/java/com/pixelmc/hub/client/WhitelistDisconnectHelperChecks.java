package com.pixelmc.hub.client;

public final class WhitelistDisconnectHelperChecks {
    public static void main(String[] args) {
        String standard =
                "§6§lPixelMC 白名单\n"
                        + "§7你好，§bNewPlayer§7，你尚未加入服务器白名单\n"
                        + "§f为了快速且安全地核验身份，请将核验码交给服主\n"
                        + "§8[§e§lK7M-429§8]\n"
                        + "§c如果你并不在QQ群 §f[§b123456789§f] §c内，你的白名单将不予加入";
        var parsed = WhitelistDisconnectHelper.parse(standard);
        assertEquals("K7M-429", parsed.code(), "standard code");
        assertEquals("123456789", parsed.qqGroup(), "standard qq group");

        String noGroup = "PixelMC 白名单\n你好，Test，请将核验码交给服主\n[AB3-CD9]\n如果你并不在QQ群 [未配置] 内";
        var parsedNoGroup = WhitelistDisconnectHelper.parse(noGroup);
        assertEquals("AB3-CD9", parsedNoGroup.code(), "code when group unconfigured");
        assertEquals("", parsedNoGroup.qqGroup(), "unconfigured group must stay empty");

        String unrelated =
                "Connection lost\nTimed out after 30s [ERR-504]\nContact admin 123456789";
        var parsedUnrelated = WhitelistDisconnectHelper.parse(unrelated);
        assertEquals("", parsedUnrelated.code(), "unrelated disconnect must not match code");
        assertEquals("", parsedUnrelated.qqGroup(), "unrelated disconnect must not match group");

        System.out.println("WhitelistDisconnectHelperChecks passed.");
    }

    private static void assertEquals(String expected, String actual, String label) {
        if (!expected.equals(actual)) {
            throw new AssertionError(label + ": expected=" + expected + " actual=" + actual);
        }
    }
}
