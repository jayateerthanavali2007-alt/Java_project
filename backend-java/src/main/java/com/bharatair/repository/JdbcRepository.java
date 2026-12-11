package com.bharatair.repository;

import java.util.List;
import java.util.Optional;

/**
 * Generic DAO contract implemented by JDBC repositories.
 *
 * @param <T>  Domain entity or record type
 * @param <ID> Primary key identifier type
 */
public interface JdbcRepository<T, ID> {

    Optional<T> findById(ID id);

    List<T> findAll();

    long count();
}
