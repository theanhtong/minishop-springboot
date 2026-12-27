package com.tongtheanh.minishop.event.dto;

import com.tongtheanh.minishop.common.PageResponse;

public record EventsResponse(long waiting, PageResponse<EventResponse> events) {
}
