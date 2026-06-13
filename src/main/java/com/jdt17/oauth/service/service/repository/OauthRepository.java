package com.jdt17.oauth.service.service.repository;

import com.jdt17.oauth.service.data.module.UserDTO;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * JPA repository for the {@link UserDTO} entity (maps to {@code public.mt_users} table).
 * <p>
 * Extends {@link JpaRepository} which provides built-in CRUD methods:
 * <ul>
 *   <li>{@code save(entity)} — INSERT or UPDATE depending on whether the entity has an ID</li>
 *   <li>{@code findById(id)} — SELECT by primary key</li>
 *   <li>{@code findAll()} — SELECT all rows</li>
 *   <li>{@code deleteById(id)} — DELETE by primary key</li>
 *   <li>{@code count()} — SELECT COUNT(*)</li>
 * </ul>
 * <p>
 * <b>Custom query methods (Spring Data JPA naming convention):</b><br>
 * Spring auto-generates SQL from the method name — no {@code @Query} annotation needed.
 * <pre>
 * Method name                  | Generated SQL
 * ---------------------------- | --------------------------------------------------
 * getByUsersEmail(email)       | SELECT * FROM mt_users WHERE users_email = ?
 * getByUsersId(id)             | SELECT * FROM mt_users WHERE users_id = ?
 * existsByUsersEmail(email)    | SELECT COUNT(*) > 0 FROM mt_users WHERE users_email = ?
 * </pre>
 * <p>
 * <b>getBy vs existsBy:</b>
 * <ul>
 *   <li>{@code getByUsersEmail} — Returns the full {@link UserDTO} object. Used by login to get user data for token generation.</li>
 *   <li>{@code existsByUsersEmail} — Returns only {@code true/false}. Used by register to check for duplicates without fetching the full row (more efficient).</li>
 * </ul>
 * <p>
 * <b>Entity type:</b> {@link UserDTO}<br>
 * <b>Primary key type:</b> {@link UUID}
 *
 * @see UserDTO
 * @see com.jdt17.oauth.service.service.module.LoginImplementation
 * @see com.jdt17.oauth.service.service.module.RegisterImplementation
 */
@Repository
public interface OauthRepository extends JpaRepository<UserDTO, UUID> {

    /**
     * Finds a user by their email address.
     * <p>
     * Generated SQL: {@code SELECT * FROM mt_users WHERE users_email = ?}<br>
     * Returns {@link Optional#empty()} if no user is found with the given email.
     *
     * @param email The email address to search for
     * @return An {@link Optional} containing the {@link UserDTO} if found, or empty if not
     */
    Optional<UserDTO> getByUsersEmail(String email);

    /**
     * Finds a user by their UUID primary key.
     * <p>
     * Generated SQL: {@code SELECT * FROM mt_users WHERE users_id = ?}<br>
     * Used by the profile endpoint to retrieve user data by the UUID passed from the gateway.
     *
     * @param id The UUID of the user
     * @return An {@link Optional} containing the {@link UserDTO} if found, or empty if not
     */
    Optional<UserDTO> getByUsersId(UUID id);

    /**
     * Checks if a user with the given email already exists in the database.
     * <p>
     * Generated SQL: {@code SELECT COUNT(*) > 0 FROM mt_users WHERE users_email = ?}<br>
     * More efficient than {@code getByUsersEmail} because it doesn't fetch the full row —
     * only returns a boolean. Used by the register endpoint to prevent duplicate emails.
     *
     * @param email The email address to check
     * @return {@code true} if a user with this email exists, {@code false} otherwise
     */
    boolean existsByUsersEmail(String email);
}
