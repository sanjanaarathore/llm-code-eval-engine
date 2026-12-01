package com.evalengine.dto;

import java.util.List;
import java.util.Map;

public record ApiErrorResponse(int status, String error, String message, Map<String, List<String>> fieldErrors) {
}
