package com.example.repoagent.common;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ApiResponseTest {

    @Test
    @DisplayName("ok() should create success response with data")
    void okShouldCreateSuccessResponse() {
        var response = ApiResponse.ok("test-data");

        assertThat(response.success()).isTrue();
        assertThat(response.message()).isEqualTo("成功");
        assertThat(response.data()).isEqualTo("test-data");
        assertThat(response.timestamp()).isNotNull();
    }

    @Test
    @DisplayName("ok() with custom message should include the message")
    void okWithMessage() {
        var response = ApiResponse.ok("data", "custom message");

        assertThat(response.success()).isTrue();
        assertThat(response.message()).isEqualTo("custom message");
    }

    @Test
    @DisplayName("fail() should create failure response with null data")
    void failShouldCreateFailureResponse() {
        var response = ApiResponse.fail("something went wrong");

        assertThat(response.success()).isFalse();
        assertThat(response.message()).isEqualTo("something went wrong");
        assertThat(response.data()).isNull();
    }

    @Test
    @DisplayName("fail() should include timestamp")
    void failShouldIncludeTimestamp() {
        var response = ApiResponse.fail("error");

        assertThat(response.timestamp()).isNotNull();
    }
}
