package com.asdf.minilog.dto;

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
    @NotNull(message = "팔로워 ID는 필수입니다.")
    private Long followerId;

    @NotNull(message = "팔로우 대상 ID는 필수입니다.")
    private Long followeeId;
}
