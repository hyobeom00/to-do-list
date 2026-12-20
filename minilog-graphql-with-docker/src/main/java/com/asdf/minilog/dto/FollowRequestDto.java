package com.asdf.minilog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FollowRequestDto {
    @Deprecated(since = "2.0", forRemoval = true)
    @Schema(description = "팔로워 ID (이 필드는 더 이상 사용되지 않습니다.)", example = "0", deprecated = true)
    private Long followerId;

    @NotNull(message = "팔로우 대상 ID는 필수입니다.")
    private Long followeeId;
}
