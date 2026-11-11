package example.demo;

import com.scaffold.auth.AuthManager;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.auth.AuthUserLoader;
import com.scaffold.auth.model.LoginRequest;
import com.scaffold.auth.model.LoginUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.TreeMap;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "auth.jwt.secret=demo-integration-test-key-not-for-deployment",
        "auth.gateway.trust-secret=demo-test-trust"
})
@AutoConfigureMockMvc
class RecordControllerTest {
    private static final String PATH = "/api/demo/records";
    @Autowired MockMvc mvc;

    @Autowired AuthManager auth;

    private String bearer(String permission) {
        var request = new LoginRequest();
        request.setUsername(permission);
        request.setPassword("test-password");
        return "Bearer " + auth.login(request).getToken();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestAccountSource {
        @Bean
        AuthUserLoader accounts(PasswordEncoder encoder) {
            String password = encoder.encode("test-password");
            return name -> {
                if (!List.of("demo:record:list", "other:record:list").contains(name)) return null;
                var user = new LoginUser();
                user.setId(42L);
                user.setUsername(name);
                user.setPassword(password);
                user.setPermissions(List.of(name));
                return user;
            };
        }
    }

    @Test
    void absentOptionalEndpointRemainsNotFound() throws Exception {
        mvc.perform(get("/api/auth/captcha").header("X-Gateway-Secret", "demo-test-trust"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40004));
    }

    @Test
    void requiresGatewayAndToken() throws Exception {
        mvc.perform(get(PATH).header("Authorization", bearer("demo:record:list")))
                .andExpect(status().isForbidden());
        mvc.perform(get(PATH).header("X-Gateway-Secret", "demo-test-trust"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsAccountWithoutPermission() throws Exception {
        mvc.perform(get(PATH).header("X-Gateway-Secret", "demo-test-trust")
                        .header("Authorization", bearer("other:record:list")))
                .andExpect(jsonPath("$.code").value(40003));
    }

    @Test
    void supportsExternalAccountAndPreservesLargeIds() throws Exception {
        mvc.perform(get(PATH).param("page", "2").param("size", "1")
                        .header("X-Gateway-Secret", "demo-test-trust")
                        .header("Authorization", bearer("demo:record:list")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(23))
                .andExpect(jsonPath("$.data.pageNum").value(2))
                .andExpect(jsonPath("$.data.list[0].id").value("9007199254740994"));
    }

    @Test
    void boundsPageSizeAndHandlesHugePageNumber() throws Exception {
        var request = get(PATH).header("X-Gateway-Secret", "demo-test-trust")
                .header("Authorization", bearer("demo:record:list"));
        mvc.perform(request.param("size", "101")).andExpect(jsonPath("$.code").value(40000));
        mvc.perform(get(PATH).param("page", Long.toString(Long.MAX_VALUE))
                        .header("X-Gateway-Secret", "demo-test-trust")
                        .header("Authorization", bearer("demo:record:list")))
                .andExpect(jsonPath("$.data.list").isEmpty());
    }

    @Test
    void openApiMatchesFrontendContract() throws Exception {
        String body = mvc.perform(get("/v3/api-docs").header("X-Gateway-Secret", "demo-test-trust"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode document = new ObjectMapper().readTree(body);
        JsonNode operation = document.path("paths").path(PATH).path("get");
        if (operation.isMissingNode()) throw new AssertionError("Missing OpenAPI operation: GET " + PATH);
        var query = new TreeMap<String, String>();
        for (JsonNode param : operation.path("parameters")) {
            if (!"query".equals(param.path("in").asText())) {
                throw new AssertionError("Only query parameters are supported in this sample");
            }
            String name = identifier(param.path("name").asText());
            query.put(name, (param.path("required").asBoolean() ? ": " : "?: ")
                    + type(document, param.path("schema"), "", 0));
        }
        JsonNode response = operation.at("/responses/200/content/application~1json/schema");
        if (response.isMissingNode()) response = operation.at("/responses/200/content/*~1*/schema");
        StringBuilder output = new StringBuilder("""
                // Generated from demo-service OpenAPI. See docs/API_CONTRACTS.md.
                import type { FsRequest } from '@fs/request';

                export interface DemoRecordsQuery {
                """);
        query.forEach((name, field) -> output.append("  ").append(name).append(field).append(";\n"));
        output.append("}\n\nexport type DemoRecordsResponse = ")
                .append(type(document, response, "", 0)).append(";\n\n");
        output.append("""
                export type DemoRecordsPage = NonNullable<DemoRecordsResponse['data']>;

                export function getDemoRecords(request: Pick<FsRequest, 'get'>, params: DemoRecordsQuery) {
                """);
        output.append("  return request.get<DemoRecordsPage>('").append(PATH.substring("/api".length()))
                .append("', { params });\n}\n");

        Path contract = Path.of("..", "..", "frontend", "apps", "web-react", "src",
                "pages", "demo-records", "contract.generated.ts");
        if (Boolean.getBoolean("scaffold.updateDemoContract")) {
            Files.writeString(contract, output);
        } else {
            org.junit.jupiter.api.Assertions.assertEquals(output.toString(),
                    Files.readString(contract).replace("\r\n", "\n"),
                    "OpenAPI contract drift; see docs/API_CONTRACTS.md");
        }
    }

    private static String identifier(String value) {
        if (!value.matches("[A-Za-z_$][A-Za-z0-9_$]*")) {
            throw new AssertionError("Unsupported OpenAPI field: " + value);
        }
        return value;
    }

    // Intentionally limited to this sample's OpenAPI schema; fail rather than guessing.
    private static String type(JsonNode document, JsonNode schema, String indent, int depth) {
        if (depth > 12) throw new AssertionError("Recursive or deeply nested OpenAPI schema");
        for (String feature : List.of("oneOf", "anyOf", "allOf", "enum", "additionalProperties", "nullable")) {
            if (schema.has(feature)) throw new AssertionError("Unsupported schema keyword: " + feature);
        }
        if (schema.has("$ref")) {
            String ref = schema.path("$ref").asText();
            if (!ref.startsWith("#/components/schemas/")) throw new AssertionError("Unsupported reference: " + ref);
            return type(document, document.at(ref.substring(1)), indent, depth + 1);
        }
        return switch (schema.path("type").asText()) {
            case "string", "boolean", "number" -> schema.path("type").asText();
            case "integer" -> "number";
            case "array" -> type(document, schema.path("items"), indent, depth + 1) + "[]";
            case "object" -> {
                var required = new ArrayList<String>();
                schema.path("required").forEach(field -> required.add(field.asText()));
                var fields = new TreeMap<String, JsonNode>();
                schema.path("properties").fields().forEachRemaining(field ->
                        fields.put(identifier(field.getKey()), field.getValue()));
                if (fields.isEmpty()) throw new AssertionError("Expected a concrete object schema");
                String child = indent + "  ";
                StringBuilder result = new StringBuilder("{\n");
                fields.forEach((name, field) -> result.append(child).append(name)
                        .append(required.contains(name) ? ": " : "?: ")
                        .append(type(document, field, child, depth + 1)).append(";\n"));
                yield result.append(indent).append("}").toString();
            }
            default -> throw new AssertionError("Unsupported OpenAPI schema: " + schema);
        };
    }
}
