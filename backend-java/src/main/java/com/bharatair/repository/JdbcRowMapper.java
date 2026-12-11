package com.bharatair.repository;

import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Functional interface for mapping a single {@link ResultSet} row into a typed Java object.
 *
 * @param <T> Mapped row type
 */
@FunctionalInterface
public interface JdbcRowMapper<T> {

    T mapRow(ResultSet rs, int rowNum) throws SQLException;
}
