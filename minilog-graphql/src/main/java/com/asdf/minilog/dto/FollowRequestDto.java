package com.asdf.minilog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.NonNull;

// Jackson 역직렬화(@NoArgsConstructor)와 테스트/빌더 생성(@Builder, @AllArgsConstructor) 지원을 위해 애노테이션 보강
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FollowRequestDto {
    @Deprecated(since = "2.0", forRemoval = true)
    @Schema(
            description = "팔로워 ID (이 필드는 더 이상 사용되지 않습니다.)",
            example = "0",
            required = true,
            deprecated = true)
    private Long followerId;

    @NonNull private Long followeeId;
}
