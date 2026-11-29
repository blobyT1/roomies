package ch.zhaw.roomies.repository;

import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;

import ch.zhaw.roomies.model.RoomieScore;

public interface RoomieScoreRepository extends MongoRepository<RoomieScore, String> {
    List<RoomieScore> findByHouseholdIdAndMonth(String householdId, String month);
}
