package com.scaffold.audit.log;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.scaffold.audit.controller.LoginLogController;
import com.scaffold.audit.controller.OperationLogController;
import com.scaffold.audit.mapper.LoginLogMapper;
import com.scaffold.audit.mapper.OperationLogMapper;
import com.scaffold.audit.service.impl.LoginLogServiceImpl;
import com.scaffold.audit.service.impl.OperationLogServiceImpl;
import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

@AutoConfiguration(after = MybatisPlusAutoConfiguration.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class AuditAutoConfiguration {
    public static final String ENABLED_PROPERTY = "scaffold.management.audit.enabled";

    public AuditAutoConfiguration(@Value("${" + ENABLED_PROPERTY + ":true}") String enabled) {
        if (!"true".equalsIgnoreCase(enabled) && !"false".equalsIgnoreCase(enabled)) {
            throw new IllegalArgumentException(ENABLED_PROPERTY + " must be true or false");
        }
    }

    @Bean
    @ConditionalOnProperty(name = ENABLED_PROPERTY, havingValue = "false")
    @ConditionalOnMissingBean(LoginAudit.class)
    LoginAudit disabledLoginAudit() {
        return new DisabledLoginAudit();
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(name = ENABLED_PROPERTY, havingValue = "true", matchIfMissing = true)
    @MapperScan(basePackageClasses = LoginLogMapper.class, annotationClass = Mapper.class)
    @Import({OperationLogAspect.class, LoginLogController.class, OperationLogController.class,
            LoginLogServiceImpl.class, OperationLogServiceImpl.class})
    static class EnabledAuditConfiguration {

        @Bean
        AuditLogExecutor auditLogExecutor() {
            return new AuditLogExecutor();
        }

        @Bean
        @ConditionalOnMissingBean(LoginAudit.class)
        LoginLogRecorder loginLogRecorder(LoginLogMapper mapper, AuditLogExecutor executor,
                                         @Value("${scaffold.client-ip.trusted-proxy-count:1}") int trustedProxyCount) {
            return new LoginLogRecorder(mapper, executor::execute, trustedProxyCount);
        }

        @Bean
        OperationLogRecorder operationLogRecorder(OperationLogMapper mapper, AuditLogExecutor executor) {
            return new OperationLogRecorder(mapper, executor::execute);
        }

        @Bean
        @ConditionalOnMissingBean(MybatisPlusInterceptor.class)
        MybatisPlusInterceptor auditPagination() {
            var interceptor = new MybatisPlusInterceptor();
            interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
            return interceptor;
        }
    }
}
