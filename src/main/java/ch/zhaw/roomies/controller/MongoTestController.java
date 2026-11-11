package ch.zhaw.roomies.controller;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import com.mongodb.BasicDBObjectBuilder;
import com.mongodb.DBObject;
import lombok.RequiredArgsConstructor;

/**
 * A controller for testing the MongoDB connection.
 * This controller provides a simple endpoint to verify that the MongoDB connection is working correctly.
 * link for local testing: http://localhost:8080/testmongodb
 */

@RestController
@RequiredArgsConstructor
public class MongoTestController {
    private final MongoTemplate mongoTemplate;

    @GetMapping("/testmongodb")
    public ResponseEntity<String> testMongoDb() {
        String failure;
        try {
            // create test document
            Long time = System.currentTimeMillis();
            DBObject objectToSave = BasicDBObjectBuilder.start().add("time", time).get();
            // store test document
            DBObject saved = mongoTemplate.save(objectToSave, "Test");
            // retrive and verify test document
            DBObject read = mongoTemplate.findById(saved.get("_id"), DBObject.class, "Test");
            if (read != null && read.get("time").toString().equals(time.toString())) {
                return new ResponseEntity<>("Connection ok", HttpStatus.OK);
            } else {
                failure = "Retrived document does not match";
            }
        } catch (Exception e) {
            failure = e.toString();
        }
        return new ResponseEntity<>("Failed: " + failure, HttpStatus.INTERNAL_SERVER_ERROR);
    }
}