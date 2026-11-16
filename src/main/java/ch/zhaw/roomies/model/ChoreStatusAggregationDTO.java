package ch.zhaw.roomies.model;

import java.util.List;

import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class ChoreStatusAggregationDTO {
    private String id;
    private Long count;
    private List<String> choreIds;
}
