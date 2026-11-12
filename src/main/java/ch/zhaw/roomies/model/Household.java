package ch.zhaw.roomies.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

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

}
