package com.asdf.minilog.exception;

// 테이블에서 게시글을 찾을 수 없을 때 발생시킬 예외
public class ArticleNotFoundException extends RuntimeException {

    public ArticleNotFoundException(String message) {
        super(message);
    }

    // 미니로그 API는 수정 또는 삭제하고자 하는 게시글이 없거나 조회하고자 하는 게시글이 존재하지 않을 때 예외 던짐
}
