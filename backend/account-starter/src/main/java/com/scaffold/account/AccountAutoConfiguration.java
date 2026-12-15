package com.scaffold.account;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.scaffold.account.config.MyBatisMetaObjectHandler;
import com.scaffold.account.controller.PermissionController;
import com.scaffold.account.controller.PermissionGroupController;
import com.scaffold.account.controller.RoleController;
import com.scaffold.account.controller.UserAdminController;
import com.scaffold.account.mapper.UserMapper;
import com.scaffold.account.service.RbacService;
import com.scaffold.account.service.UserService;
import com.scaffold.account.service.impl.AccountPasswords;
import com.scaffold.account.service.impl.AssociationIds;
import com.scaffold.account.service.impl.PermissionGroupServiceImpl;
import com.scaffold.account.service.impl.PermissionServiceImpl;
import com.scaffold.account.service.impl.RbacServiceImpl;
import com.scaffold.account.service.impl.RoleServiceImpl;
import com.scaffold.account.service.impl.UserAdminServiceImpl;
import com.scaffold.account.service.impl.UserServiceImpl;
import com.scaffold.auth.AuthUserLoader;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;

@AutoConfiguration(after = MybatisPlusAutoConfiguration.class)
@MapperScan(basePackageClasses = UserMapper.class, annotationClass = Mapper.class)
@Import(RbacServiceImpl.class)
public class AccountAutoConfiguration {
    public static final String ADMIN_ENABLED = "scaffold.management.account-admin.enabled";

    public AccountAutoConfiguration(@Value("${" + ADMIN_ENABLED + ":false}") String adminEnabled) {
        if (!"true".equalsIgnoreCase(adminEnabled) && !"false".equalsIgnoreCase(adminEnabled)) {
            throw new IllegalArgumentException(ADMIN_ENABLED + " must be true or false");
        }
    }

    @Bean
    AccountPasswords accountPasswords(UserMapper users, PasswordEncoder encoder) {
        return new AccountPasswords(users, encoder);
    }

    @Bean
    @ConditionalOnMissingBean(UserService.class)
    UserService accountUserService(UserMapper users, RbacService rbac, AccountPasswords passwords) {
        return new UserServiceImpl(users, rbac, passwords);
    }

    @Bean
    @ConditionalOnMissingBean(AuthUserLoader.class)
    AuthUserLoader accountUserLoader(UserService users) {
        return users::loadUserByUsername;
    }

    @Bean
    @ConditionalOnMissingBean(MetaObjectHandler.class)
    MetaObjectHandler accountMetaObjectHandler() {
        return new MyBatisMetaObjectHandler();
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(name = ADMIN_ENABLED, havingValue = "true")
    @Import({UserAdminServiceImpl.class, RoleServiceImpl.class, PermissionServiceImpl.class, PermissionGroupServiceImpl.class})
    static class AdminConfiguration {
        @Bean
        AssociationIds associationIds(SqlSessionFactory factory) {
            return new AssociationIds(GlobalConfigUtils.getGlobalConfig(factory.getConfiguration()).getIdentifierGenerator());
        }

        @Bean
        @ConditionalOnMissingBean(MybatisPlusInterceptor.class)
        MybatisPlusInterceptor accountPagination() {
            var interceptor = new MybatisPlusInterceptor();
            interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
            return interceptor;
        }

        @Configuration(proxyBeanMethods = false)
        @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
        @Import({UserAdminController.class, RoleController.class, PermissionController.class, PermissionGroupController.class})
        static class AdminWebConfiguration {
        }
    }
}
