package com.mike.document.mapper;

import com.mike.document.domain.entity.Document;
import com.mike.document.domain.entity.DocumentHistory;
import com.mike.document.dto.DocumentResponse;
import com.mike.document.dto.HistoryResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.List;

@Mapper(componentModel = "spring")
public interface DocumentMapper {

    @Mapping(target = "histories", source = "histories", qualifiedByName = "mapHistories")
    DocumentResponse toResponse(Document document);

    @Mapping(target = "histories", expression = "java(List.of())")
    DocumentResponse toResponseWithoutHistories(Document document);

    @Named("mapHistories")
    default List<HistoryResponse> mapHistories(List<DocumentHistory> histories) {
        if (histories == null) return List.of();
        return histories.stream().map(this::toHistoryResponse).toList();
    }

    HistoryResponse toHistoryResponse(DocumentHistory history);
}
