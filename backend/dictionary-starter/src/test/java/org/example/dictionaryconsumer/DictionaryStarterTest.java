package org.example.dictionaryconsumer;

import com.scaffold.dictionary.DictionaryAutoConfiguration;
import com.scaffold.dictionary.controller.DictItemController;
import com.scaffold.dictionary.controller.DictTypeController;
import com.scaffold.dictionary.mapper.DictTypeMapper;
import com.scaffold.dictionary.service.DictService;
import jakarta.servlet.Filter;
import org.apache.ibatis.annotations.Mapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DictionaryStarterTest {

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class ConsumerApplication {
    }

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withUserConfiguration(ConsumerApplication.class)
            .withPropertyValues("auth.jwt.secret=dictionary-consumer-test-secret-with-more-than-32-bytes")
            .withBean(DataSource.class, DriverManagerDataSource::new);

    @Test
    void discoversDictionaryAndHostMappersAndProtectsManagementEndpoints() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(DictTypeMapper.class).hasSingleBean(ConsumerMapper.class)
                    .hasSingleBean(DictService.class).hasSingleBean(DictTypeController.class);
            var mvc = MockMvcBuilders.webAppContextSetup(context.getSourceApplicationContext())
                    .addFilters(context.getBean("springSecurityFilterChain", Filter.class))
                    .build();
            mvc.perform(get("/api/dict-type/all")).andExpect(status().isUnauthorized());
        });
    }

    @Test
    void disablesOnlyDictionaryBeans() {
        runner.withPropertyValues(DictionaryAutoConfiguration.ENABLED_PROPERTY + "=false").run(context -> {
            assertThat(context).hasSingleBean(ConsumerMapper.class)
                    .doesNotHaveBean(DictTypeMapper.class).doesNotHaveBean(DictService.class)
                    .doesNotHaveBean(DictTypeController.class).doesNotHaveBean(DictItemController.class);
        });
    }
}

@Mapper
interface ConsumerMapper {
}
