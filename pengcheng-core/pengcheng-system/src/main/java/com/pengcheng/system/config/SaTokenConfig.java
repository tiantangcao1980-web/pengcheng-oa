package com.pengcheng.system.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.router.SaRouter;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Collections;
import java.util.List;

/**
 * Sa-Token配置
 *
 * <p>本类负责：
 * <ol>
 *     <li>登录拦截器配置：默认 {@code /api/**} 都需登录，仅显式允许必要的免登录端点（登录、注册、验证码、加密配置等）。</li>
 *     <li>CORS 配置：通过 {@code app.cors.allowed-origins} 配置项注入白名单。
 *         <ul>
 *             <li>未显式配置时（典型 dev/test）回退到允许任意来源（{@code *}）。</li>
 *             <li>生产环境必须显式声明源列表，否则浏览器会拒绝（{@code *} 与 {@code allowCredentials=true} 不兼容）。</li>
 *         </ul>
 *     </li>
 * </ol>
 */
@Configuration
public class SaTokenConfig implements WebMvcConfigurer {

    /**
     * CORS 允许来源（域名/origin pattern）。逗号分隔；未配置时为空列表。
     */
    @Value("${app.cors.allowed-origins:}")
    private List<String> allowedOrigins;

    /**
     * 注册Sa-Token拦截器
     *
     * <p>说明：</p>
     * <ul>
     *     <li>{@code /api/crypto/config}、{@code /api/crypto/publicKey} 是登录前必须可访问的公钥/AES 密钥握手端点，保留在免登录列表里；
     *         {@code /api/crypto/decrypt} 已要求登录 + {@code system:crypto:decrypt} 权限（见 CryptoController）。</li>
     *     <li>{@code /api/wopi/**} 的鉴权由 WopiController 自行处理（业务侧由任务 F-1 收口），故仍保留在免登录列表里。</li>
     * </ul>
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handler -> {
            // 登录校验 - 只拦截 /api/** 路径
            SaRouter.match("/api/**")
                    .notMatch(
                            "/api/auth/login",
                            "/api/auth/register",           // 用户注册
                            "/api/auth/captcha",            // 图片验证码
                            "/api/auth/sms-code",           // 短信验证码
                            "/api/app/auth/login",          // App端登录
                            "/api/app/auth/sms-code",       // App端短信验证码
                            "/api/wechat/miniprogram/**",   // 微信小程序接口
                            "/api/mall/home",               // 小程序首页
                            "/api/mall/login",              // 小程序登录
                            "/api/mall/loginByPhone",       // 小程序登录
                            "/api/crypto/config",           // 加密握手：公钥 + AES 密钥
                            "/api/crypto/publicKey",        // 加密握手：仅公钥
                            "/api/sys/config-group/public", // 公开配置
                            "/api/file/**",                 // 文件访问
                            "/api/files/**",                // 文件访问
                            "/api/wopi/**"                  // OnlyOffice WOPI 回调（鉴权由 WopiController 处理）
                    )
                    .check(r -> StpUtil.checkLogin());
        })).addPathPatterns("/api/**");  // 只拦截 API 路径，不拦截静态资源
    }

    /**
     * 跨域配置
     *
     * <p>白名单来源：{@code app.cors.allowed-origins}（List/逗号分隔）。
     * 未配置时回退为允许任意来源——仅适合本地开发/测试，
     * 生产环境必须在 application-prod.yml 显式列出域名。</p>
     */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        List<String> patterns = (allowedOrigins == null || allowedOrigins.isEmpty())
                ? Collections.singletonList("*")
                : allowedOrigins;
        registry.addMapping("/**")
                .allowedOriginPatterns(patterns.toArray(new String[0]))
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }
}
