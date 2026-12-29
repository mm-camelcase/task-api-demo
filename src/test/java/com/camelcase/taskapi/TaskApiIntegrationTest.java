package com.camelcase.taskapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.doThrow;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import com.camelcase.taskapi.model.entity.TaskEntity;
import com.camelcase.taskapi.model.entity.TaskStatusEnum;
import com.camelcase.taskapi.service.TaskService;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * REST and GraphQL through the real filter chain, the real service and an in-memory H2 database.
 * Every request carries a valid token unless the test says otherwise.
 */
class TaskApiIntegrationTest extends AbstractIntegrationTest {

    private static final String VALID_TASK =
            "{\"title\":\"Write tests\",\"description\":\"Integration tests\",\"taskStatus\":\"pending\",\"dueDate\":\"2030-01-01\"}";

    @Autowired
    private ObjectMapper objectMapper;

    private String authorization;

    @BeforeEach
    void emptyTasksTable() {
        taskRepository.deleteAll();
        authorization = bearer(validToken());
    }

    // --- REST: list and filter ---

    @Test
    void listReturnsAllTasks() throws Exception {
        save("One", TaskStatusEnum.COMPLETED);
        save("Two", TaskStatusEnum.PENDING);
        save("Three", TaskStatusEnum.COMPLETED);

        mockMvc.perform(get("/tasks").header(AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tasks", hasSize(3)))
                .andExpect(jsonPath("$.totalItems").value(3));
    }

    @Test
    void filterByTaskStatusReturnsOnlyMatchingTasks() throws Exception {
        save("One", TaskStatusEnum.COMPLETED);
        save("Two", TaskStatusEnum.PENDING);
        save("Three", TaskStatusEnum.COMPLETED);

        // The parameter name comes from task-api-spec.yaml.
        mockMvc.perform(get("/tasks").param("taskStatus", "completed").header(AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tasks", hasSize(2)))
                .andExpect(jsonPath("$.tasks[*].taskStatus", everyItem(is("completed"))))
                .andExpect(jsonPath("$.totalItems").value(2));
    }

    @Test
    void pageSizeIsCapped() throws Exception {
        List<TaskEntity> many = new ArrayList<>();
        for (int i = 0; i < TaskService.MAX_PAGE_SIZE + 5; i++) {
            many.add(newTask("Task " + i, TaskStatusEnum.PENDING));
        }
        taskRepository.saveAll(many);

        mockMvc.perform(get("/tasks").param("size", "100000").header(AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tasks", hasSize(TaskService.MAX_PAGE_SIZE)))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    // --- REST: create, read, update, delete ---

    @Test
    void createReturns201AndStoresTheTask() throws Exception {
        mockMvc.perform(post("/tasks")
                        .header(AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_TASK))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.title").value("Write tests"))
                .andExpect(jsonPath("$.taskStatus").value("pending"));

        assertThat(taskRepository.count()).isEqualTo(1);
    }

    @Test
    void getUpdateAndDeleteById() throws Exception {
        Long id = save("Original", TaskStatusEnum.PENDING).getId();

        mockMvc.perform(get("/tasks/" + id).header(AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Original"));

        mockMvc.perform(put("/tasks/" + id)
                        .header(AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Changed\",\"taskStatus\":\"completed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Changed"))
                .andExpect(jsonPath("$.taskStatus").value("completed"));

        mockMvc.perform(delete("/tasks/" + id).header(AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/tasks/" + id).header(AUTHORIZATION, authorization))
                .andExpect(status().isNotFound());
    }

    // --- REST: bad input is a 400, not a 500 ---

    @ParameterizedTest
    @ValueSource(strings = {
            "/tasks/abc",                 // id is not a number
            "/tasks?taskStatus=bogus",    // unknown status
            "/tasks?size=0",              // page size below 1
            "/tasks?size=-1",
            "/tasks?page=abc" })          // wrong type
    void badInputOnGetIs400(String url) throws Exception {
        mockMvc.perform(get(url).header(AUTHORIZATION, authorization))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").isNotEmpty());
    }

    @Test
    void idThatIsNotANumberIs400OnUpdateAndDelete() throws Exception {
        mockMvc.perform(put("/tasks/abc")
                        .header(AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Changed\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(delete("/tasks/abc").header(AUTHORIZATION, authorization))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"title\":\"ab\",\"taskStatus\":\"pending\",\"dueDate\":\"2030-01-01\"}",          // title too short
            "{\"taskStatus\":\"pending\",\"dueDate\":\"2030-01-01\"}",                            // title missing
            "{\"title\":\"Write tests\",\"taskStatus\":\"nope\",\"dueDate\":\"2030-01-01\"}",     // unknown status
            "{\"title\":\"Write tests\",\"taskStatus\":\"pending\",\"dueDate\":\"tomorrow\"}",    // bad date
            "{not json" })
    void invalidCreateBodyIs400AndNothingIsStored(String body) throws Exception {
        mockMvc.perform(post("/tasks")
                        .header(AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").isNotEmpty());

        assertThat(taskRepository.count()).isZero();
    }

    @Test
    void springMvcClientErrorsKeepTheirStatus() throws Exception {
        mockMvc.perform(patch("/tasks").header(AUTHORIZATION, authorization))
                .andExpect(status().isMethodNotAllowed());

        mockMvc.perform(post("/tasks")
                        .header(AUTHORIZATION, authorization)
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("title=Write tests"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void unexpectedErrorIs500AndDoesNotLeakTheCause() throws Exception {
        doThrow(new IllegalStateException("internal detail that must stay on the server"))
                .when(taskService).get("1");

        mockMvc.perform(get("/tasks/1").header(AUTHORIZATION, authorization))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("Internal server error"))
                .andExpect(content().string(not(containsString("internal detail"))));
    }

    // --- GraphQL: same service, same security ---

    @Test
    void graphQlWithoutTokenGets401() throws Exception {
        mockMvc.perform(post("/graphql")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(graphQlBody("{ taskPage { totalItems } }")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void graphQlQueryWithTokenReturnsTasks() throws Exception {
        save("One", TaskStatusEnum.COMPLETED);
        save("Two", TaskStatusEnum.PENDING);

        graphQl("{ taskPage(page: 1, size: 5, taskStatus: COMPLETED) { totalItems tasks { title taskStatus } } }")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.taskPage.totalItems").value(1))
                .andExpect(jsonPath("$.data.taskPage.tasks[0].title").value("One"))
                .andExpect(jsonPath("$.data.taskPage.tasks[0].taskStatus").value("COMPLETED"));
    }

    // The controller binds the argument to the generated API enum and passes its name to the service.
    @ParameterizedTest
    @ValueSource(strings = { "PENDING", "IN_PROGRESS", "COMPLETED" })
    void graphQlFilterAcceptsEveryStatusInTheSchema(String taskStatus) throws Exception {
        save("One", TaskStatusEnum.PENDING);
        save("Two", TaskStatusEnum.IN_PROGRESS);
        save("Three", TaskStatusEnum.COMPLETED);

        graphQl("{ taskPage(taskStatus: " + taskStatus + ") { totalItems tasks { taskStatus } } }")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.taskPage.totalItems").value(1))
                .andExpect(jsonPath("$.data.taskPage.tasks[0].taskStatus").value(taskStatus));
    }

    @Test
    void graphQlTaskPageWithoutArgumentsUsesTheDefaults() throws Exception {
        save("One", TaskStatusEnum.PENDING);

        graphQl("{ taskPage { totalItems } }")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.taskPage.totalItems").value(1));
    }

    @Test
    void graphQlCreateStoresTheTask() throws Exception {
        graphQl("mutation { create(taskCreateRequestInput: { title: \"From GraphQL\", taskStatus: PENDING, dueDate: \"2030-01-01\" }) { id title } }")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.create.title").value("From GraphQL"));

        assertThat(taskRepository.count()).isEqualTo(1);
    }

    @Test
    void graphQlCreateAppliesTheSameValidationAsRest() throws Exception {
        graphQl("mutation { create(taskCreateRequestInput: { title: \"ab\", taskStatus: PENDING, dueDate: \"2030-01-01\" }) { id } }")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors[0].message", containsString("title")))
                .andExpect(jsonPath("$.data.create").doesNotExist());

        assertThat(taskRepository.count()).isZero();
    }

    @Test
    void graphQlUpdateAppliesTheSameValidationAsRest() throws Exception {
        Long id = save("Original", TaskStatusEnum.PENDING).getId();

        graphQl("mutation { update(id: \"" + id + "\", taskUpdateRequestInput: { title: \"ab\" }) { id } }")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors[0].message", containsString("title")));

        assertThat(taskRepository.findById(id).orElseThrow().getTitle()).isEqualTo("Original");
    }

    @Test
    void graphQlDeleteRemovesTheTask() throws Exception {
        Long id = save("To delete", TaskStatusEnum.PENDING).getId();

        graphQl("mutation { delete(id: \"" + id + "\") { success } }")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.delete.success").value(true));

        assertThat(taskRepository.existsById(id)).isFalse();
    }

    // --- GraphQL: what a client is told about an error ---

    @Test
    void graphQlUnexpectedErrorDoesNotLeakTheCause() throws Exception {
        doThrow(new IllegalStateException("internal detail that must stay on the server"))
                .when(taskService).get("1");

        graphQl("{ task(id: \"1\") { id } }")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors[0].message").value("An unexpected error occurred."))
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("INTERNAL_ERROR"))
                .andExpect(content().string(not(containsString("internal detail"))));
    }

    @Test
    void graphQlNotFoundKeepsItsMessage() throws Exception {
        graphQl("{ task(id: \"999999\") { id } }")
                .andExpect(jsonPath("$.errors[0].message").value("Task with ID 999999 not found"))
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("NOT_FOUND"));
    }

    @Test
    void graphQlBadRequestKeepsItsMessage() throws Exception {
        graphQl("{ task(id: \"abc\") { id } }")
                .andExpect(jsonPath("$.errors[0].message").value("Task id must be a number"))
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("BAD_REQUEST"));
    }

    @Test
    void graphQlValidationErrorNamesTheField() throws Exception {
        graphQl("mutation { create(taskCreateRequestInput: { title: \"ab\", taskStatus: PENDING, dueDate: \"2030-01-01\" }) { id } }")
                .andExpect(jsonPath("$.errors[0].message", containsString("title: size must be between 3 and 100")))
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("BAD_REQUEST"));
    }

    // dueDate is a String in the schema and a date in the model, so it fails when the argument is bound.
    @Test
    void graphQlValueThatCannotBeBoundNamesTheField() throws Exception {
        graphQl("mutation { create(taskCreateRequestInput: { title: \"Write tests\", taskStatus: PENDING, dueDate: \"tomorrow\" }) { id } }")
                .andExpect(jsonPath("$.errors[0].message").value("Invalid value for: dueDate"))
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("BAD_REQUEST"));

        assertThat(taskRepository.count()).isZero();
    }

    // Nothing raises these today. Without their own case they would read as an unexpected error.
    @Test
    void graphQlAccessAndSignInErrorsAreClassified() throws Exception {
        doThrow(new AccessDeniedException("internal rule name")).when(taskService).get("1");
        doThrow(new BadCredentialsException("internal sign-in detail")).when(taskService).get("2");

        graphQl("{ task(id: \"1\") { id } }")
                .andExpect(jsonPath("$.errors[0].message").value("Access denied."))
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("FORBIDDEN"));
        graphQl("{ task(id: \"2\") { id } }")
                .andExpect(jsonPath("$.errors[0].message").value("Authentication failed."))
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("UNAUTHORIZED"));
    }

    // --- helpers ---

    /** Spring GraphQL answers on an async dispatch, so the request is sent in two steps. */
    private ResultActions graphQl(String query) throws Exception {
        MvcResult started = mockMvc.perform(post("/graphql")
                        .header(AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(graphQlBody(query)))
                .andExpect(request().asyncStarted())
                .andReturn();
        return mockMvc.perform(asyncDispatch(started));
    }

    private String graphQlBody(String query) throws Exception {
        return objectMapper.writeValueAsString(Map.of("query", query));
    }

    private TaskEntity save(String title, TaskStatusEnum status) {
        return taskRepository.save(newTask(title, status));
    }

    private static TaskEntity newTask(String title, TaskStatusEnum status) {
        TaskEntity task = new TaskEntity();
        task.setTitle(title);
        task.setDescription("Created by a test");
        task.setTaskStatus(status);
        task.setDueDate(LocalDate.of(2030, 1, 1));
        return task;
    }
}
