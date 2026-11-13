package ch.zhaw.roomies.model;

import java.time.LocalDateTime;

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
@Document("expenseShare")
public class ExpenseShare {
    @Id
    private String id;

    @NonNull
    private String expenseId;

    @NonNull
    private String memberId;

    @NonNull
    private Double amountShare;

    @Setter
    private ExpenseShareStatus status = ExpenseShareStatus.OPEN;

    @Setter
    private LocalDateTime paidAt;
}
