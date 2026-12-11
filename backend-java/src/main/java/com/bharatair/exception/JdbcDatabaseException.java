package com.bharatair.exception;

import java.sql.SQLException;
import org.springframework.dao.DataAccessResourceFailureException;

/**
 * Custom checked-to-unchecked JDBC exception wrapping {@link SQLException}
 * while integrating cleanly with {@link GlobalExceptionHandler}.
 */
public class JdbcDatabaseException extends DataAccessResourceFailureException {

    public JdbcDatabaseException(String message, SQLException cause) {
        super(message, cause);
    }

    public JdbcDatabaseException(String message, Throwable cause) {
        super(message, cause);
    }
}
