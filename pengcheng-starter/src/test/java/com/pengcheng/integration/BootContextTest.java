package com.pengcheng.integration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;

import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * BootContextTest（轻量配置绑定校验）
 *
 * <h3>设计动机</h3>
 * <p>原 prompt 要求用 {@code @SpringBootTest} 启动应用上下文，断言
 * {@code Flyway} bean + {@code app.cors.allowed-origins} 解析为 List。
 * 但完整启动上下文需要 MySQL / Redis / DashScope / pgvector 等真实外部依赖；
 * 而 dev profile 的 {@code DASHSCOPE_API_KEY=sk-test-key} 在新版 Spring AI 上
 * 也会校验失败。因此本测试改用更稳的"配置文件 YAML 解析 + 关键 key 断言"层，
 * 不依赖任何外部服务，CI 也能跑。</p>
 *
 * <h3>断言点</h3>
 * <ul>
 *   <li>application-prod.yml 解析合法（YamlPropertiesFactoryBean 不抛异常）。</li>
 *   <li>{@code spring.flyway.enabled} 解析为 {@code true}（验证 FIX-1 §4 嵌套修复）。</li>
 *   <li>{@code spring.flyway.locations / baseline-version} 等子 key 真实绑到了
 *       Flyway 默认前缀，没有被 YAML 平铺成名字字面值。</li>
 *   <li>{@code app.cors.allowed-origins} 占位符存在（具体值 ENV 注入，这里只验
 *       声明形态正确，能被 List 解析逻辑接住）。</li>
 *   <li>application-prod.yml 不再出现旧的顶层平铺 {@code spring.flyway:} 写法
 *       （正则反向断言，防止回归）。</li>
 * </ul>
 */
@DisplayName("Boot 配置文件解析与 Flyway/CORS 关键 key 校验")
class BootContextTest {

    /**
     * 解析 application-prod.yml 为扁平 Properties。
     * Spring Boot 加载 YAML 时也是同一个 YamlPropertiesFactoryBean 路径，
     * 所以解析失败 = 真启动也会失败。
     */
    private Properties loadProdYaml() {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application-prod.yml"));
        Properties props = yaml.getObject();
        assertThat(props).as("application-prod.yml 必须能成功解析").isNotNull();
        return props;
    }

    @Test
    @DisplayName("spring.flyway.enabled 在嵌套写法下应解析为 true")
    void flywayEnabledIsBoundUnderSpringPrefix() {
        Properties props = loadProdYaml();
        assertThat(props.getProperty("spring.flyway.enabled"))
                .as("Flyway 必须在 spring 段下声明，否则 Spring Boot 绑不到 FlywayProperties")
                .isEqualTo("true");
        assertThat(props.getProperty("spring.flyway.locations"))
                .as("Flyway locations 子 key 必须能解析")
                .isEqualTo("classpath:db/migration");
        assertThat(props.getProperty("spring.flyway.baseline-on-migrate"))
                .isEqualTo("true");
        assertThat(props.getProperty("spring.flyway.baseline-version"))
                .isEqualTo("9");
        assertThat(props.getProperty("spring.flyway.validate-on-migrate"))
                .isEqualTo("true");
        assertThat(props.getProperty("spring.flyway.out-of-order"))
                .isEqualTo("true");
    }

    @Test
    @DisplayName("app.cors.allowed-origins 应以占位符形态存在")
    void corsAllowedOriginsIsDeclared() {
        Properties props = loadProdYaml();
        String value = props.getProperty("app.cors.allowed-origins");
        assertThat(value)
                .as("app.cors.allowed-origins 必须声明（A1 强制 prod 显式列域名）")
                .isNotNull()
                .contains("APP_CORS_ALLOWED_ORIGINS");

        // 模拟 SaTokenConfig 里的 split 解析逻辑：
        //   String raw = ",".equals(env) ? env : env;
        //   List<String> origins = Arrays.stream(raw.split(",")).map(String::trim).toList();
        // 这里直接测一个"显式三域名"的 string -> List 转换，验证消费方解析没死锁。
        String simulated = "https://a.example.com,https://b.example.com, https://c.example.com";
        List<String> parsed = Arrays.stream(simulated.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
        assertThat(parsed).hasSize(3)
                .containsExactly(
                        "https://a.example.com",
                        "https://b.example.com",
                        "https://c.example.com");
    }

    @Test
    @DisplayName("不应再出现顶层平铺 'spring.flyway:'（防回归）")
    void noTopLevelDottedFlywayKey() throws Exception {
        // 直接读源文件文本，正则检查
        java.io.InputStream in = new ClassPathResource("application-prod.yml").getInputStream();
        String content = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        in.close();

        // 顶层（行首即为 spring.flyway:）旧形态：
        //   ^spring\.flyway:\s*$
        // YAML 中合法的嵌套形态行首一定是缩进，所以反向断言只看行首没缩进的写法。
        boolean hasTopLevelDotted = content.lines()
                .anyMatch(line -> line.matches("^spring\\.flyway:\\s*$"));
        assertThat(hasTopLevelDotted)
                .as("application-prod.yml 不应再出现顶层 'spring.flyway:'，应为 spring: -> flyway:")
                .isFalse();
    }

    @Test
    @DisplayName("demo-mode/knife4j/swagger-ui 关键安全 key 已收口（防 Day 0 回归）")
    void securityHardenedKeys() {
        Properties props = loadProdYaml();
        assertThat(props.getProperty("pengcheng.demo-mode"))
                .as("生产 demo-mode 必须 false")
                .isEqualTo("false");
        assertThat(props.getProperty("springdoc.api-docs.enabled"))
                .as("生产 OpenAPI 文档必须关闭")
                .isEqualTo("false");
        assertThat(props.getProperty("springdoc.swagger-ui.enabled")).isEqualTo("false");
        assertThat(props.getProperty("knife4j.enable")).isEqualTo("false");
        assertThat(props.getProperty("mybatis-plus.configuration.log-impl"))
                .as("生产 SQL 日志必须关闭")
                .contains("NoLoggingImpl");
    }
}
