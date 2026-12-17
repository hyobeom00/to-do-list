package com.asdf.minilog.repository;

import com.asdf.minilog.entity.Article;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ArticleRepository
        extends JpaRepository<
                Article,
                Long> { // 파생 쿼리 메서드 지원(save,delete,findbyid) & 파생 쿼리 자동 생성(기본적으로 제공하지 않는 조회 기능이 필요할
    // 때 유용하며, 별도의 쿼리문 없이 메서드 이름만으로 간단히 커스텀 쿼리를 정의할 수 있다.)
    List<Article> findByAuthorId(Long authorId);

    // JPQL : JPA 엔티티와 그 속성을 대상으로 동작하는 객체 지향 쿼리 언어로 단순 파생 쿼리로 표현하기 어려운 복잡한 조인, 정렬, 조건 기반 조회 등을 구현할 때
    // 필요
    @Query(
            "SELECT a FROM Article a JOIN a.author u JOIN Follow f"
                    + " ON u.id = f.followee.id WHERE"
                    + " f.follower.id = :authorId ORDER BY a.createdAt DESC")
    List<Article> findAllByFollowerId(@Param("authorId") Long authorId);
}
