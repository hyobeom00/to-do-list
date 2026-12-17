package com.asdf.minilog.dto;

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

    private Long authorId;
}
