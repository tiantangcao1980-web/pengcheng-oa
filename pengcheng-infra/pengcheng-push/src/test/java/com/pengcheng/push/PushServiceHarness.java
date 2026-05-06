package com.pengcheng.push;

import java.util.Map;

/**
 * 推送服务 harness（手动入口）。
 *
 * <p>历史上覆盖极光/友盟/个推三家"拒绝假成功"占位实现。
 * 由于这些实现已删除（未接通真实 SDK，徒增维护成本），本 harness 现在只验证
 * Console 兜底通路是否正常。
 *
 * <p>未来如接通阿里云 EMAS 或腾讯 TPNS 真实 SDK，应在这里加对应回归用例。
 */
public final class PushServiceHarness {

    private PushServiceHarness() {
    }

    public static void main(String[] args) {
        Map<String, String> extras = Map.of(
                "token", "token-value",
                "deviceId", "device-001",
                "traceId", "trace-1"
        );

        assertTrue(new ConsolePushService().pushToDevice("registration-003", "title", "content", extras),
                "Console push should always succeed");
        assertTrue(new ConsolePushService().pushToAll("title", "content", extras),
                "Console pushToAll should always succeed");

        System.out.println("PushServiceHarness OK");
    }

    private static void assertTrue(boolean value, String message) {
        if (!value) {
            throw new IllegalStateException(message);
        }
    }
}
