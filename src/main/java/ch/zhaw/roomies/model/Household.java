package ch.zhaw.roomies.model;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnore;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Setter;

@NoArgsConstructor
@RequiredArgsConstructor 
@Getter
@Document("household")
public class Household {

    @Id
    private String id;

    @NonNull 
    private String name;

    @NonNull
    private String address;
    
    @NonNull
    private String place;

    @JsonIgnore
    @Setter
    private String joinCodeHash;

    @JsonIgnore
    @Setter
    private Instant joinCodeExpiresAt;

}
