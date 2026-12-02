package ch.zhaw.roomies.controller;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class ListPageRequest {
    static PageRequest create(String householdId, int pageNumber, int pageSize, Sort sort) {
        if (householdId.isBlank() || pageNumber < 1 || pageSize < 1 || pageSize > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid household or page parameters.");
        }
        return PageRequest.of(pageNumber - 1, pageSize, sort);
    }
}
