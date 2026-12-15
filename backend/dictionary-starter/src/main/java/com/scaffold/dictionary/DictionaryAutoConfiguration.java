package com.scaffold.dictionary;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.scaffold.dictionary.controller.DictItemController;
import com.scaffold.dictionary.controller.DictTypeController;
import com.scaffold.dictionary.mapper.DictItemMapper;
import com.scaffold.dictionary.mapper.DictTypeMapper;
import com.scaffold.dictionary.service.DictService;
import com.scaffold.dictionary.service.impl.DictServiceImpl;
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
public class DictionaryAutoConfiguration {
    public static final String ENABLED_PROPERTY = "scaffold.management.dictionary.enabled";

    public DictionaryAutoConfiguration(@Value("${" + ENABLED_PROPERTY + ":true}") String enabled) {
        if (!"true".equalsIgnoreCase(enabled) && !"false".equalsIgnoreCase(enabled)) {
            throw new IllegalArgumentException(ENABLED_PROPERTY + " must be true or false");
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(name = ENABLED_PROPERTY, havingValue = "true", matchIfMissing = true)
    @MapperScan(basePackageClasses = DictTypeMapper.class, annotationClass = Mapper.class)
    static class DictionaryConfiguration {

        @Bean
        @ConditionalOnMissingBean(DictService.class)
        DictService dictionaryService(DictTypeMapper types, DictItemMapper items) {
            return new DictServiceImpl(types, items);
        }

        @Bean
        @ConditionalOnMissingBean(MybatisPlusInterceptor.class)
        MybatisPlusInterceptor dictionaryPagination() {
            var interceptor = new MybatisPlusInterceptor();
            interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
            return interceptor;
        }

        @Configuration(proxyBeanMethods = false)
        @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
        @Import({DictTypeController.class, DictItemController.class})
        static class DictionaryWebConfiguration {
        }
    }
}
