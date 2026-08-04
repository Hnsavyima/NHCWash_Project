package com.nhcwash.backend.repositories;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nhcwash.backend.models.entities.UserAddress;

public interface UserAddressRepository extends JpaRepository<UserAddress, Long> {
    List<UserAddress> findByUser_UserId(Long userId);

    List<UserAddress> findByUser_UserIdOrderByIsDefaultDescAddressIdAsc(Long userId);

    Optional<UserAddress> findByAddressIdAndUser_UserId(Long addressId, Long userId);

    /**
     * Toutes les adresses des utilisateurs demandés, en UNE requête (pas de N+1 sur les listes).
     * Le tri place, pour chaque utilisateur, l'adresse par défaut en tête, puis le plus petit id :
     * l'appelant garde donc simplement la PREMIÈRE ligne rencontrée par utilisateur.
     */
    @Query("SELECT a FROM UserAddress a WHERE a.user.userId IN :userIds "
            + "ORDER BY a.user.userId ASC, a.isDefault DESC, a.addressId ASC")
    List<UserAddress> findAllForUserIds(@Param("userIds") Collection<Long> userIds);
}
