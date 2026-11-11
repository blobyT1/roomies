package ch.zhaw.roomies.repository;

import org.springframework.data.mongodb.repository.MongoRepository;
import ch.zhaw.roomies.model.Household;

public interface HouseholdRepository extends MongoRepository<Household, String> {
}
