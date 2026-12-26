package com.project.moviebooking.repository;

import com.project.moviebooking.model.Booking;
import com.project.moviebooking.repository.contracts.IBookingRepository;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * BookingRepository - MongoDB CRUD for Booking
 */
@Repository
public interface BookingRepository extends MongoRepository<Booking, String>, IBookingRepository {

    List<Booking> findTop100ByStatusAndHoldExpiresAtLessThanEqualOrderByHoldExpiresAtAsc(
            String status, java.time.LocalDateTime deadline);

    List<Booking> findByUserId(String userId);

    List<Booking> findByShowId(String showId);

    List<Booking> findByMovieId(String movieId);

    List<Booking> findByUserIdAndShowId(String userId, String showId);

    List<Booking> findByUserIdAndStatus(String userId, String status);
}
