package ch.zhaw.roomies.model;

import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class ExpenseSharePaymentAggregationDTO {
    private String id;
    private Long count;
    private Double totalAmount;
}
