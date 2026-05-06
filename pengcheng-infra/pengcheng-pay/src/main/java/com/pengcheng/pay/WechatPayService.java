package com.pengcheng.pay;

import cn.hutool.core.util.IdUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.pengcheng.common.feature.FeatureFlags;
import com.pengcheng.system.helper.SystemConfigHelper;
import com.wechat.pay.java.core.Config;
import com.wechat.pay.java.core.RSAAutoCertificateConfig;
import com.wechat.pay.java.service.payments.nativepay.NativePayService;
import com.wechat.pay.java.service.payments.nativepay.model.Amount;
import com.wechat.pay.java.service.payments.nativepay.model.PrepayRequest;
import com.wechat.pay.java.service.payments.nativepay.model.PrepayResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.Map;

/**
 * 微信支付服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = FeatureFlags.WECHAT_PAY_PREFIX, name = FeatureFlags.ENABLED, havingValue = "true")
public class WechatPayService extends AbstractPayService {

    private final SystemConfigHelper configHelper;

    @Override
    public Map<String, String> createTestOrder() {
        Map<String, String> result = new HashMap<>();
        String orderNo = "WX" + IdUtil.getSnowflakeNextIdStr();
        result.put("orderNo", orderNo);

        try {
            JsonNode config = PaymentConfigSupport.getProviderConfig(configHelper, "wechatPay");
            if (config == null) {
                throw new RuntimeException("微信支付配置不存在");
            }

            boolean enabled = PaymentConfigSupport.getBoolean(config, "enabled", false);
            if (!enabled) {
                throw new RuntimeException("微信支付未启用");
            }

            String mchId = PaymentConfigSupport.getString(config, "mchId");
            String appId = PaymentConfigSupport.getString(config, "appId");
            String apiV3Key = PaymentConfigSupport.getString(config, "apiV3Key");
            String privateKey = PaymentConfigSupport.getString(config, "privateKey");
            String certSerialNo = PaymentConfigSupport.getString(config, "certSerialNo");
            String notifyUrl = PaymentConfigSupport.getString(config, "notifyUrl");

            if (mchId.isEmpty() || appId.isEmpty() || apiV3Key.isEmpty() || privateKey.isEmpty()) {
                throw new RuntimeException("微信支付配置不完整，请检查商户号、AppID、APIv3密钥、商户私钥");
            }

            // 构建配置
            Config wechatConfig = new RSAAutoCertificateConfig.Builder()
                    .merchantId(mchId)
                    .privateKey(privateKey)
                    .merchantSerialNumber(certSerialNo)
                    .apiV3Key(apiV3Key)
                    .build();

            // 创建Native支付服务
            NativePayService service = new NativePayService.Builder().config(wechatConfig).build();

            // 构建请求
            PrepayRequest request = new PrepayRequest();
            request.setAppid(appId);
            request.setMchid(mchId);
            request.setDescription("支付测试订单");
            request.setOutTradeNo(orderNo);
            request.setNotifyUrl(notifyUrl);

            Amount amount = new Amount();
            amount.setTotal(1); // 1分钱
            amount.setCurrency("CNY");
            request.setAmount(amount);

            // 调用接口
            PrepayResponse response = service.prepay(request);
            String codeUrl = response.getCodeUrl();

            // 生成二维码
            String qrcode = generateQRCode(codeUrl);
            result.put("qrcode", qrcode);
            result.put("payUrl", codeUrl);

            log.info("微信支付测试订单创建成功: orderNo={}, codeUrl={}", orderNo, codeUrl);

        } catch (Exception e) {
            log.error("创建微信支付测试订单失败", e);
            throw new RuntimeException("创建微信支付测试订单失败: " + e.getMessage());
        }

        return result;
    }

    /**
     * 创建小程序支付订单
     */
    public Map<String, String> createMiniProgramOrder(String orderNo, java.math.BigDecimal amount, String description, String openId) {
        Map<String, String> result = new HashMap<>();

        try {
            JsonNode config = PaymentConfigSupport.getProviderConfig(configHelper, "wechatPay");
            if (config == null) {
                throw new RuntimeException("微信支付配置不存在");
            }

            boolean enabled = PaymentConfigSupport.getBoolean(config, "enabled", false);
            if (!enabled) {
                throw new RuntimeException("微信支付未启用");
            }

            String mchId = PaymentConfigSupport.getString(config, "mchId");
            String appId = configHelper.getMiniProgramAppId();
            if (appId == null || appId.isBlank()) {
                appId = PaymentConfigSupport.getString(config, "appId");
            }
            String apiV3Key = PaymentConfigSupport.getString(config, "apiV3Key");
            String privateKey = PaymentConfigSupport.getString(config, "privateKey");
            String certSerialNo = PaymentConfigSupport.getString(config, "certSerialNo");
            String notifyUrl = PaymentConfigSupport.getString(config, "notifyUrl");

            if (mchId.isEmpty() || appId.isEmpty() || apiV3Key.isEmpty() || privateKey.isEmpty()) {
                throw new RuntimeException("微信支付配置不完整");
            }

            // 构建配置
            Config wechatConfig = new RSAAutoCertificateConfig.Builder()
                    .merchantId(mchId)
                    .privateKey(privateKey)
                    .merchantSerialNumber(certSerialNo)
                    .apiV3Key(apiV3Key)
                    .build();

            // 创建JSAPI支付服务
            com.wechat.pay.java.service.payments.jsapi.JsapiService jsapiService =
                new com.wechat.pay.java.service.payments.jsapi.JsapiService.Builder()
                    .config(wechatConfig)
                    .build();

            // 构建请求
            com.wechat.pay.java.service.payments.jsapi.model.PrepayRequest request =
                new com.wechat.pay.java.service.payments.jsapi.model.PrepayRequest();
            request.setAppid(appId);
            request.setMchid(mchId);
            request.setDescription(description);
            request.setOutTradeNo(orderNo);
            request.setNotifyUrl(notifyUrl);

            com.wechat.pay.java.service.payments.jsapi.model.Amount jsapiAmount =
                new com.wechat.pay.java.service.payments.jsapi.model.Amount();
            // 元→分：先标准化到 2 位精度（HALF_EVEN 银行家舍入），再 movePointRight 转分。
            // intValueExact 在超出 int 范围时抛 ArithmeticException，避免静默截断（旧 intValue() 的 bug）。
            jsapiAmount.setTotal(toFen(amount));
            jsapiAmount.setCurrency("CNY");
            request.setAmount(jsapiAmount);

            com.wechat.pay.java.service.payments.jsapi.model.Payer payer =
                new com.wechat.pay.java.service.payments.jsapi.model.Payer();
            payer.setOpenid(openId);
            request.setPayer(payer);

            // 调用接口获取预支付ID
            com.wechat.pay.java.service.payments.jsapi.model.PrepayResponse response = jsapiService.prepay(request);
            String prepayId = response.getPrepayId();

            // 生成小程序支付参数
            long timestamp = System.currentTimeMillis() / 1000;
            String nonceStr = cn.hutool.core.util.IdUtil.fastSimpleUUID();
            String packageStr = "prepay_id=" + prepayId;

            // 生成签名
            String signStr = appId + "\n" + timestamp + "\n" + nonceStr + "\n" + packageStr + "\n";
            java.security.Signature sign = java.security.Signature.getInstance("SHA256withRSA");
            java.security.KeyFactory keyFactory = java.security.KeyFactory.getInstance("RSA");

            // 解析私钥
            String privateKeyContent = privateKey
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
            byte[] keyBytes = java.util.Base64.getDecoder().decode(privateKeyContent);
            java.security.spec.PKCS8EncodedKeySpec keySpec = new java.security.spec.PKCS8EncodedKeySpec(keyBytes);
            java.security.PrivateKey key = keyFactory.generatePrivate(keySpec);

            sign.initSign(key);
            sign.update(signStr.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            String paySign = java.util.Base64.getEncoder().encodeToString(sign.sign());

            result.put("timeStamp", String.valueOf(timestamp));
            result.put("nonceStr", nonceStr);
            result.put("package", packageStr);
            result.put("signType", "RSA");
            result.put("paySign", paySign);

            log.info("小程序支付订单创建成功: orderNo={}", orderNo);

        } catch (Exception e) {
            log.error("创建小程序支付订单失败", e);
            throw new RuntimeException("创建小程序支付订单失败: " + e.getMessage());
        }

        return result;
    }

    @Override
    public String getPayType() {
        return "wechat";
    }

    @Override
    public String getPayTypeName() {
        return "微信支付";
    }

    /**
     * 查询订单状态
     */
    public Map<String, Object> queryOrder(String orderNo) {
        Map<String, Object> result = new HashMap<>();
        
        try {
            JsonNode config = PaymentConfigSupport.getProviderConfig(configHelper, "wechatPay");
            if (config == null) {
                throw new RuntimeException("微信支付配置不存在");
            }
            
            Config wechatConfig = buildWechatConfig(config);
            
            NativePayService nativePayService =
                new NativePayService.Builder()
                    .config(wechatConfig)
                    .build();
            
            com.wechat.pay.java.service.payments.nativepay.model.QueryOrderByOutTradeNoRequest request =
                new com.wechat.pay.java.service.payments.nativepay.model.QueryOrderByOutTradeNoRequest();
            request.setMchid(PaymentConfigSupport.getString(config, "mchId"));
            request.setOutTradeNo(orderNo);
            
            com.wechat.pay.java.service.payments.model.Transaction transaction = 
                nativePayService.queryOrderByOutTradeNo(request);
            
            result.put("tradeState", transaction.getTradeState().name());
            result.put("transactionId", transaction.getTransactionId());
            result.put("amount", transaction.getAmount().getTotal());
            
        } catch (Exception e) {
            log.error("查询订单失败：{}", orderNo, e);
            throw new RuntimeException("查询失败：" + e.getMessage());
        }
        
        return result;
    }

    /**
     * 申请退款（Integer 入参为分；保持向后兼容）。
     */
    public Map<String, Object> refund(String outTradeNo, String outRefundNo,
                                       Integer amount, String reason) {
        Map<String, Object> result = new HashMap<>();
        if (amount == null || amount <= 0) {
            throw new IllegalArgumentException("退款金额（分）必须大于 0");
        }

        try {
            JsonNode config = PaymentConfigSupport.getProviderConfig(configHelper, "wechatPay");
            if (config == null) {
                throw new RuntimeException("微信支付配置不存在");
            }

            Config wechatConfig = buildWechatConfig(config);
            
            com.wechat.pay.java.service.refund.RefundService refundService =
                new com.wechat.pay.java.service.refund.RefundService.Builder()
                    .config(wechatConfig)
                    .build();
            
            com.wechat.pay.java.service.refund.model.CreateRequest request =
                new com.wechat.pay.java.service.refund.model.CreateRequest();
            request.setOutTradeNo(outTradeNo);
            request.setOutRefundNo(outRefundNo);
            request.setReason(reason);
            
            com.wechat.pay.java.service.refund.model.AmountReq amountObj =
                new com.wechat.pay.java.service.refund.model.AmountReq();
            amountObj.setTotal(amount.longValue());
            amountObj.setRefund(amount.longValue());
            amountObj.setCurrency("CNY");
            request.setAmount(amountObj);
            
            com.wechat.pay.java.service.refund.model.Refund refund = 
                refundService.create(request);
            
            result.put("refundId", refund.getRefundId());
            result.put("status", refund.getStatus().name());
            
        } catch (Exception e) {
            log.error("申请退款失败", e);
            throw new RuntimeException("退款失败：" + e.getMessage());
        }
        
        return result;
    }

    /**
     * BigDecimal 元→int 分。
     * <p>使用 {@link RoundingMode#HALF_EVEN}（银行家舍入）显式控制 2 位精度，
     * 再 movePointRight(2) 安全转分；超过 int 范围时 {@code intValueExact} 抛异常。
     * 替换原 {@code amount.multiply(BigDecimal(100)).intValue()} —— 后者会把 1.005 截断为 100 分。
     */
    static int toFen(BigDecimal yuan) {
        if (yuan == null) {
            throw new IllegalArgumentException("金额不能为空");
        }
        if (yuan.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("金额必须大于 0");
        }
        return yuan.setScale(2, RoundingMode.HALF_EVEN)
                .movePointRight(2)
                .intValueExact();
    }

    /**
     * 构建微信支付配置
     */
    private Config buildWechatConfig(JsonNode config) {
        String mchId = PaymentConfigSupport.getString(config, "mchId");
        String apiV3Key = PaymentConfigSupport.getString(config, "apiV3Key");
        String privateKey = PaymentConfigSupport.getString(config, "privateKey");
        String certSerialNo = PaymentConfigSupport.getString(config, "certSerialNo");
        
        return new RSAAutoCertificateConfig.Builder()
            .merchantId(mchId)
            .privateKey(privateKey)
            .merchantSerialNumber(certSerialNo)
            .apiV3Key(apiV3Key)
            .build();
    }
}
