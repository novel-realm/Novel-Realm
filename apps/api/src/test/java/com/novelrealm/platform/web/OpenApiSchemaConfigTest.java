package com.novelrealm.platform.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.annotation.Annotation;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springdoc.core.customizers.PropertyCustomizer;
import org.springframework.http.MediaType;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;

class OpenApiSchemaConfigTest {

    @Test
    void errorCodesAreOpenStringsWithTheirStatusesAndNamedArguments() {
        OpenAPI openApi = api(Map.of());
        new OpenApiSchemaConfig().schemaConventions().customise(openApi);
        Map<String, Map<String, Object>> expected = new LinkedHashMap<>();
        ErrorCatalog.codes().forEach((name, code) -> expected.put(name,
                Map.of("status", code.status().value(), "args", code.args())));

        for (String body : List.of("ErrorResponse", "ValidationErrorResponse", "FieldViolation")) {
            Schema<?> component = schema(openApi, body);
            Schema<?> code = Objects.requireNonNull(component.getProperties().get("code"));
            assertThat(code.getType()).isEqualTo("string");
            assertThat(code.getEnum()).isNull();
            assertThat(code.getExtensions()).containsEntry("x-error-codes", expected);
            assertThat(component.getRequired()).contains("code", "args");
        }
    }

    @Test
    void everyPropertyOfAnAnsweredBodyIsRequiredEvenANullableOne() {
        OpenAPI openApi = api(Map.of(
                "PageResponseNoteResponse", new ObjectSchema()
                        .addProperty("content", new ArraySchema().items(reference("NoteResponse"))),
                "NoteResponse", new ObjectSchema()
                        .addProperty("id", new IntegerSchema())
                        .addProperty("coverUrl", new StringSchema().nullable(true))));

        OpenApiSchemaConfig.requireProperties(openApi);

        assertThat(schema(openApi, "PageResponseNoteResponse").getRequired()).containsExactly("content");
        assertThat(schema(openApi, "NoteResponse").getRequired()).containsExactlyInAnyOrder("id", "coverUrl");
    }

    @Test
    void aPropertyLeftOutWhenNullIsNotRequiredAndLosesItsMark() {
        Schema<?> marked = new IntegerSchema().nullable(true);
        marked.addExtension(OpenApiSchemaConfig.OPTIONAL_PROPERTY, true);
        OpenAPI openApi = api(Map.of("PageResponseNoteResponse", new ObjectSchema()
                .addProperty("page", new IntegerSchema())
                .addProperty("total", marked)));

        OpenApiSchemaConfig.requireProperties(openApi);

        Schema<?> page = schema(openApi, "PageResponseNoteResponse");
        assertThat(page.getRequired()).containsExactly("page");
        assertThat(marked.getExtensions()).isNull();
    }

    @Test
    void anOptionalListDoesNotPublishItsInternalMarkOnTheItems() {
        var id = new IntegerSchema();
        id.addExtension(OpenApiSchemaConfig.OPTIONAL_PROPERTY, true);
        id.addExtension("x-unit", "member");
        var ids = new ArraySchema().items(id).nullable(true);
        ids.addExtension(OpenApiSchemaConfig.OPTIONAL_PROPERTY, true);
        var openApi = api(Map.of("AddNoteRequest", new ObjectSchema()
                .addProperty("text", new StringSchema()).addProperty("mentionedUserIds", ids)));

        OpenApiSchemaConfig.requireProperties(openApi);

        assertThat(schema(openApi, "AddNoteRequest").getRequired()).containsExactly("text");
        assertThat(ids.getExtensions()).isNull();
        assertThat(id.getExtensions()).containsOnlyKeys("x-unit");
    }

