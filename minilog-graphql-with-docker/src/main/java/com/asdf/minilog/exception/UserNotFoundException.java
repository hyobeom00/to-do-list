package com.asdf.minilog.exception;

// 사용자를 찾을 수 없을 때 발생시킬 예외
public class UserNotFoundException extends RuntimeException {
    public UserNotFoundException(String message) {
        super(message);
    }
    // CRUD 연산
    // 게시글과 팔로우 관련 서비스에서도 필요한 사용자 데이터가 존재하지 않을 때
}
