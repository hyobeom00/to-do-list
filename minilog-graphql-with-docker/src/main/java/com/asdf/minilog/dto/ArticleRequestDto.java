package com.asdf.minilog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ArticleRequestDto {
    @NotBlank(message = "게시글 내용은 필수입니다.")
    private String content;

    @Deprecated(since = "2.0", forRemoval = true)
    @Schema(description = "작성자 ID (이 필드는 더 이상 사용되지 않습니다.)", example = "0", deprecated = true)
    private Long authorId;
}
