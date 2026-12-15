package com.scaffold.user.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.auth.AuthAutoConfiguration;
import com.scaffold.auth.AuthManager;
import com.scaffold.auth.model.UserInfo;
import com.scaffold.account.AccountAutoConfiguration;
import com.scaffold.account.dto.ProfileUpdateRequest;
import com.scaffold.account.entity.User;
import com.scaffold.account.enums.EnableStatus;
import com.scaffold.account.service.RbacService;
import com.scaffold.account.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.autoconfigure.security.servlet.ManagementWebSecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(classes = ProfileContractTest.ControllerContext.class, properties = {
        "spring.cloud.nacos.discovery.enabled=false",
        "spring.cloud.nacos.discovery.register-enabled=false",
        "scaffold.management.dictionary.enabled=false",
        "scaffold.management.audit.enabled=false",
        "springdoc.api-docs.enabled=true"
})
@AutoConfigureMockMvc(addFilters = false)
class ProfileContractTest {
    private static final String PROFILE = "/api/user/profile";
    private static final String CLIENT_PATH = PROFILE.substring("/api".length());
    private static final long USER_ID = 9007199254740993L;

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = {
            DataSourceAutoConfiguration.class, SecurityAutoConfiguration.class,
            ManagementWebSecurityAutoConfiguration.class, AuthAutoConfiguration.class, AccountAutoConfiguration.class
    })
    @Import(UserController.class)
    static class ControllerContext {}

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockBean UserService users;
    @MockBean AuthManager auth;
    @MockBean RbacService rbac;

    @Test
    void getAndPutMatchSharedFrontendContract() throws Exception {
        String body = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode document = json.readTree(body);
        JsonNode operations = document.path("paths").path(PROFILE);
        JsonNode read = response(document, operations.path("get"));
        JsonNode update = response(document, operations.path("put"));
        assertEquals(read, update, "GET and PUT profile must expose the same response");
        JsonNode request = resolve(document,
                operations.path("put").at("/requestBody/content/application~1json/schema"));
        String details = fields(document, read.path("properties").path("data"));
        String payload = fields(document, request);
        String output = """
                // Generated from user-service OpenAPI. See docs/API_CONTRACTS.md.
                import type { FsRequest } from './index';

                export interface ProfileDetails {
                %s}

                export interface ProfileUpdateRequest {
                %s}

                export function getProfile(request: Pick<FsRequest, 'get'>) {
                  return request.get<ProfileDetails>('%s');
                }

                export function updateProfile(request: Pick<FsRequest, 'put'>, data: ProfileUpdateRequest) {
                  return request.put<ProfileDetails>('%s', data);
                }
                """.formatted(details, payload, CLIENT_PATH, CLIENT_PATH);
        Path contract = Path.of("..", "..", "frontend", "packages", "request", "src", "profile.generated.ts");
        if (Boolean.getBoolean("scaffold.updateProfileContract")) {
            Files.writeString(contract, output);
        } else {
            assertEquals(output, Files.readString(contract).replace("\r\n", "\n"),
                    "Profile OpenAPI contract drift; see docs/API_CONTRACTS.md");
        }
    }

    @Test
    void actualProfileResponsesPreserveLargeIdsAndHideCredentials() throws Exception {
        var info = new UserInfo();
        info.setId(USER_ID);
        when(auth.getTokenHeaderName()).thenReturn("Authorization");
        when(auth.parseToken("Bearer fixture")).thenReturn("fixture");
        when(auth.getLoginUser("fixture")).thenReturn(info);
        var user = new User();
        user.setId(USER_ID);
        user.setUsername("fixture");
        user.setPassword("must-not-be-serialized");
        user.setNickname("Updated");
        user.setStatus(EnableStatus.ENABLED);
        when(users.getProfile(USER_ID)).thenReturn(user);
        when(users.updateProfile(USER_ID, new ProfileUpdateRequest("Updated", null, null))).thenReturn(user);

        mvc.perform(get(PROFILE).header("Authorization", "Bearer fixture"))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").value(Long.toString(USER_ID)))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.email").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.password").doesNotHaveJsonPath());
        mvc.perform(put(PROFILE).header("Authorization", "Bearer fixture")
                        .contentType("application/json").content("{\"nickname\":\"Updated\"}"))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.nickname").value("Updated"))
                .andExpect(jsonPath("$.data.id").value(Long.toString(USER_ID)))
                .andExpect(jsonPath("$.data.password").doesNotHaveJsonPath());
        verify(users).updateProfile(USER_ID, new ProfileUpdateRequest("Updated", null, null));

        user.setId(42L);
        mvc.perform(get(PROFILE).header("Authorization", "Bearer fixture"))
                .andExpect(jsonPath("$.data.id").isNumber())
                .andExpect(jsonPath("$.data.id").value(42));
    }

    private static JsonNode response(JsonNode document, JsonNode operation) {
        assertFalse(operation.isMissingNode(), "Missing profile operation");
        JsonNode schema = operation.at("/responses/200/content/*~1*/schema");
        if (schema.isMissingNode()) schema = operation.at("/responses/200/content/application~1json/schema");
        return resolve(document, schema);
    }

    private static JsonNode resolve(JsonNode document, JsonNode schema) {
        if (schema.has("$ref")) {
            String ref = schema.path("$ref").asText();
            assertTrue(ref.startsWith("#/components/schemas/"), "Expected local schema reference");
            schema = document.at(ref.substring(1));
        }
        assertFalse(schema.isMissingNode(), "OpenAPI schema is missing");
        return schema;
    }

    private static String fields(JsonNode document, JsonNode schema) {
        schema = resolve(document, schema);
        var properties = new TreeMap<String, JsonNode>();
        schema.path("properties").fields().forEachRemaining(field ->
                properties.put(field.getKey(), field.getValue()));
        assertFalse(properties.isEmpty(), "Expected a concrete profile schema");
        JsonNode required = schema.path("required");
        return properties.entrySet().stream().map(field -> {
            String name = field.getKey();
            assertTrue(name.matches("[A-Za-z_$][A-Za-z0-9_$]*"), "Unsupported field: " + name);
            boolean mandatory = StreamSupport.stream(required.spliterator(), false)
                    .anyMatch(value -> name.equals(value.asText()));
            return "  " + name + (mandatory ? ": " : "?: ")
                    + scalar(document, field.getValue()) + ";\n";
        }).collect(Collectors.joining());
    }

    // This contract is flat; deliberately reject unsupported shapes.
    private static String scalar(JsonNode document, JsonNode schema) {
        schema = resolve(document, schema);
        String type;
        if (schema.has("oneOf")) {
            type = StreamSupport.stream(schema.path("oneOf").spliterator(), false)
                    .map(value -> scalar(document, value)).distinct().sorted().collect(Collectors.joining(" | "));
        } else {
            type = switch (schema.path("type").asText()) {
                case "integer", "number" -> "number";
                case "string" -> "string";
                case "boolean" -> "boolean";
                default -> throw new AssertionError("Unsupported profile field: " + schema);
            };
        }
        return schema.path("nullable").asBoolean() ? type + " | null" : type;
    }
}
