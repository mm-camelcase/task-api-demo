package com.camelcase.taskapi.controller;

import com.camelcase.taskapi.exception.ResourceNotFoundException;
import com.camelcase.taskapi.model.Delete200Response;
import com.camelcase.taskapi.model.Task;
import com.camelcase.taskapi.model.TaskCreateRequest;
import com.camelcase.taskapi.model.TaskPage;
import com.camelcase.taskapi.model.TaskUpdateRequest;
import com.camelcase.taskapi.service.TaskService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Controller;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Controller
public class TaskGraphQLController {

    private static final Logger logger = LoggerFactory.getLogger(TaskGraphQLController.class);
    private final TaskService taskService;

    public TaskGraphQLController(TaskService taskService) {
        this.taskService = taskService;
    }

    /**
     * Query to fetch a paginated list of tasks.
     */
    @QueryMapping(name = "taskPage")
    public TaskPage taskPage(@Argument Integer page, @Argument Integer size, @Argument Task.TaskStatusEnum taskStatus) {
        // taskStatus is the generated API enum. A controller does not use model.entity (see ArchitectureTest).
        // page and size are optional in the schema. The defaults are the same as for GET /tasks.
        Page<Task> pageResult = taskService.findAll(
                page != null ? page : 1,
                size != null ? size : 10,
                taskStatus != null ? taskStatus.name() : null);
        
        TaskPage taskPage = new TaskPage();
        taskPage.setTasks(pageResult.getContent());
        taskPage.setTotalPages(pageResult.getTotalPages());
        taskPage.setTotalItems((int) pageResult.getTotalElements());

        return taskPage;
    }

    /**
     * Query to fetch a single task by ID.
     */
    @QueryMapping(name = "task")  // FIX: Method name matches schema
    public Task task(@Argument String id) {
        return taskService.get(id);
    }

    /**
     * Mutation to create a new task.
     */
    @MutationMapping(name = "create")
    public Task create(@Argument("taskCreateRequestInput") @Valid TaskCreateRequest request) {
        return taskService.create(request);
    }

    /**
     * Mutation to update an existing task.
     */
    @MutationMapping(name = "update")
    public Task update(@Argument String id, @Argument("taskUpdateRequestInput") @Valid TaskUpdateRequest request) {
        return taskService.update(id, request);
    }

    /**
     * Mutation to delete a task.
     */
    @MutationMapping(name = "delete")
    public Delete200Response delete(@Argument String id) {
        Delete200Response delete200Response = new Delete200Response();
        try {
            taskService.delete(id);
            delete200Response.setSuccess(true);
            return delete200Response;
        } catch (ResourceNotFoundException e) {
            delete200Response.setSuccess(false);
            return delete200Response;
        }
    }
}