    @Test
    void aPropertyLeftOutByJacksonIsMarked() throws NoSuchFieldException {
        PropertyCustomizer customizer = new OpenApiSchemaConfig().optionalProperty();
        Annotation[] omitted = Counted.class.getDeclaredField("total").getAnnotations();
        Annotation[] written = Counted.class.getDeclaredField("page").getAnnotations();

        Schema<?> total = customizer.customize(new IntegerSchema(), new AnnotatedType().ctxAnnotations(omitted));
        Schema<?> page = customizer.customize(new IntegerSchema(), new AnnotatedType().ctxAnnotations(written));

        assertThat(total.getExtensions()).containsEntry(OpenApiSchemaConfig.OPTIONAL_PROPERTY, true);
        assertThat(page.getExtensions()).isNull();
    }

    @Test
    void anOmittedNestedRecordKeepsItsReferenceWithoutBecomingRequired() throws NoSuchFieldException {
        Annotation[] omitted = Counted.class.getDeclaredField("total").getAnnotations();
        var reference = reference("NoteResponse").nullable(true);
        var nested = new OpenApiSchemaConfig().optionalProperty().customize(reference, new AnnotatedType().ctxAnnotations(omitted));
        var api = api(Map.of("PageResponseNoteResponse", new ObjectSchema()
                .addProperty("page", new IntegerSchema()).addProperty("note", nested)));

        OpenApiSchemaConfig.requireProperties(api);

        assertThat(schema(api, "PageResponseNoteResponse").getRequired()).containsExactly("page");
        assertThat(nested.getAllOf()).containsExactly(reference);
        assertThat(nested.getNullable()).isTrue();
        assertThat(nested.getExtensions()).isNull();
    }

    @Test
    void aBodyOnlySentRequiresItsPropertiesThatAreNotNullable() {
        OpenAPI openApi = api(Map.of(
                "PageResponseNoteResponse", new ObjectSchema().addProperty("page", new IntegerSchema()),
                "AddNoteRequest", new ObjectSchema()
                        .addProperty("novelId", new IntegerSchema())
                        .addProperty("text", new StringSchema().nullable(true))
                        .addProperty("status", new Schema<>().nullable(true).allOf(List.of(reference("NoteStatus"))))));

        OpenApiSchemaConfig.requireProperties(openApi);

        assertThat(schema(openApi, "AddNoteRequest").getRequired()).containsExactly("novelId");
    }

    @Test
    void anExplicitlyOptionalFieldMayBeAbsentOnAnOlderServer() throws NoSuchFieldException {
        var field = Counted.class.getDeclaredField("next");
        Schema<?> property = new OpenApiSchemaConfig().optionalProperty().customize(reference("Count"),
                new AnnotatedType().ctxAnnotations(field.getAnnotations()));

        assertThat(property.getNullable()).isTrue();
        assertThat(property.getAllOf()).singleElement().satisfies(schema -> assertThat(schema.get$ref()).endsWith("/Count"));
        assertThat(property.getExtensions()).containsEntry(OpenApiSchemaConfig.OPTIONAL_PROPERTY, true);
    }

    private record Counted(int page, @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable Long total,
            @io.swagger.v3.oas.annotations.media.Schema(requiredMode = RequiredMode.NOT_REQUIRED)
            @Nullable Long next) {
    }

    private static OpenAPI api(Map<String, Schema> schemas) {
        Operation list = new Operation().responses(new ApiResponses().addApiResponse("200", new ApiResponse()
                .content(new Content().addMediaType(MediaType.APPLICATION_JSON_VALUE,
                        new io.swagger.v3.oas.models.media.MediaType()
                                .schema(reference("PageResponseNoteResponse"))))));
        return new OpenAPI()
                .paths(new Paths().addPathItem("/api/notes", new PathItem().get(list)))
                .components(new Components().schemas(new LinkedHashMap<>(schemas)));
    }

    private static Schema<?> reference(String name) {
        return new Schema<>().$ref("#/components/schemas/" + name);
    }

    private static Schema<?> schema(OpenAPI openApi, String name) {
        return Objects.requireNonNull(openApi.getComponents().getSchemas().get(name));
    }
}
