package com.camelcase.taskapi.exception;

import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindException;

import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import jakarta.validation.ConstraintViolationException;

/**
 * Turns an exception from a GraphQL data fetcher into the error the client sees. Only messages
 * written for the client are passed on. Anything else is logged here and gets one fixed message.
 */
@Component
public class GraphQLExceptionHandler extends DataFetcherExceptionResolverAdapter {

    private static final Logger logger = LoggerFactory.getLogger(GraphQLExceptionHandler.class);

    @Override
    protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {
        if (ex instanceof ResourceNotFoundException) {
            return error(env, ErrorType.NOT_FOUND, ex.getMessage());
        }
        if (ex instanceof BadRequestException) {
            return error(env, ErrorType.BAD_REQUEST, ex.getMessage());
        }
        // @Valid on a controller argument.
        if (ex instanceof ConstraintViolationException invalid) {
            String message = invalid.getConstraintViolations().stream()
                    .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                    .collect(Collectors.joining(", "));
            return error(env, ErrorType.BAD_REQUEST, message);
        }
        // A value that cannot be bound to the argument, for example a bad date. The message of
        // this exception names internal classes, so only the field names are passed on.
        if (ex instanceof BindException unbound) {
            String fields = unbound.getFieldErrors().stream()
                    .map(field -> field.getField().replaceFirst("^\\$\\.", ""))
                    .collect(Collectors.joining(", "));
            return error(env, ErrorType.BAD_REQUEST, "Invalid value for: " + fields);
        }
        if (ex instanceof AuthenticationException) {
            return error(env, ErrorType.UNAUTHORIZED, "Authentication failed.");
        }
        if (ex instanceof AccessDeniedException) {
            return error(env, ErrorType.FORBIDDEN, "Access denied.");
        }

        logger.error("Unhandled exception in GraphQL at {}", env.getExecutionStepInfo().getPath(), ex);
        return error(env, ErrorType.INTERNAL_ERROR, "An unexpected error occurred.");
    }

    private static GraphQLError error(DataFetchingEnvironment env, ErrorType type, String message) {
        return GraphqlErrorBuilder.newError(env)
                .errorType(type)
                .message(message)
                .build();
    }
}
